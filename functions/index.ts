/**
 * NISWA (SIMP Al-Mustaqim) — Firebase Cloud Functions Gen 2 (Canonical Backend)
 *
 * Menyediakan 5 ekspor utama:
 * 1) `createTransaction`: Endpoint terautentikasi untuk membuat transaksi Midtrans Snap / Core API (QRIS & BRI VA)
 *    menggunakan MIDTRANS_SERVER_KEY dari Secret Manager tanpa mengekspos kunci ke APK.
 * 2) `midtransWebhook`: Callback resmi Midtrans untuk verifikasi signature SHA-512 dan pembaruan atomik Firestore:
 *    - `payment_gateway_transactions/{orderId}`
 *    - `pocket_money_transactions/pm_gw_{orderId}` & `students/{studentId}.pocketMoneyBalance` (untuk Top-Up)
 *    - `invoices/{invoiceId}` -> status `LUNAS` / `SEBAGIAN` (untuk Syahriah / Tagihan)
 *    - `receipts/KWT-GW-{orderId}` (kuitansi digital otomatis)
 * 3) `midtransProxy`: Express router gabungan (`/createTransaction`, `/checkout`, `/status/:orderId`, `/midtrans-webhook`).
 * 4) `syncStorageClaims`: Trigger Firestore yang menyelaraskan custom claims Auth (`role`, `linkedStudentId`)
 *    dari dokumen `users` agar dapat dibaca `storage.rules` pada named database.
 * 5) `exchangeCredentialForCustomToken`: Menukar kredensial login lokal (username/password)
 *    menjadi custom token Firebase Auth setelah verifikasi ulang di server, agar sesi
 *    kredensial memiliki sesi Auth + custom claims yang sama dengan Google Sign-In.
 *
 * Variabel Lingkungan Wajib (lihat `functions/.env.example` & Firebase Secret Manager):
 * - MIDTRANS_SERVER_KEY    : (Secret) Server Key Midtrans (SB-Mid-server-* Sandbox / Mid-server-* Production)
 * - MIDTRANS_CLIENT_KEY    : Client Key Midtrans yang dipasangkan dengan environment aktif
 * - MIDTRANS_IS_PRODUCTION : "false" (Sandbox) atau "true" (Production Live)
 * - MIDTRANS_WEBHOOK_URL   : URL endpoint publik fungsi ini yang didaftarkan di Dashboard Midtrans
 * - FIRESTORE_DATABASE_ID  : ID named Firestore database pondok
 * - ALLOWED_ORIGINS        : Daftar origin CORS dipisahkan koma (opsional; kosong = tolak origin browser lintas domain)
 */
import * as crypto from "crypto";
import cors from "cors";
import express, { Request, Response } from "express";
import * as admin from "firebase-admin";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onRequest } from "firebase-functions/v2/https";
import {
  buildBasicAuthHeader,
  buildStorageClaims,
  effectiveStaffUsername,
  formatIndonesianDate,
  hasExpectedAmountMismatch,
  isSafeOrderId,
  isSettledMidtransStatus,
  isTopUpTransaction,
  mapGatewayStatus,
  sanitizeAmount,
  verifyStoredPassword,
  verifyMidtransSignature,
} from "./midtransLogic";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8";
const MIDTRANS_IS_PRODUCTION =
  String(process.env.MIDTRANS_IS_PRODUCTION || "false").toLowerCase() === "true";
const MIDTRANS_WEBHOOK_URL = (process.env.MIDTRANS_WEBHOOK_URL || "").trim();
const BOOTSTRAP_SUPER_ADMIN_EMAIL = "ponpesalmustaqimtimpik@gmail.com";

const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((o) => o.trim())
  .filter(Boolean);

const STAFF_ROLES = new Set([
  "SUPER_ADMIN",
  "ADMIN",
  "TREASURER",
  "BENDAHARA",
  "STUDENT_OFFICER",
  "PENGURUS",
  "TEACHER",
  "GURU",
  "DIRECTOR",
]);

const db = admin.firestore();
if (FIRESTORE_DATABASE_ID && FIRESTORE_DATABASE_ID !== "(default)") {
  db.settings({
    databaseId: FIRESTORE_DATABASE_ID,
    ignoreUndefinedProperties: true,
  } as admin.firestore.Settings);
}

interface MidtransConfig {
  serverKey: string;
  clientKey: string;
  isProduction: boolean;
  webhookUrl: string;
  snapBaseUrl: string;
  apiBaseUrl: string;
}

interface AuthenticatedCaller {
  uid: string;
  email: string;
  emailVerified: boolean;
  role: string;
  isActive: boolean;
  linkedStudentId: string;
}

class HttpError extends Error {
  readonly statusCode: number;

  constructor(statusCode: number, message: string) {
    super(message);
    this.statusCode = statusCode;
  }
}

function resolveMidtransConfig(isProductionOverride?: boolean): MidtransConfig {
  const serverKey = (process.env.MIDTRANS_SERVER_KEY || "").trim();
  const clientKey = (process.env.MIDTRANS_CLIENT_KEY || "").trim();
  const webhookUrl = (process.env.MIDTRANS_WEBHOOK_URL || "").trim();
  // Jika server dikonfigurasi ke Production, kunci mode Production (cegah downgrade dari request client).
  const isProduction = MIDTRANS_IS_PRODUCTION
    ? true
    : typeof isProductionOverride === "boolean"
      ? isProductionOverride
      : false;

  return {
    serverKey,
    clientKey,
    isProduction,
    webhookUrl,
    snapBaseUrl: isProduction
      ? "https://app.midtrans.com"
      : "https://app.sandbox.midtrans.com",
    apiBaseUrl: isProduction
      ? "https://api.midtrans.com"
      : "https://api.sandbox.midtrans.com",
  };
}

async function verifyFirebaseCaller(req: Request): Promise<AuthenticatedCaller> {
  const authHeader = String(req.headers.authorization || "");
  if (!authHeader.startsWith("Bearer ")) {
    throw new HttpError(401, "Autentikasi diperlukan. Sertakan header Authorization Bearer token.");
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    throw new HttpError(401, "Token autentikasi tidak valid.");
  }

  let decoded: admin.auth.DecodedIdToken;
  try {
    decoded = await admin.auth().verifyIdToken(idToken);
  } catch {
    throw new HttpError(401, "Token autentikasi kedaluwarsa atau tidak valid.");
  }

  const userSnap = await db.collection("users").doc(decoded.uid).get();
  const userData = userSnap.exists ? (userSnap.data() || {}) : {};
  return {
    uid: decoded.uid,
    email: String(decoded.email || "").toLowerCase(),
    emailVerified: Boolean(decoded.email_verified),
    role: String(userData.role || "").trim().toUpperCase(),
    isActive: Boolean(userData.isActive),
    linkedStudentId: String(userData.linkedStudentId || "").trim(),
  };
}

function canAccessStudentPayment(caller: AuthenticatedCaller, studentId: string): boolean {
  if (caller.emailVerified && caller.email === BOOTSTRAP_SUPER_ADMIN_EMAIL) {
    return true;
  }
  if (!caller.isActive) {
    return false;
  }
  if (STAFF_ROLES.has(caller.role)) {
    return true;
  }
  return Boolean(studentId) && caller.linkedStudentId === studentId;
}

async function findStudentDocumentInTx(
  tx: admin.firestore.Transaction,
  studentIdentifier: string
): Promise<admin.firestore.DocumentSnapshot | null> {
  if (!studentIdentifier) return null;

  const directRef = db.collection("students").doc(studentIdentifier);
  const directSnap = await tx.get(directRef);
  if (directSnap.exists) return directSnap;

  const byIdSnap = await tx.get(
    db.collection("students").where("id", "==", studentIdentifier).limit(1)
  );
  if (!byIdSnap.empty) return byIdSnap.docs[0];

  const byNisSnap = await tx.get(
    db.collection("students").where("nis", "==", studentIdentifier).limit(1)
  );
  if (!byNisSnap.empty) return byNisSnap.docs[0];

  return null;
}

interface CustomerDetailsInput {
  first_name?: string;
  firstName?: string;
  email?: string;
  phone?: string;
}

async function handleCreateTransaction(req: Request, res: Response): Promise<Response> {
  try {
    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method Not Allowed. Gunakan POST." });
    }

    const caller = await verifyFirebaseCaller(req);
    const body = (req.body || {}) as Record<string, unknown>;
    const customer = (body.customerDetails || body.customer_details || {}) as CustomerDetailsInput;

    const studentId = String(body.studentId || body.student_id || "").trim();
    const rawAmount = sanitizeAmount(body.amount ?? body.grossAmount ?? body.gross_amount);
    const channel = String(body.channel || "SNAP_ALL").trim().toUpperCase();
    const invoiceId = String(body.invoiceId || body.invoice_id || "").trim();
    const providedOrderId = String(body.orderId || body.order_id || "").trim();
    const orderId =
      providedOrderId ||
      `NISWA-${studentId.replace(/[^A-Za-z0-9]/g, "").slice(0, 12) || "STR"}-${crypto
        .randomUUID()
        .replace(/-/g, "")
        .slice(0, 12)}`;

    if (!isSafeOrderId(orderId)) {
      return res.status(400).json({ error: "Format orderId tidak valid." });
    }
    if (!studentId || rawAmount <= 0) {
      return res.status(400).json({
        error: "Parameter studentId dan amount/grossAmount (> 0) wajib diisi.",
      });
    }
    if (!canAccessStudentPayment(caller, studentId)) {
      return res.status(403).json({
        error: "Anda tidak memiliki izin membuat transaksi untuk santri ini.",
      });
    }

    const isProdOverride =
      typeof body.is_production === "boolean"
        ? body.is_production
        : typeof body.isProduction === "boolean"
          ? body.isProduction
          : undefined;
    const { serverKey, isProduction, snapBaseUrl, apiBaseUrl } =
      resolveMidtransConfig(isProdOverride);
    if (!serverKey) {
      return res.status(500).json({
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada Secret Manager.",
      });
    }

    // Tolak menimpa order yang sudah lunas / direkonsiliasi.
    const existingGwSnap = await db.collection("payment_gateway_transactions").doc(orderId).get();
    if (existingGwSnap.exists) {
      const existingData = existingGwSnap.data() || {};
      if (existingData.isReconciled || existingData.status === "SETTLEMENT") {
        return res.status(409).json({ error: "Order ID sudah selesai diproses." });
      }
      if (existingData.studentId && existingData.studentId !== studentId) {
        return res.status(409).json({ error: "Order ID sudah digunakan oleh santri lain." });
      }
    }

    const itemTitleInput = String(body.itemTitle || body.item_title || "").trim();
    const purposeType = String(
      body.purposeType ||
        body.purpose_type ||
        (isTopUpTransaction("", invoiceId, itemTitleInput) ? "TOPUP_SALDO" : "TAGIHAN")
    ).trim();
    const isTopUp = isTopUpTransaction(purposeType, invoiceId, itemTitleInput);

    // Validasi nominal terhadap sisa tagihan di server untuk transaksi non-topup.
    let grossAmount = rawAmount;
    if (!isTopUp && invoiceId) {
      const invSnap = await db.collection("invoices").doc(invoiceId).get();
      if (invSnap.exists) {
        const invData = invSnap.data() || {};
        if (invData.studentId && String(invData.studentId) !== studentId) {
          return res.status(403).json({
            error: "Tagihan tidak cocok dengan data santri yang diminta.",
          });
        }
        const totalInv = Number(invData.amount || 0);
        const paidInv = Number(invData.paidAmount || 0);
        const remaining = Math.max(0, Math.round(totalInv - paidInv));
        if (totalInv > 0 && remaining <= 0) {
          return res.status(409).json({ error: "Tagihan sudah lunas." });
        }
        if (remaining > 0 && rawAmount !== remaining) {
          grossAmount = remaining;
        }
      }
    }

    const invoiceNumber = String(body.invoiceNumber || body.invoice_number || orderId).trim();
    const studentName = String(body.studentName || body.student_name || "Santri Al-Mustaqim").trim();
    const payerName = String(
      customer.first_name ||
        customer.firstName ||
        body.payerName ||
        body.payer_name ||
        studentName
    ).trim();
    const payerEmail = String(
      customer.email || body.guardianEmail || body.guardian_email || ""
    ).trim();
    const payerPhone = String(
      customer.phone || body.payerPhone || body.payer_phone || ""
    ).trim();
    const itemTitle = String(
      itemTitleInput ||
        (isTopUp
          ? `Top Up Uang Saku ${studentName}`
          : `Pembayaran Syahriah ${studentName}`)
    )
      .trim()
      .slice(0, 50);

    let snapToken = "";
    let redirectUrl = "";
    let qrString = "";
    let qrUrl = "";
    let vaNumber = "";
    let paymentType =
      channel === "QRIS_CORE" ? "qris" : channel === "BRI_VA" ? "bank_transfer" : "snap";
    let transactionStatus = "pending";

    if (channel === "QRIS_CORE" || channel === "BRI_VA") {
      const corePayload: Record<string, unknown> = {
        payment_type: channel === "QRIS_CORE" ? "qris" : "bank_transfer",
        transaction_details: {
          order_id: orderId,
          gross_amount: grossAmount,
        },
        customer_details: {
          first_name: payerName.slice(0, 45),
          ...(payerEmail ? { email: payerEmail } : {}),
          ...(payerPhone ? { phone: payerPhone } : {}),
        },
        item_details: [
          {
            id: (invoiceId || orderId).slice(0, 50),
            price: grossAmount,
            quantity: 1,
            name: itemTitle,
          },
        ],
        custom_field1: studentId,
        custom_field2: invoiceId || `inv_topup_${studentId}`,
        custom_field3: `${purposeType}|${studentName}`.slice(0, 50),
      };
      if (channel === "BRI_VA") {
        corePayload.bank_transfer = { bank: "bri" };
      } else {
        corePayload.qris = { acquirer: "gopay" };
      }

      const coreRes = await fetch(`${apiBaseUrl}/v2/charge`, {
        method: "POST",
        headers: {
          Accept: "application/json",
          "Content-Type": "application/json",
          Authorization: buildBasicAuthHeader(serverKey),
        },
        body: JSON.stringify(corePayload),
      });
      const coreJson = (await coreRes.json().catch(() => ({}))) as Record<string, unknown>;
      if (
        !coreRes.ok ||
        (coreJson.status_code && !["200", "201"].includes(String(coreJson.status_code)))
      ) {
        return res.status(coreRes.status >= 400 ? coreRes.status : 502).json({
          error: "Midtrans Core API menolak pembuatan transaksi.",
          status_message: String(coreJson.status_message || "Core API error"),
        });
      }

      const actions = Array.isArray(coreJson.actions)
        ? (coreJson.actions as Array<Record<string, unknown>>)
        : [];
      const qrAction = actions.find((a) => String(a.name || "").includes("generate-qr-code"));
      const vaNumbers = Array.isArray(coreJson.va_numbers)
        ? (coreJson.va_numbers as Array<Record<string, unknown>>)
        : [];

      qrString = String(coreJson.qr_string || "");
      qrUrl = String(qrAction?.url || "");
      redirectUrl = qrUrl;
      vaNumber = String(vaNumbers[0]?.va_number || coreJson.permata_va_number || "");
      paymentType = String(coreJson.payment_type || paymentType);
      transactionStatus = String(coreJson.transaction_status || "pending");
    } else {
      const snapPayload = {
        transaction_details: {
          order_id: orderId,
          gross_amount: grossAmount,
        },
        credit_card: { secure: true },
        customer_details: {
          first_name: payerName.slice(0, 45),
          ...(payerEmail ? { email: payerEmail } : {}),
          ...(payerPhone ? { phone: payerPhone } : {}),
        },
        item_details: [
          {
            id: (invoiceId || orderId).slice(0, 50),
            price: grossAmount,
            quantity: 1,
            name: itemTitle,
          },
        ],
        custom_field1: studentId,
        custom_field2: invoiceId || `inv_topup_${studentId}`,
        custom_field3: `${purposeType}|${studentName}`.slice(0, 50),
      };

      const midtransRes = await fetch(`${snapBaseUrl}/snap/v1/transactions`, {
        method: "POST",
        headers: {
          Accept: "application/json",
          "Content-Type": "application/json",
          Authorization: buildBasicAuthHeader(serverKey),
        },
        body: JSON.stringify(snapPayload),
      });
      const midtransJson = (await midtransRes.json().catch(() => ({}))) as Record<string, unknown>;
      if (!midtransRes.ok || !midtransJson.token) {
        const errs = Array.isArray(midtransJson.error_messages)
          ? (midtransJson.error_messages as string[])
          : [];
        return res.status(midtransRes.status || 502).json({
          error: "Midtrans Snap menolak pembuatan transaksi.",
          status_message: errs.join("; ") || String(midtransJson.status_message || "Snap error"),
          error_messages: errs,
        });
      }

      snapToken = String(midtransJson.token || "");
      redirectUrl = String(midtransJson.redirect_url || "");
    }

    await db
      .collection("payment_gateway_transactions")
      .doc(orderId)
      .set(
        {
          id: orderId,
          orderId,
          invoiceId: invoiceId || `inv_topup_${studentId}`,
          invoiceNumber,
          studentId,
          studentName,
          payerName,
          grossAmount,
          purposeType,
          channel,
          provider:
            channel === "QRIS_CORE"
              ? "Midtrans QRIS"
              : channel === "BRI_VA"
                ? "Midtrans BRI VA"
                : "Midtrans Snap",
          snapToken,
          redirectUrl,
          qrStringOrUrl: qrString || qrUrl,
          vaNumber,
          status: "PENDING",
          paymentTypeRaw: paymentType,
          isSandbox: !isProduction,
          isReconciled: false,
          createdByUid: caller.uid,
          createdAt: formatIndonesianDate(),
          updatedAt: Date.now(),
        },
        { merge: true }
      );

    return res.status(200).json({
      orderId,
      snapToken,
      redirectUrl,
      order_id: orderId,
      snap_token: snapToken,
      token: snapToken,
      redirect_url: redirectUrl,
      qr_string: qrString || undefined,
      qr_url: qrUrl || undefined,
      va_number: vaNumber || undefined,
      transaction_status: transactionStatus,
      payment_type: paymentType,
    });
  } catch (err) {
    if (err instanceof HttpError) {
      return res.status(err.statusCode).json({ error: err.message });
    }
    console.error("createTransaction error:", err);
    return res.status(500).json({
      error: "Terjadi kesalahan internal saat menghubungi layanan pembayaran.",
    });
  }
}

async function handleMidtransWebhook(req: Request, res: Response): Promise<Response> {
  try {
    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method Not Allowed. Gunakan POST." });
    }

    const payload = (req.body || {}) as Record<string, unknown>;
    const orderId = String(payload.order_id || "").trim();
    const statusCode = String(payload.status_code ?? "").trim();
    const grossAmountRaw = String(payload.gross_amount ?? "").trim();
    const signatureKey = String(payload.signature_key || "").trim();
    const transactionStatus = String(payload.transaction_status || "").trim();
    const fraudStatus = String(payload.fraud_status || "").trim();
    const paymentType = String(payload.payment_type || "midtrans_snap").trim();
    const transactionId = String(payload.transaction_id || "").trim();

    if (!orderId || !isSafeOrderId(orderId) || !transactionStatus) {
      return res.status(400).json({
        error: "Payload webhook tidak valid: order_id dan transaction_status wajib diisi.",
      });
    }

    const { serverKey } = resolveMidtransConfig();
    if (!serverKey) {
      return res.status(500).json({
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada Secret Manager.",
      });
    }

    if (!verifyMidtransSignature(orderId, statusCode, grossAmountRaw, signatureKey, serverKey)) {
      console.warn(`Signature Midtrans tidak valid untuk order: ${orderId}`);
      return res.status(403).json({ error: "Signature Midtrans tidak valid." });
    }

    const paidAmount = sanitizeAmount(grossAmountRaw);
    const shouldCredit = isSettledMidtransStatus(transactionStatus, fraudStatus);
    const mappedGatewayStatus = mapGatewayStatus(transactionStatus, fraudStatus);
    const nowMs = Date.now();
    const todayFormatted = formatIndonesianDate(new Date(nowMs));

    let resultSummary = {
      credited: false,
      alreadyProcessed: false,
      studentId: "",
      amount: paidAmount,
      expectedAmount: 0,
      amountMismatch: false,
    };

    const gwRef = db.collection("payment_gateway_transactions").doc(orderId);
    const pmTxId = `pm_gw_${orderId}`;
    const pmRef = db.collection("pocket_money_transactions").doc(pmTxId);

    await db.runTransaction(async (tx) => {
      // 1. READ PHASE
      const [gwSnap, pmSnap] = await Promise.all([tx.get(gwRef), tx.get(pmRef)]);
      const gwData = gwSnap.exists ? (gwSnap.data() || {}) : {};

      const customField3 = String(payload.custom_field3 || "");
      const [cfPurpose, cfStudentName] = customField3.includes("|")
        ? customField3.split("|", 2)
        : ["", customField3];

      const invoiceId = String(gwData.invoiceId || payload.custom_field2 || "").trim();
      const studentIdentifier = String(
        gwData.studentId || payload.custom_field1 || payload.student_id || ""
      ).trim();
      const purposeType = String(gwData.purposeType || cfPurpose || "").trim();
      const invoiceNumber = String(gwData.invoiceNumber || orderId).trim();
      const isTopUp = isTopUpTransaction(purposeType, invoiceId, String(gwData.provider || ""));
      const alreadyReconciled = Boolean(gwData.isReconciled) || pmSnap.exists;
      const shouldSettle = shouldCredit && !alreadyReconciled;
      const expectedAmount = sanitizeAmount(gwData.grossAmount ?? gwData.expectedAmount);
      const amountMismatch =
        shouldSettle && hasExpectedAmountMismatch(expectedAmount, paidAmount);

      const studentSnap =
        shouldSettle && studentIdentifier
          ? await findStudentDocumentInTx(tx, studentIdentifier)
          : null;
      const invRef = shouldSettle && invoiceId ? db.collection("invoices").doc(invoiceId) : null;
      const invSnap = invRef ? await tx.get(invRef) : null;

      if (shouldSettle) {
        if (paidAmount <= 0) {
          throw new HttpError(400, "Nominal gross_amount webhook tidak valid.");
        }
        if (isTopUp && (!studentSnap || !studentSnap.exists)) {
          throw new HttpError(404, "Dokumen santri tidak ditemukan untuk transaksi top-up.");
        }
        if (invSnap && invSnap.exists) {
          const invData = invSnap.data() || {};
          const expectedStudentId = studentSnap?.id || studentIdentifier;
          if (invData.studentId && expectedStudentId && String(invData.studentId) !== expectedStudentId) {
            throw new HttpError(409, "Relasi santri pada tagihan tidak cocok.");
          }
        }
      }

      const resolvedStudentId = studentSnap?.id || studentIdentifier;

      // 2. WRITE PHASE
      tx.set(
        gwRef,
        {
          id: String(gwData.id || orderId),
          orderId,
          studentId: resolvedStudentId,
          // A settled amount that differs from the amount recorded at creation is
          // quarantined for manual reconciliation instead of being credited.
          status: amountMismatch ? "PENDING" : mappedGatewayStatus,
          paymentTypeRaw: paymentType,
          midtransTransactionId: transactionId,
          transactionStatusRaw: transactionStatus,
          fraudStatusRaw: fraudStatus,
          grossAmount: expectedAmount || paidAmount,
          paidAmount,
          amountMismatch,
          isReconciled: alreadyReconciled || (shouldCredit && !amountMismatch),
          updatedAt: nowMs,
        },
        { merge: true }
      );

      if (amountMismatch) {
        resultSummary = {
          credited: false,
          alreadyProcessed: false,
          studentId: resolvedStudentId,
          amount: paidAmount,
          expectedAmount,
          amountMismatch: true,
        };
        return;
      }

      if (!shouldSettle) {
        resultSummary = {
          credited: false,
          alreadyProcessed: alreadyReconciled,
          studentId: resolvedStudentId,
          amount: paidAmount,
          expectedAmount,
          amountMismatch: false,
        };
        return;
      }

      const studentData = studentSnap && studentSnap.exists ? (studentSnap.data() || {}) : {};
      const resolvedStudentName = String(
        studentData.fullName || gwData.studentName || cfStudentName || "Santri"
      ).trim();
      const resolvedStudentNis = String(studentData.nis || "").trim();
      const resolvedGuardianName = String(
        gwData.payerName || studentData.guardianName || "Wali Santri"
      ).trim();

      if (isTopUp && studentSnap && studentSnap.exists) {
        if (typeof studentData.pocketMoneyBalance === "number") {
          tx.update(studentSnap.ref, {
            pocketMoneyBalance: admin.firestore.FieldValue.increment(paidAmount),
            updatedAt: nowMs,
          });
        } else {
          const legacyBalance = Number(studentData.pocketMoney ?? 0);
          tx.set(
            studentSnap.ref,
            {
              pocketMoneyBalance: Math.max(0, legacyBalance + paidAmount),
              updatedAt: nowMs,
            },
            { merge: true }
          );
        }

        tx.set(pmRef, {
          id: pmTxId,
          orderId,
          studentId: resolvedStudentId,
          studentName: resolvedStudentName,
          type: "IN",
          amount: paidAmount,
          categoryPurpose: `Top Up Uang Saku Midtrans (${paymentType})`,
          date: todayFormatted,
          referenceNo: transactionId || orderId,
          recordedBy: "Midtrans Webhook Otomatis",
          notes: `Setoran otomatis Midtrans (${orderId}) status ${transactionStatus}`,
          cycleNumber: 1,
          isArchivedDepleted: false,
          status: "COMPLETED",
          debtAmount: 0,
          repaidAmount: 0,
          repaidAt: "",
          paymentType,
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
          updatedAt: nowMs,
        });
      }

      let receiptTitle = isTopUp
        ? "Top Up Uang Saku (Midtrans)"
        : "Pembayaran Syahriah (Midtrans)";
      if (invRef && invSnap && invSnap.exists) {
        const invData = invSnap.data() || {};
        receiptTitle = String(invData.title || receiptTitle);
        const totalAmount = Number(invData.amount || paidAmount || 0);
        const currentPaid = Number(invData.paidAmount || 0);
        const nextPaid =
          totalAmount > 0 ? Math.min(totalAmount, currentPaid + paidAmount) : currentPaid + paidAmount;
        const isFullyPaid = totalAmount > 0 && nextPaid >= totalAmount;

        tx.set(
          invRef,
          {
            paidAmount: nextPaid,
            status: isFullyPaid ? "LUNAS" : "SEBAGIAN",
            paymentMethod: `Midtrans (${paymentType})`,
            lastOrderId: orderId,
            updatedAt: nowMs,
            settledAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }

      const receiptNumber = `KWT-GW-${orderId}`;
      const receiptRef = db.collection("receipts").doc(receiptNumber);
      tx.set(
        receiptRef,
        {
          receiptNumber,
          transactionRef: transactionId || orderId,
          invoiceNumber,
          studentId: resolvedStudentId,
          studentName: resolvedStudentName,
          studentNis: resolvedStudentNis,
          guardianName: resolvedGuardianName,
          paymentTitle: receiptTitle,
          amount: paidAmount,
          paymentMethod: `Midtrans (${paymentType})`,
          issuedDate: todayFormatted,
          treasurerName: "Sistem Otomatis Midtrans",
          notes: "Pembayaran terverifikasi otomatis oleh Midtrans Webhook.",
          updatedAt: nowMs,
        },
        { merge: true }
      );

      resultSummary = {
        credited: true,
        alreadyProcessed: false,
        studentId: resolvedStudentId,
        amount: paidAmount,
        expectedAmount,
        amountMismatch: false,
      };
    });

    if (resultSummary.amountMismatch) {
      console.error(
        `Nominal webhook Midtrans tidak cocok untuk order ${orderId}: expected=${resultSummary.expectedAmount} paid=${resultSummary.amount}. Transaksi dikarantina untuk rekonsiliasi manual.`
      );
    }

    return res.status(200).json({
      received: true,
      orderId,
      transactionStatus,
      gatewayStatus: mappedGatewayStatus,
      ...resultSummary,
    });
  } catch (err) {
    if (err instanceof HttpError) {
      return res.status(err.statusCode).json({ error: err.message });
    }
    console.error("Error memproses webhook Midtrans:", err);
    return res.status(500).json({
      error: "Gagal memproses webhook Midtrans.",
    });
  }
}

const app = express();
app.use(
  cors({
    origin: (origin, callback) => {
      if (!origin) {
        callback(null, true);
        return;
      }
      if (ALLOWED_ORIGINS.includes(origin)) {
        callback(null, true);
        return;
      }
      callback(new Error("Origin tidak diizinkan oleh kebijakan CORS."));
    },
  })
);
app.use(express.json({ limit: "256kb" }));

app.get("/health", (_req: Request, res: Response) => {
  res.status(200).json({
    ok: true,
    service: "niswa-midtrans-backend",
    mode: MIDTRANS_IS_PRODUCTION ? "production" : "sandbox",
    serverKeyConfigured: Boolean((process.env.MIDTRANS_SERVER_KEY || "").trim()),
    clientKeyConfigured: Boolean((process.env.MIDTRANS_CLIENT_KEY || "").trim()),
    webhookUrlConfigured: Boolean(MIDTRANS_WEBHOOK_URL),
  });
});

app.post("/createTransaction", handleCreateTransaction);
app.post("/create-snap-transaction", handleCreateTransaction);
app.post("/checkout", handleCreateTransaction);

app.post("/", handleMidtransWebhook);
app.post("/webhook", handleMidtransWebhook);
app.post("/midtrans-webhook", handleMidtransWebhook);
app.post("/midtransWebhook", handleMidtransWebhook);

app.get("/status/:orderId", async (req: Request, res: Response) => {
  try {
    const caller = await verifyFirebaseCaller(req);
    const orderId = String(req.params.orderId || "").trim();
    if (!orderId || !isSafeOrderId(orderId)) {
      return res.status(400).json({ error: "Format orderId tidak valid." });
    }

    const gwSnap = await db.collection("payment_gateway_transactions").doc(orderId).get();
    if (gwSnap.exists) {
      const gwData = gwSnap.data() || {};
      const studentId = String(gwData.studentId || "");
      if (!canAccessStudentPayment(caller, studentId)) {
        return res.status(403).json({
          error: "Anda tidak memiliki izin melihat status transaksi ini.",
        });
      }
    } else if (!canAccessStudentPayment(caller, "")) {
      return res.status(403).json({
        error: "Transaksi tidak ditemukan atau akses ditolak.",
      });
    }

    const { serverKey, apiBaseUrl } = resolveMidtransConfig();
    if (!serverKey) {
      return res.status(500).json({
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada server.",
      });
    }

    const midtransRes = await fetch(`${apiBaseUrl}/v2/${encodeURIComponent(orderId)}/status`, {
      method: "GET",
      headers: {
        Accept: "application/json",
        Authorization: buildBasicAuthHeader(serverKey),
      },
    });
    const body = await midtransRes.json().catch(() => ({}));
    return res.status(midtransRes.status).json(body);
  } catch (err) {
    if (err instanceof HttpError) {
      return res.status(err.statusCode).json({ error: err.message });
    }
    console.error("status check error:", err);
    return res.status(500).json({
      error: "Gagal mengecek status transaksi pembayaran.",
    });
  }
});

function authErrorCode(error: unknown): string {
  return error && typeof error === "object" && "code" in error
    ? String((error as { code?: unknown }).code || "")
    : "";
}

/**
 * Resolves the Firebase Auth account for a `users` document.
 *
 * The Android app historically writes both `users/{uid}` and
 * `users/{localUserId}` mirrors. Prefer an explicit `uid` field, then the
 * document ID, then the document email (for local-ID documents whose role was
 * changed through the managed-user sync path).
 */
async function resolveAuthUserForStorageClaims(
  documentId: string,
  userData: Record<string, unknown> | undefined
): Promise<admin.auth.UserRecord | null> {
  const candidates = [...new Set([
    String(userData?.uid || "").trim(),
    documentId.trim(),
  ].filter(Boolean))];

  for (const candidate of candidates) {
    try {
      return await admin.auth().getUser(candidate);
    } catch (error) {
      if (authErrorCode(error) !== "auth/user-not-found") {
        throw error;
      }
    }
  }

  const email = String(userData?.email || "").trim();
  if (!email) {
    return null;
  }
  try {
    return await admin.auth().getUserByEmail(email);
  } catch (error) {
    if (authErrorCode(error) === "auth/user-not-found") {
      return null;
    }
    throw error;
  }
}

/**
 * Keeps Firebase Auth custom claims aligned with the Firestore user document.
 *
 * `storage.rules` reads `role` and `linkedStudentId` from the ID token because
 * Storage rules cannot perform a Firestore `get()` against this project's
 * named database. Deleting or deactivating the user document clears those
 * claims at the next token refresh.
 */
export const syncStorageClaims = onDocumentWritten(
  {
    document: "users/{userId}",
    database: FIRESTORE_DATABASE_ID,
    region: "asia-southeast2",
  },
  async (event) => {
    const documentId = String(event.params.userId || "").trim();
    if (!documentId) {
      return;
    }

    const beforeSnap = event.data?.before;
    const afterSnap = event.data?.after;
    const beforeData = beforeSnap?.exists ? beforeSnap.data() : undefined;
    const afterData = afterSnap?.exists ? afterSnap.data() : undefined;
    const beforeClaims = buildStorageClaims(beforeData);
    const afterClaims = buildStorageClaims(afterData);

    // Avoid Auth Admin calls for unrelated profile/preference writes.
    if (afterData && JSON.stringify(beforeClaims) === JSON.stringify(afterClaims)) {
      return;
    }

    const authUser = await resolveAuthUserForStorageClaims(
      documentId,
      afterData ?? beforeData
    );
    if (!authUser) {
      console.warn(`Storage claims sync skipped; no Auth user found for users/${documentId}.`);
      return;
    }

    await admin.auth().setCustomUserClaims(authUser.uid, afterClaims);
  }
);

export const createTransaction = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  async (req, res) => {
    await handleCreateTransaction(req, res);
  }
);

export const midtransWebhook = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  async (req, res) => {
    await handleMidtransWebhook(req, res);
  }
);

export const midtransProxy = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  app
);


// ============================================================================
// Credential -> custom token exchange (#4)
//
// Login kredensial lokal (username/password) tetap diverifikasi di perangkat
// agar login offline tetap berfungsi, tetapi sesi tersebut tidak otomatis
// memiliki sesi Firebase Auth. Endpoint ini memverifikasi ulang kredensial
// di server (mirror urutan lookup client: students -> users) lalu menerbitkan
// custom token dengan claims yang sama seperti trigger syncStorageClaims.
// Kegagalan autentikasi selalu generik agar tidak membocorkan keberadaan akun,
// dan percobaan gagal dibatasi per username untuk menahan brute-force.
// ============================================================================

const LOGIN_ATTEMPT_WINDOW_MS = 15 * 60 * 1000;
const LOGIN_MAX_FAILURES = 10;
const LOGIN_LOCK_MS = 15 * 60 * 1000;

function loginAttemptKey(usernameLower: string): string {
  return crypto.createHash("sha256").update(usernameLower, "utf8").digest("hex");
}

async function isLoginLockedOut(usernameLower: string): Promise<boolean> {
  const snap = await db
    .collection("login_attempts")
    .doc(loginAttemptKey(usernameLower))
    .get();
  if (!snap.exists) return false;
  return Number(snap.get("lockedUntilMs") || 0) > Date.now();
}

async function recordLoginFailure(usernameLower: string): Promise<void> {
  const now = Date.now();
  const ref = db.collection("login_attempts").doc(loginAttemptKey(usernameLower));
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const data = snap.exists ? snap.data() : undefined;
    const windowStart = Number(data?.windowStartMs || 0);
    const inWindow = windowStart > 0 && now - windowStart < LOGIN_ATTEMPT_WINDOW_MS;
    const failures = inWindow ? Number(data?.failures || 0) + 1 : 1;
    tx.set(
      ref,
      {
        failures,
        windowStartMs: inWindow ? windowStart : now,
        lockedUntilMs: failures >= LOGIN_MAX_FAILURES ? now + LOGIN_LOCK_MS : 0,
        updatedAt: now,
      },
      { merge: true },
    );
  });
}

async function clearLoginAttempts(usernameLower: string): Promise<void> {
  await db
    .collection("login_attempts")
    .doc(loginAttemptKey(usernameLower))
    .delete()
    .catch(() => undefined);
}

type CredentialAccount = {
  uid: string;
  role: string;
  linkedStudentId: string | null;
  staffDocData?: Record<string, unknown>;
};

async function findDocByField(
  collection: string,
  field: string,
  candidates: string[],
): Promise<admin.firestore.QueryDocumentSnapshot | null> {
  for (const candidate of candidates) {
    const snap = await db
      .collection(collection)
      .where(field, "==", candidate)
      .limit(1)
      .get();
    if (!snap.empty) return snap.docs[0];
  }
  return null;
}

const STAFF_ROLES_EXCLUDED_FROM_CREDENTIAL_LOGIN = new Set(["STUDENT", "GUARDIAN"]);

function isUsableStaffDoc(data: Record<string, unknown>): boolean {
  return (
    data.isActive === true &&
    !STAFF_ROLES_EXCLUDED_FROM_CREDENTIAL_LOGIN.has(
      String(data.role || "").trim().toUpperCase(),
    )
  );
}

/**
 * Mirror of the client's loginWithCredentials lookup order. Only explicit
 * username fields are queryable server-side; accounts that still rely on the
 * client-side derived fallback usernames (blank fields) keep working locally
 * but cannot mint a token until their username is provisioned explicitly.
 */
async function resolveCredentialAccount(
  usernameRaw: string,
  passwordRaw: string,
): Promise<CredentialAccount | null> {
  const usernameLower = usernameRaw.trim().toLowerCase();
  const password = passwordRaw.trim();
  const candidates = [...new Set([usernameRaw.trim(), usernameLower])].filter(Boolean);

  const studentDoc = await findDocByField("students", "studentUsername", candidates);
  if (studentDoc) {
    const data = studentDoc.data() as Record<string, unknown>;
    if (verifyStoredPassword(password, String(data.studentPassword || ""))) {
      return {
        uid: `usr_student_${studentDoc.id}`,
        role: "STUDENT",
        linkedStudentId: studentDoc.id,
      };
    }
    return null;
  }

  const guardianDoc = await findDocByField("students", "guardianUsername", candidates);
  if (guardianDoc) {
    const data = guardianDoc.data() as Record<string, unknown>;
    if (verifyStoredPassword(password, String(data.guardianPassword || ""))) {
      const guardianId = String(data.guardianId || "").trim();
      return {
        uid: guardianId || `usr_guardian_${guardianDoc.id}`,
        role: "GUARDIAN",
        linkedStudentId: guardianDoc.id,
      };
    }
    return null;
  }

  const staffDoc = await findDocByField("users", "username", candidates);
  if (staffDoc) {
    const data = staffDoc.data() as Record<string, unknown>;
    if (
      isUsableStaffDoc(data) &&
      verifyStoredPassword(password, String(data.password || ""))
    ) {
      return {
        uid: staffDoc.id,
        role: String(data.role || "").trim().toUpperCase(),
        linkedStudentId: String(data.linkedStudentId || "").trim() || null,
        staffDocData: data,
      };
    }
    // Fall through: a blank-username doc may still match via effective fallback below.
  }

  // Blank-username staff docs: match the role-based effective username fallback.
  const fallbackRoles = [
    "SUPER_ADMIN",
    "ADMIN",
    "TEACHER",
    "TREASURER",
    "DIRECTOR",
    "STUDENT_OFFICER",
  ];
  for (const role of fallbackRoles) {
    if (effectiveStaffUsername(role, "", "") !== usernameLower) continue;
    const snap = await db.collection("users").where("role", "==", role).limit(20).get();
    for (const doc of snap.docs) {
      const data = doc.data() as Record<string, unknown>;
      if (String(data.username || "").trim()) continue;
      if (!isUsableStaffDoc(data)) continue;
      if (verifyStoredPassword(password, String(data.password || ""))) {
        return {
          uid: doc.id,
          role,
          linkedStudentId: String(data.linkedStudentId || "").trim() || null,
          staffDocData: data,
        };
      }
    }
  }
  return null;
}

async function handleExchangeCredentialForCustomToken(
  req: Request,
  res: Response,
): Promise<void> {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method tidak diizinkan." });
    return;
  }
  let body: Record<string, unknown> = {};
  if (typeof req.body === "string") {
    try {
      body = JSON.parse(req.body) as Record<string, unknown>;
    } catch {
      body = {};
    }
  } else if (req.body && typeof req.body === "object") {
    body = req.body as Record<string, unknown>;
  }
  const usernameRaw = String(body.username || "");
  const passwordRaw = String(body.password || "");
  const usernameLower = usernameRaw.trim().toLowerCase();
  if (
    !usernameLower ||
    !passwordRaw.trim() ||
    usernameRaw.length > 64 ||
    passwordRaw.length > 256
  ) {
    res.status(400).json({ error: "Kredensial tidak valid." });
    return;
  }
  try {
    if (await isLoginLockedOut(usernameLower)) {
      res.status(429).json({ error: "Terlalu banyak percobaan. Coba lagi nanti." });
      return;
    }
    const account = await resolveCredentialAccount(usernameRaw, passwordRaw);
    if (!account) {
      await recordLoginFailure(usernameLower);
      res.status(401).json({ error: "Kredensial tidak valid." });
      return;
    }
    await clearLoginAttempts(usernameLower);
    const claims = account.staffDocData
      ? buildStorageClaims(account.staffDocData)
      : buildStorageClaims({
          role: account.role,
          linkedStudentId: account.linkedStudentId || "",
          isActive: true,
        });
    const token = await admin.auth().createCustomToken(account.uid, claims);
    res.status(200).json({
      token,
      uid: account.uid,
      role: account.role,
      linkedStudentId: account.linkedStudentId,
    });
  } catch (error) {
    console.error("exchangeCredentialForCustomToken gagal:", error);
    res.status(500).json({ error: "Layanan autentikasi tidak tersedia." });
  }
}

export const exchangeCredentialForCustomToken = onRequest(
  { region: "asia-southeast2" },
  async (req, res) => {
    await handleExchangeCredentialForCustomToken(req, res);
  },
);

export { app };

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  app.listen(port, () => {
    console.log(`NISWA Midtrans Backend aktif di port ${port}`);
  });
}
