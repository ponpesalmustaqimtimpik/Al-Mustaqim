import * as crypto from "crypto";

/**
 * Pure Midtrans helpers and Storage-claim derivation.
 *
 * This module intentionally has no Firebase/infrastructure dependencies so unit
 * tests import the exact production logic instead of duplicating it.
 */

export type GatewayStatus = "PENDING" | "SETTLEMENT" | "EXPIRE" | "CANCEL" | "FAILURE";

export function buildBasicAuthHeader(serverKey: string): string {
  const token = Buffer.from(`${serverKey}:`, "utf8").toString("base64");
  return `Basic ${token}`;
}

export function sanitizeAmount(rawAmount: unknown): number {
  const parsed = Number(rawAmount);
  if (!Number.isFinite(parsed) || parsed <= 0) return 0;
  return Math.round(parsed);
}

/**
 * Returns true only when an expected amount was recorded at transaction
 * creation and the settled webhook amount does not match it. Legacy gateway
 * documents without an expected amount return false so in-flight payments are
 * not retroactively blocked; new `createTransaction` calls always persist
 * `grossAmount`.
 */
export function hasExpectedAmountMismatch(expectedAmount: unknown, paidAmount: number): boolean {
  const expected = sanitizeAmount(expectedAmount);
  return expected > 0 && paidAmount !== expected;
}

export function formatIndonesianDate(date = new Date()): string {
  const months = [
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
  ];
  const dd = String(date.getDate()).padStart(2, "0");
  const mmm = months[date.getMonth()] || "Jan";
  const yyyy = date.getFullYear();
  return `${dd} ${mmm} ${yyyy}`;
}

export function isSafeOrderId(orderId: string): boolean {
  return /^[A-Za-z0-9._-]{3,80}$/.test(orderId);
}

export function verifyMidtransSignature(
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

export function isSettledMidtransStatus(transactionStatus: string, fraudStatus: string): boolean {
  const normalizedStatus = transactionStatus.trim().toLowerCase();
  const normalizedFraud = fraudStatus.trim().toLowerCase();
  if (normalizedStatus === "settlement" || normalizedStatus === "success") {
    return true;
  }
  if (normalizedStatus === "capture") {
    return normalizedFraud !== "challenge" && normalizedFraud !== "deny";
  }
  return false;
}

export function mapGatewayStatus(
  transactionStatus: string,
  fraudStatus: string
): GatewayStatus {
  const normalizedStatus = transactionStatus.trim().toLowerCase();
  const normalizedFraud = fraudStatus.trim().toLowerCase();
  if (normalizedStatus === "capture") {
    if (normalizedFraud === "deny") return "CANCEL";
    if (normalizedFraud === "challenge") return "PENDING";
    return "SETTLEMENT";
  }
  if (normalizedStatus === "settlement" || normalizedStatus === "success") return "SETTLEMENT";
  if (normalizedStatus === "expire") return "EXPIRE";
  if (normalizedStatus === "cancel" || normalizedStatus === "deny") return "CANCEL";
  if (normalizedStatus === "failure") return "FAILURE";
  return "PENDING";
}

export function isTopUpTransaction(purposeType: string, invoiceId: string, itemTitle: string): boolean {
  const upperPurpose = purposeType.trim().toUpperCase();
  if (upperPurpose === "TOPUP_SALDO" || upperPurpose === "TOP_UP") return true;
  if (invoiceId.startsWith("inv_topup_") || invoiceId.startsWith("INV/STR/")) return true;
  const lowerTitle = itemTitle.toLowerCase();
  return (
    lowerTitle.includes("uang saku") ||
    lowerTitle.includes("top up") ||
    lowerTitle.includes("setoran saldo")
  );
}

/**
 * Derives the Firebase Auth custom claims consumed by `storage.rules`.
 *
 * Storage rules cannot call Firestore in the named database used by this
 * project, so the callable/token-visible source of truth is encoded as:
 * - `role`: normalized uppercase role from the active `users/{uid}` document
 * - `linkedStudentId`: guardian/student linkage, when present
 *
 * Inactive, missing, or deleted user documents intentionally produce no
 * claims. Returning `{}` is also how a previously privileged token is revoked
 * at the next token refresh.
 */
export function buildStorageClaims(
  userData: Record<string, unknown> | null | undefined
): Record<string, string> {
  if (!userData || userData.isActive !== true) {
    return {};
  }

  const claims: Record<string, string> = {};
  const role = String(userData.role || "").trim().toUpperCase();
  if (role) {
    claims.role = role;
  }

  const linkedStudentId = String(userData.linkedStudentId || "").trim();
  if (linkedStudentId) {
    claims.linkedStudentId = linkedStudentId;
  }

  return claims;
}

const PBKDF2_PREFIX = "pbkdf2_sha256";
const PBKDF2_MAX_ITERATIONS = 1_000_000;

export function isPbkdf2HashString(value: string): boolean {
  const parts = value.trim().split("$");
  if (parts.length !== 4 || parts[0] !== PBKDF2_PREFIX) return false;
  const iterations = Number.parseInt(parts[1], 10);
  if (!Number.isInteger(iterations) || iterations < 1 || iterations > PBKDF2_MAX_ITERATIONS) {
    return false;
  }
  return (
    /^[0-9a-fA-F]+$/.test(parts[2]) &&
    parts[2].length % 2 === 0 &&
    parts[2].length / 2 >= 8 &&
    /^[0-9a-fA-F]+$/.test(parts[3]) &&
    parts[3].length % 2 === 0 &&
    parts[3].length / 2 >= 16
  );
}

export function isLegacySha256HexString(value: string): boolean {
  return /^[0-9a-fA-F]{64}$/.test(value.trim());
}

/**
 * Mirrors the Android PasswordHasher.verifyPassword contract (PBKDF2-HMAC-SHA256
 * and legacy unsalted SHA-256 hex, constant-time compares, fail-closed for
 * stored plaintext) so the credential-exchange endpoint verifies passwords
 * exactly like the client does.
 */
export function verifyStoredPassword(candidate: string, stored: string): boolean {
  const cleanCandidate = candidate.trim();
  const cleanStored = stored.trim();
  if (!cleanCandidate || !cleanStored) return false;
  if (isPbkdf2HashString(cleanStored)) {
    const parts = cleanStored.split("$");
    const iterations = Number.parseInt(parts[1], 10);
    const salt = Buffer.from(parts[2], "hex");
    const expected = Buffer.from(parts[3], "hex");
    if (expected.length === 0) return false;
    const actual = crypto.pbkdf2Sync(
      cleanCandidate,
      salt,
      iterations,
      expected.length,
      "sha256",
    );
    return crypto.timingSafeEqual(actual, expected);
  }
  if (isLegacySha256HexString(cleanStored)) {
    const actualHex = crypto
      .createHash("sha256")
      .update(cleanCandidate, "utf8")
      .digest("hex");
    const actualBuf = Buffer.from(actualHex, "utf8");
    const expectedBuf = Buffer.from(cleanStored.toLowerCase(), "utf8");
    return (
      actualBuf.length === expectedBuf.length &&
      crypto.timingSafeEqual(actualBuf, expectedBuf)
    );
  }
  return false; // Fail-closed: stored plaintext never verifies.
}

const STAFF_USERNAME_FALLBACKS: Record<string, string> = {
  SUPER_ADMIN: "widodo",
  ADMIN: "admin",
  TEACHER: "musyrif.tahfidz",
  TREASURER: "bendahara",
  DIRECTOR: "pengasuh",
  STUDENT_OFFICER: "pengurus.putri",
};

/**
 * Mirrors UserProfile.effectiveUsername fallbacks for blank usernames.
 */
export function effectiveStaffUsername(role: string, username: string, name: string): string {
  const explicit = username.trim();
  if (explicit) return explicit;
  const fallback = STAFF_USERNAME_FALLBACKS[role];
  if (fallback) return fallback;
  const first = name.trim().split(/\s+/)[0]?.toLowerCase() ?? "";
  if (role === "GUARDIAN") return first ? `wali.${first}` : "";
  if (role === "STUDENT") return first ? `santri.${first}` : "";
  return "";
}
