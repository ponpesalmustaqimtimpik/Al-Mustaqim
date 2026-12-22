/**
 * NISWA (SIMP Al-Mustaqim) — Firebase Cloud Functions (Midtrans Webhook)
 *
 * Variabel Lingkungan Wajib (lihat `functions/.env.example` & Firebase Secret Manager):
 * - MIDTRANS_SERVER_KEY    : (Secret) Server Key Midtrans (SB-Mid-server-* Sandbox / Mid-server-* Production)
 * - MIDTRANS_CLIENT_KEY    : Client Key Midtrans yang dipasangkan dengan environment aktif
 * - MIDTRANS_IS_PRODUCTION : "false" (Sandbox) atau "true" (Production Live)
 * - MIDTRANS_WEBHOOK_URL   : URL endpoint publik fungsi ini yang didaftarkan di Dashboard Midtrans
 * - FIRESTORE_DATABASE_ID  : ID named Firestore database pondok
 */
import * as crypto from "crypto";
import cors from "cors";
import express, { Request, Response } from "express";
import * as admin from "firebase-admin";
import { onRequest } from "firebase-functions/v2/https";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8";
const MIDTRANS_IS_PRODUCTION =
  String(process.env.MIDTRANS_IS_PRODUCTION || "false").toLowerCase() === "true";
const MIDTRANS_WEBHOOK_URL = (process.env.MIDTRANS_WEBHOOK_URL || "").trim();

const db = admin.firestore();
if (FIRESTORE_DATABASE_ID && FIRESTORE_DATABASE_ID !== "(default)") {
  db.settings({
    databaseId: FIRESTORE_DATABASE_ID,
    ignoreUndefinedProperties: true,
  } as admin.firestore.Settings);
}

interface MidtransWebhookPayload {
  order_id?: string;
  status_code?: string | number;
  gross_amount?: string | number;
  signature_key?: string;
  transaction_status?: string;
  fraud_status?: string;
  payment_type?: string;
  transaction_id?: string;
  custom_field1?: string;
  custom_field2?: string;
  custom_field3?: string;
  student_id?: string;
}

class HttpError extends Error {
  readonly statusCode: number;

  constructor(statusCode: number, message: string) {
    super(message);
    this.statusCode = statusCode;
  }
}

function sanitizeAmount(rawAmount: unknown): number {
  const parsed = Number(rawAmount);
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return 0;
  }
  return Math.round(parsed);
}

function formatIndonesianDate(date = new Date()): string {
  const months = [
    "Jan",
    "Feb",
    "Mar",
    "Apr",
    "Mei",
    "Jun",
    "Jul",
    "Agu",
    "Sep",
    "Okt",
    "Nov",
    "Des",
  ];
  const dd = String(date.getDate()).padStart(2, "0");
  const mmm = months[date.getMonth()] || "Jan";
  const yyyy = date.getFullYear();
  return `${dd} ${mmm} ${yyyy}`;
}

/**
 * Memverifikasi signature SHA-512 resmi Midtrans:
 * SHA512(order_id + status_code + gross_amount + ServerKey)
 */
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
  const rawString = `${orderId}${statusCode}${grossAmount}${serverKey}`;
  const expectedHex = crypto.createHash("sha512").update(rawString, "utf8").digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "utf8");
  const actualBuf = Buffer.from(signatureKey.trim().toLowerCase(), "utf8");
  if (expectedBuf.length !== actualBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

/**
 * Mengembalikan true jika status Midtrans menandakan dana sukses masuk
 * ('settlement' atau 'capture' tanpa status fraud 'challenge'/'deny').
 */
function isSettledMidtransStatus(transactionStatus: string, fraudStatus: string): boolean {
  const normalizedStatus = transactionStatus.trim().toLowerCase();
  const normalizedFraud = fraudStatus.trim().toLowerCase();

  if (normalizedStatus === "settlement") {
    return true;
  }
  if (normalizedStatus === "capture") {
    return normalizedFraud !== "challenge" && normalizedFraud !== "deny";
  }
  return false;
}

function mapGatewayStatus(
  transactionStatus: string,
  fraudStatus: string
): "PENDING" | "SETTLEMENT" | "EXPIRE" | "CANCEL" | "FAILURE" {
  if (isSettledMidtransStatus(transactionStatus, fraudStatus)) {
    return "SETTLEMENT";
  }
  const normalized = transactionStatus.trim().toLowerCase();
  if (normalized === "expire") return "EXPIRE";
  if (normalized === "cancel" || normalized === "deny") return "CANCEL";
  if (normalized === "failure") return "FAILURE";
  return "PENDING";
}

/**
 * Mencari dokumen santri di koleksi `students` berdasarkan ID dokumen, field `id`, atau `nis`.
 */
async function findStudentDocumentInTx(
  tx: admin.firestore.Transaction,
  studentIdentifier: string
): Promise<admin.firestore.DocumentSnapshot | null> {
  if (!studentIdentifier) {
    return null;
  }

  const directRef = db.collection("students").doc(studentIdentifier);
  const directSnap = await tx.get(directRef);
  if (directSnap.exists) {
    return directSnap;
  }

  const byIdSnap = await tx.get(
    db.collection("students").where("id", "==", studentIdentifier).limit(1)
  );
  if (!byIdSnap.empty) {
    return byIdSnap.docs[0];
  }

  const byNisSnap = await tx.get(
    db.collection("students").where("nis", "==", studentIdentifier).limit(1)
  );
  if (!byNisSnap.empty) {
    return byNisSnap.docs[0];
  }

  return null;
}

async function handleMidtransWebhook(req: Request, res: Response): Promise<Response> {
  try {
    const payload = (req.body || {}) as MidtransWebhookPayload;
    const orderId = String(payload.order_id || "").trim();
    const statusCode = String(payload.status_code ?? "").trim();
    const grossAmountRaw = String(payload.gross_amount ?? "").trim();
    const signatureKey = String(payload.signature_key || "").trim();
    const transactionStatus = String(payload.transaction_status || "").trim();
    const fraudStatus = String(payload.fraud_status || "").trim();
    const paymentType = String(payload.payment_type || "midtrans_snap").trim();
    const transactionId = String(payload.transaction_id || "").trim();

    if (!orderId || !transactionStatus) {
      return res.status(400).json({
        error: "Payload webhook tidak valid: order_id dan transaction_status wajib diisi.",
      });
    }

    const serverKey = (process.env.MIDTRANS_SERVER_KEY || "").trim();
    if (!serverKey) {
      return res.status(500).json({
        error: "MIDTRANS_SERVER_KEY belum dikonfigurasi pada environment/Secret Manager.",
      });
    }

    if (!verifyMidtransSignature(orderId, statusCode, grossAmountRaw, signatureKey, serverKey)) {
      console.warn(`Signature Midtrans tidak valid untuk order: ${orderId}`);
      return res.status(403).json({ error: "Signature Midtrans tidak valid." });
    }

    const paidAmount = sanitizeAmount(grossAmountRaw);
    const shouldCreditBalance = isSettledMidtransStatus(transactionStatus, fraudStatus);
    const mappedGatewayStatus = mapGatewayStatus(transactionStatus, fraudStatus);
    const nowMs = Date.now();
    const todayFormatted = formatIndonesianDate(new Date(nowMs));

    let transactionResult = {
      credited: false,
      alreadyProcessed: false,
      studentId: "",
      amount: paidAmount,
    };

    const gwRef = db.collection("payment_gateway_transactions").doc(orderId);
    const pmTxId = `pm_gw_${orderId}`;
    const pmRef = db.collection("pocket_money_transactions").doc(pmTxId);

    await db.runTransaction(async (tx) => {
      // 1. Fase Baca (Read Phase)
      const [gwSnap, pmSnap] = await Promise.all([tx.get(gwRef), tx.get(pmRef)]);
      const gwData = gwSnap.exists ? gwSnap.data() || {} : {};

      const customField3 = String(payload.custom_field3 || "");
      const [, cfStudentName] = customField3.includes("|")
        ? customField3.split("|", 2)
        : ["", customField3];

      const studentIdentifier = String(
        gwData.studentId || payload.custom_field1 || payload.student_id || ""
      ).trim();

      const alreadyReconciled = Boolean(gwData.isReconciled) || pmSnap.exists;

      const studentSnap =
        shouldCreditBalance && !alreadyReconciled && studentIdentifier
          ? await findStudentDocumentInTx(tx, studentIdentifier)
          : null;

      if (shouldCreditBalance && !alreadyReconciled) {
        if (paidAmount <= 0) {
          throw new HttpError(
            400,
            `Nominal gross_amount tidak valid untuk order ${orderId}.`
          );
        }
        if (!studentIdentifier || !studentSnap || !studentSnap.exists) {
          throw new HttpError(
            404,
            `Dokumen santri tidak ditemukan di Firestore untuk order ${orderId} (studentId=${studentIdentifier || "-"}).`
          );
        }
      }

      const resolvedStudentId = studentSnap?.id || studentIdentifier;

      // 2. Fase Tulis (Write Phase)
      tx.set(
        gwRef,
        {
          id: String(gwData.id || orderId),
          orderId,
          studentId: resolvedStudentId,
          status: mappedGatewayStatus,
          paymentTypeRaw: paymentType,
          midtransTransactionId: transactionId,
          transactionStatusRaw: transactionStatus,
          fraudStatusRaw: fraudStatus,
          isReconciled: alreadyReconciled || shouldCreditBalance,
          updatedAt: nowMs,
        },
        { merge: true }
      );

      if (!shouldCreditBalance) {
        transactionResult = {
          credited: false,
          alreadyProcessed: alreadyReconciled,
          studentId: resolvedStudentId,
          amount: paidAmount,
        };
        return;
      }

      if (alreadyReconciled) {
        transactionResult = {
          credited: false,
          alreadyProcessed: true,
          studentId: resolvedStudentId,
          amount: paidAmount,
        };
        return;
      }

      if (!studentSnap) {
        throw new HttpError(404, `Dokumen santri tidak ditemukan untuk order ${orderId}.`);
      }

      const studentData = studentSnap.data() || {};
      const resolvedStudentName = String(
        studentData.fullName || gwData.studentName || cfStudentName || "Santri"
      ).trim();

      // Perbarui pocketMoneyBalance secara atomik pada dokumen santri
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

      // Catat transaksi setoran ke koleksi pocket_money_transactions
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

      transactionResult = {
        credited: true,
        alreadyProcessed: false,
        studentId: resolvedStudentId,
        amount: paidAmount,
      };
    });

    return res.status(200).json({
      received: true,
      orderId,
      transactionStatus,
      gatewayStatus: mappedGatewayStatus,
      ...transactionResult,
    });
  } catch (err) {
    if (err instanceof HttpError) {
      return res.status(err.statusCode).json({ error: err.message });
    }
    console.error("Error memproses webhook Midtrans:", err);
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
  res.status(200).json({
    ok: true,
    service: "niswa-midtrans-webhook",
    mode: MIDTRANS_IS_PRODUCTION ? "production" : "sandbox",
    firestoreDatabaseId: FIRESTORE_DATABASE_ID,
    serverKeyConfigured: Boolean((process.env.MIDTRANS_SERVER_KEY || "").trim()),
    clientKeyConfigured: Boolean((process.env.MIDTRANS_CLIENT_KEY || "").trim()),
    webhookUrlConfigured: Boolean(MIDTRANS_WEBHOOK_URL),
  });
});

app.post("/", handleMidtransWebhook);
app.post("/webhook", handleMidtransWebhook);
app.post("/midtrans-webhook", handleMidtransWebhook);
app.post("/midtransWebhook", handleMidtransWebhook);

export const midtransWebhook = onRequest(
  {
    region: "asia-southeast2",
    secrets: ["MIDTRANS_SERVER_KEY"],
  },
  app
);

export { app };

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  app.listen(port, () => {
    console.log(
      `Midtrans webhook Express server aktif di port ${port} (Firestore DB: ${FIRESTORE_DATABASE_ID})`
    );
  });
}
