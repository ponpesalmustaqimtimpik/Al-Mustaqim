/**
 * NISWA (SIMP Al-Mustaqim) — Firebase Cloud Functions Gen 2 (TypeScript)
 *
 * Menyediakan 3 ekspor utama:
 * 1) `createTransaction`: Endpoint aman untuk membuat transaksi Midtrans Snap / Core API (QRIS & BRI VA)
 *    menggunakan MIDTRANS_SERVER_KEY di sisi server tanpa membocorkannya ke APK.
 * 2) `midtransWebhook`: Callback resmi Midtrans untuk verifikasi signature SHA-512 dan pembaruan atomik Firestore:
 *    - `payment_gateway_transactions/{orderId}`
 *    - `pocket_money_transactions/pm_gw_{orderId}` & `students/{studentId}.pocketMoneyBalance` (untuk Top-Up)
 *    - `invoices/{invoiceId}` -> status `LUNAS` / `SEBAGIAN` (untuk Syahriah / Tagihan)
 *    - `receipts/rcp_gw_{orderId}` (kuitansi digital otomatis)
 * 3) `midtransProxy`: Express router gabungan (`/createTransaction`, `/checkout`, `/status/:orderId`, `/midtrans-webhook`).
 */

import * as crypto from "crypto";
import cors from "cors";
import express, { Request, Response } from "express";
import { getApps, initializeApp } from "firebase-admin/app";
import { FieldValue, Firestore, getFirestore } from "firebase-admin/firestore";
import { onRequest } from "firebase-functions/v2/https";

const DEFAULT_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8";

if (getApps().length === 0) {
  initializeApp();
}

function getDb(): Firestore {
  const app = getApps()[0];
  if (!DEFAULT_DATABASE_ID || DEFAULT_DATABASE_ID === "(default)") {
    return getFirestore(app);
  }
  return getFirestore(app, DEFAULT_DATABASE_ID);
}

interface MidtransConfig {
  serverKey: string;
  clientKey: string;
  isProduction: boolean;
  webhookUrl: string;
  snapBaseUrl: string;
  apiBaseUrl: string;
}

function resolveMidtransConfig(isProductionOverride?: boolean): MidtransConfig {
  const serverKey = (process.env.MIDTRANS_SERVER_KEY || "").trim();
  const clientKey = (process.env.MIDTRANS_CLIENT_KEY || "").trim();
  const webhookUrl = (process.env.MIDTRANS_WEBHOOK_URL || "").trim();
  const envProd =
    String(process.env.MIDTRANS_IS_PRODUCTION || "false").toLowerCase() === "true";
  // Jika server dikonfigurasi ke Production, kunci mode Production (cegah downgrade dari request client).
  const isProduction = envProd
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

function buildBasicAuthHeader(serverKey: string): string {
  const token = Buffer.from(`${serverKey}:`, "utf8").toString("base64");
  return `Basic ${token}`;
}

function sanitizeAmount(rawAmount: unknown): number {
  const parsed = Number(rawAmount);
  if (!Number.isFinite(parsed) || parsed <= 0) return 0;
  return Math.round(parsed);
}

function formatIndonesianDate(date = new Date()): string {
  const months = [
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
  ];
  const dd = String(date.getDate()).padStart(2, "0");
  const mmm = months[date.getMonth()] || "Jan";
  const yyyy = date.getFullYear();
  return `${dd} ${mmm} ${yyyy}`;
}

function mapMidtransToGatewayStatus(
  rawStatus?: string,
  fraudStatus?: string
): "PENDING" | "SETTLEMENT" | "EXPIRE" | "CANCEL" | "FAILURE" {
  const status = String(rawStatus || "").toLowerCase();
  const fraud = String(fraudStatus || "").toLowerCase();
  if (status === "capture") {
    return fraud === "challenge" ? "PENDING" : "SETTLEMENT";
  }
  if (status === "settlement" || status === "success") return "SETTLEMENT";
  if (status === "expire") return "EXPIRE";
  if (status === "cancel" || status === "deny") return "CANCEL";
  if (status === "failure") return "FAILURE";
  return "PENDING";
}

function verifyMidtransSignature(
  orderId: string,
  statusCode: string,
  grossAmount: string,
  signatureKey: string,
  serverKey: string
): boolean {
  if (!orderId || !statusCode || !grossAmount || !signatureKey || !serverKey) {
    return false;
  }
  const payload = `${orderId}${statusCode}${grossAmount}${serverKey}`;
  const expectedHex = crypto.createHash("sha512").update(payload, "utf8").digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "utf8");
  const actualBuf = Buffer.from(signatureKey.trim().toLowerCase(), "utf8");
  if (expectedBuf.length !== actualBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

function isTopUpTransaction(purposeType: string, invoiceId: string, itemTitle: string): boolean {
  const upperPurpose = purposeType.trim().toUpperCase();
  if (upperPurpose === "TOPUP_SALDO" || upperPurpose === "TOP_UP") return true;
  if (invoiceId.startsWith("inv_topup_") || invoiceId.startsWith("INV/STR/")) return true;
  const lowerTitle = itemTitle.toLowerCase();
  return lowerTitle.includes("uang saku") || lowerTitle.includes("top up") || lowerTitle.includes("setoran saldo");
}

interface CustomerDetailsInput {
  first_name?: string;
  firstName?: string;
  email?: string;
  phone?: string;
}

/**
 * Handler `createTransaction`:
 * Menerima (studentId, amount/grossAmount, customerDetails) serta metadata invoice/channel,
 * lalu memanggil Midtrans Snap API atau Core API (QRIS / BRI VA) secara aman.
 */
async function handleCreateTransaction(req: Request, res: Response): Promise<Response> {
  try {
    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method Not Allowed. Gunakan POST." });
    }

    const body = (req.body || {}) as Record<string, unknown>;
    const customer = ((body.customerDetails || body.customer_details || {}) as CustomerDetailsInput);

    const studentId = String(body.studentId || body.student_id || "").trim();
    const grossAmount = sanitizeAmount(body.amount ?? body.grossAmount ?? body.gross_amount);
    const channel = String(body.channel || "SNAP_ALL").trim().toUpperCase();
    const invoiceId = String(body.invoiceId || body.invoice_id || "").trim();
    const orderId =
      String(body.orderId || body.order_id || "").trim() ||
      `NISWA-${studentId || "SANTRI"}-${Date.now().toString().slice(-6)}`;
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
    const purposeType = String(
      body.purposeType ||
        body.purpose_type ||
        (isTopUpTransaction("", invoiceId, String(body.itemTitle || body.item_title || ""))
          ? "TOPUP_SALDO"
          : "TAGIHAN")
    ).trim();
    const itemTitle = String(
      body.itemTitle ||
        body.item_title ||
        (purposeType === "TOPUP_SALDO"
          ? `Top Up Uang Saku ${studentName}`
          : `Pembayaran Syahriah ${studentName}`)
    )
      .trim()
      .slice(0, 50);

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
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada Firebase Functions Secret Manager.",
      });
    }

    if (!studentId || grossAmount <= 0) {
      return res.status(400).json({
        error: "Parameter studentId dan amount/grossAmount (> 0) wajib diisi.",
      });
    }

    let snapToken = "";
    let redirectUrl = "";
    let qrString = "";
    let qrUrl = "";
    let vaNumber = "";
    let paymentType = channel === "QRIS_CORE" ? "qris" : channel === "BRI_VA" ? "bank_transfer" : "snap";
    let transactionStatus = "pending";

    if (channel === "QRIS_CORE" || channel === "BRI_VA") {
      // Midtrans Core API v2 Direct Charge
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
      if (!coreRes.ok || (coreJson.status_code && !["200", "201"].includes(String(coreJson.status_code)))) {
        return res.status(coreRes.status >= 400 ? coreRes.status : 502).json({
          error: "Midtrans Core API menolak pembuatan transaksi.",
          status_message: String(coreJson.status_message || "Core API error"),
        });
      }

      const actions = Array.isArray(coreJson.actions) ? (coreJson.actions as Array<Record<string, unknown>>) : [];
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
      // Midtrans Snap API
      const snapPayload = {
        transaction_details: {
          order_id: orderId,
          gross_amount: grossAmount,
        },
        credit_card: {
          secure: true,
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

    const db = getDb();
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
    console.error("createTransaction error:", err);
    return res.status(500).json({
      error: "Terjadi kesalahan internal saat menghubungi Midtrans.",
      detail: err instanceof Error ? err.message : String(err),
    });
  }
}

/**
 * Handler `midtransWebhook`:
 * Menerima callback otomatis dari Midtrans saat transaksi sukses (`settlement` / `capture` / `success`).
 * Memperbarui `payment_gateway_transactions`, menambahkan `pocket_money_transactions` +
 * menaikkan `students/{studentId}.pocketMoneyBalance` (jika top-up), melunasi `invoices` (`LUNAS`),
 * serta menerbitkan kuitansi di `receipts` dalam satu transaksi Firestore atomik.
 */
async function handleMidtransWebhook(req: Request, res: Response): Promise<Response> {
  try {
    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method Not Allowed. Gunakan POST." });
    }

    const payload = (req.body || {}) as Record<string, unknown>;
    const orderId = String(payload.order_id || "").trim();
    const statusCode = String(payload.status_code || "").trim();
    const grossAmountRaw = String(payload.gross_amount || "").trim();
    const signatureKey = String(payload.signature_key || "").trim();
    const transactionStatus = String(payload.transaction_status || "").trim();
    const fraudStatus = String(payload.fraud_status || "").trim();
    const paymentType = String(payload.payment_type || "midtrans_snap").trim();
    const transactionId = String(payload.transaction_id || "").trim();

    const { serverKey } = resolveMidtransConfig();
    if (!serverKey) {
      return res.status(500).json({ error: "MIDTRANS_SERVER_KEY belum diatur." });
    }

    const isValidSig = verifyMidtransSignature(
      orderId,
      statusCode,
      grossAmountRaw,
      signatureKey,
      serverKey
    );
    if (!isValidSig) {
      console.warn("Invalid Midtrans signature for order:", orderId);
      return res.status(403).json({ error: "Invalid Midtrans signature_key." });
    }

    const mappedStatus = mapMidtransToGatewayStatus(transactionStatus, fraudStatus);
    const db = getDb();
    const gwRef = db.collection("payment_gateway_transactions").doc(orderId);
    const nowMs = Date.now();
    const todayFormatted = formatIndonesianDate(new Date(nowMs));
    const paidAmount = sanitizeAmount(grossAmountRaw);

    await db.runTransaction(async (tx) => {
      // 1. READ PHASE (Wajib di Firestore Transaction sebelum melakukan write)
      const gwSnap = await tx.get(gwRef);
      const gwData = gwSnap.exists ? (gwSnap.data() || {}) : {};

      const customField3 = String(payload.custom_field3 || "");
      const [cfPurpose, cfStudentName] = customField3.includes("|")
        ? customField3.split("|", 2)
        : ["", customField3];

      const invoiceId = String(gwData.invoiceId || payload.custom_field2 || "").trim();
      const studentId = String(gwData.studentId || payload.custom_field1 || "").trim();
      const studentName = String(gwData.studentName || cfStudentName || "Santri").trim();
      const invoiceNumber = String(gwData.invoiceNumber || orderId).trim();
      const purposeType = String(gwData.purposeType || cfPurpose || "").trim();
      const alreadyReconciled = Boolean(gwData.isReconciled);
      const shouldSettle = mappedStatus === "SETTLEMENT" && !alreadyReconciled;

      const isTopUp = isTopUpTransaction(purposeType, invoiceId, String(gwData.provider || ""));

      const studentRef = studentId ? db.collection("students").doc(studentId) : null;
      const studentSnap = shouldSettle && studentRef ? await tx.get(studentRef) : null;

      const invRef = invoiceId ? db.collection("invoices").doc(invoiceId) : null;
      const invSnap = shouldSettle && invRef ? await tx.get(invRef) : null;

      // 2. WRITE PHASE
      tx.set(
        gwRef,
        {
          id: String(gwData.id || orderId),
          orderId,
          status: mappedStatus,
          paymentTypeRaw: paymentType,
          midtransTransactionId: transactionId,
          transactionStatusRaw: transactionStatus,
          fraudStatusRaw: fraudStatus,
          isReconciled: alreadyReconciled || mappedStatus === "SETTLEMENT",
          updatedAt: nowMs,
        },
        { merge: true }
      );

      if (!shouldSettle) {
        return;
      }

      const studentData = studentSnap && studentSnap.exists ? (studentSnap.data() || {}) : {};
      const resolvedStudentName = String(studentData.fullName || studentName).trim();
      const resolvedStudentNis = String(studentData.nis || "").trim();
      const resolvedGuardianName = String(
        gwData.payerName || studentData.guardianName || "Wali Santri"
      ).trim();

      if (isTopUp && studentId) {
        // A. Top-up uang saku otomatis: catat di pocket_money_transactions & tambah pocketMoneyBalance santri
        const pmTxId = `pm_gw_${orderId}`;
        const pmRef = db.collection("pocket_money_transactions").doc(pmTxId);
        tx.set(
          pmRef,
          {
            id: pmTxId,
            studentId,
            studentName: resolvedStudentName,
            type: "IN",
            amount: paidAmount,
            categoryPurpose: `Top Up Uang Saku Midtrans (${paymentType})`,
            date: todayFormatted,
            referenceNo: transactionId || orderId,
            recordedBy: "Midtrans Webhook Otomatis",
            notes: `Setoran otomatis Midtrans (${orderId}) telah terverifikasi`,
            cycleNumber: 1,
            isArchivedDepleted: false,
            status: "COMPLETED",
            debtAmount: 0,
            repaidAmount: 0,
            repaidAt: "",
            updatedAt: nowMs,
          },
          { merge: true }
        );

        if (studentRef) {
          const prevBalance = Number(studentData.pocketMoneyBalance ?? studentData.pocketMoney ?? 0);
          tx.set(
            studentRef,
            {
              pocketMoneyBalance: Math.max(0, prevBalance + paidAmount),
              updatedAt: nowMs,
            },
            { merge: true }
          );
        }
      }

      // B. Jika ada dokumen tagihan (Syahriah / iuran lain), lunasi status ke LUNAS / SEBAGIAN
      let receiptTitle = isTopUp ? "Top Up Uang Saku (Midtrans)" : "Pembayaran Syahriah (Midtrans)";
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
            settledAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }

      // C. Terbitkan Kuitansi Digital Resmi di koleksi `receipts`
      const receiptNumber = `KWT-GW-${orderId}`;
      const receiptRef = db.collection("receipts").doc(receiptNumber);
      tx.set(
        receiptRef,
        {
          receiptNumber,
          transactionRef: transactionId || orderId,
          invoiceNumber,
          studentId,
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
    });

    return res.status(200).json({
      received: true,
      orderId,
      status: mappedStatus,
    });
  } catch (err) {
    console.error("midtransWebhook error:", err);
    return res.status(500).json({
      error: "Gagal memproses webhook Midtrans.",
      detail: err instanceof Error ? err.message : String(err),
    });
  }
}

const app = express();
app.use(cors({ origin: true }));
app.use(express.json({ limit: "256kb" }));

app.get("/health", (_req: Request, res: Response) => {
  const cfg = resolveMidtransConfig();
  res.status(200).json({
    ok: true,
    service: "niswa-midtrans-proxy",
    mode: cfg.isProduction ? "production" : "sandbox",
    firestoreDatabaseId: DEFAULT_DATABASE_ID,
    serverKeyConfigured: Boolean(cfg.serverKey),
    clientKeyConfigured: Boolean(cfg.clientKey),
    webhookUrlConfigured: Boolean(cfg.webhookUrl),
  });
});

app.post("/createTransaction", handleCreateTransaction);
app.post("/create-snap-transaction", handleCreateTransaction);
app.post("/checkout", handleCreateTransaction);
app.post("/midtransWebhook", handleMidtransWebhook);
app.post("/midtrans-webhook", handleMidtransWebhook);

app.get("/status/:orderId", async (req: Request, res: Response) => {
  try {
    const orderId = String(req.params.orderId || "").trim();
    if (!orderId) {
      return res.status(400).json({ error: "orderId wajib diisi." });
    }
    const { serverKey, apiBaseUrl } = resolveMidtransConfig();
    if (!serverKey) {
      return res.status(500).json({
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada server.",
      });
    }

    const midtransRes = await fetch(
      `${apiBaseUrl}/v2/${encodeURIComponent(orderId)}/status`,
      {
        method: "GET",
        headers: {
          Accept: "application/json",
          Authorization: buildBasicAuthHeader(serverKey),
        },
      }
    );
    const body = await midtransRes.json().catch(() => ({}));
    return res.status(midtransRes.status).json(body);
  } catch (err) {
    console.error("status check error:", err);
    return res.status(500).json({
      error: "Gagal mengecek status transaksi Midtrans.",
      detail: err instanceof Error ? err.message : String(err),
    });
  }
});

// Ekspor 1: Cloud Function khusus createTransaction
export const createTransaction = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  handleCreateTransaction
);

// Ekspor 2: Cloud Function khusus midtransWebhook
export const midtransWebhook = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  handleMidtransWebhook
);

// Ekspor 3: Express Router terpadu (`/checkout`, `/status/:orderId`, `/createTransaction`, `/midtransWebhook`)
export const midtransProxy = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  app
);

// Standalone Express mode (untuk Node.js / Cloud Run / local testing)
if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  app.listen(port, () => {
    console.log(
      `NISWA Midtrans Proxy aktif di port ${port} (Firestore DB: ${DEFAULT_DATABASE_ID})`
    );
  });
}
