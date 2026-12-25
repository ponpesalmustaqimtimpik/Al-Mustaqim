/**
 * Unit tests for production Midtrans helpers and Storage-claim derivation.
 *
 * Run `npm test` from `functions/` (it builds TypeScript first), or
 * `npm run build && node --test test/webhook.test.js`.
 */
const crypto = require("node:crypto");
const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  buildStorageClaims,
  effectiveStaffUsername,
  hasExpectedAmountMismatch,
  isPbkdf2HashString,
  isSafeOrderId,
  isSettledMidtransStatus,
  mapGatewayStatus,
  sanitizeAmount,
  verifyStoredPassword,
  verifyMidtransSignature,
} = require("../lib/midtransLogic");

test("verifyMidtransSignature accepts valid SHA-512 signature and rejects tampered payload", () => {
  const serverKey = "SB-Mid-server-test-key";
  const sig = crypto
    .createHash("sha512")
    .update("ORDER-12320050000.00" + serverKey, "utf8")
    .digest("hex");

  assert.equal(verifyMidtransSignature("ORDER-123", "200", "50000.00", sig, serverKey), true);
  assert.equal(verifyMidtransSignature("ORDER-123", "200", "10000.00", sig, serverKey), false);
  assert.equal(verifyMidtransSignature("ORDER-123", "200", "50000.00", "bad", serverKey), false);
  assert.equal(verifyMidtransSignature("ORDER-123", "200", "50000.00", sig, ""), false);
});

test("mapGatewayStatus handles capture fraud_status properly", () => {
  assert.equal(mapGatewayStatus("capture", "accept"), "SETTLEMENT");
  assert.equal(mapGatewayStatus("capture", "challenge"), "PENDING");
  assert.equal(mapGatewayStatus("capture", "deny"), "CANCEL");
  assert.equal(mapGatewayStatus("settlement", ""), "SETTLEMENT");
  assert.equal(mapGatewayStatus("expire", ""), "EXPIRE");
  assert.equal(mapGatewayStatus("failure", ""), "FAILURE");
});

test("settlement detection does not credit challenged captures", () => {
  assert.equal(isSettledMidtransStatus("settlement", "accept"), true);
  assert.equal(isSettledMidtransStatus("capture", "accept"), true);
  assert.equal(isSettledMidtransStatus("capture", "challenge"), false);
  assert.equal(isSettledMidtransStatus("capture", "deny"), false);
  assert.equal(isSettledMidtransStatus("pending", "accept"), false);
});

test("amount and order-id sanitizers fail closed", () => {
  assert.equal(sanitizeAmount("50000.00"), 50000);
  assert.equal(sanitizeAmount("50000.49"), 50000);
  assert.equal(sanitizeAmount(""), 0);
  assert.equal(sanitizeAmount("-1"), 0);
  assert.equal(sanitizeAmount("not-a-number"), 0);

  assert.equal(isSafeOrderId("NISWA-STR-123"), true);
  assert.equal(isSafeOrderId("bad order/id"), false);
  assert.equal(isSafeOrderId("x"), false);
});

test("expected amount mismatch is detected only when an expected amount exists", () => {
  assert.equal(hasExpectedAmountMismatch(50000, 50000), false);
  assert.equal(hasExpectedAmountMismatch(50000, 10000), true);
  assert.equal(hasExpectedAmountMismatch("50000.00", 50000), false);
  assert.equal(hasExpectedAmountMismatch(undefined, 10000), false);
  assert.equal(hasExpectedAmountMismatch(0, 10000), false);
});

test("buildStorageClaims only exposes claims for active linked users", () => {
  assert.deepEqual(
    buildStorageClaims({
      isActive: true,
      role: " guardian ",
      linkedStudentId: " san_001 ",
    }),
    { role: "GUARDIAN", linkedStudentId: "san_001" }
  );

  assert.deepEqual(
    buildStorageClaims({
      isActive: true,
      role: "treasurer",
      linkedStudentId: "",
    }),
    { role: "TREASURER" }
  );

  assert.deepEqual(buildStorageClaims({ isActive: false, role: "ADMIN" }), {});
  assert.deepEqual(buildStorageClaims({ role: "ADMIN" }), {});
  assert.deepEqual(buildStorageClaims(undefined), {});
  assert.deepEqual(buildStorageClaims(null), {});
});

test("verifyStoredPassword accepts PBKDF2 hashes and rejects wrong passwords", () => {
  const saltHex = "00112233445566778899aabbccddeeff";
  const digest = crypto
    .pbkdf2Sync("Rahasia123", Buffer.from(saltHex, "hex"), 1000, 32, "sha256")
    .toString("hex");
  const stored = `pbkdf2_sha256$1000$${saltHex}$${digest}`;
  assert.equal(isPbkdf2HashString(stored), true);
  assert.equal(verifyStoredPassword("Rahasia123", stored), true);
  assert.equal(verifyStoredPassword("Salah123", stored), false);
});

test("verifyStoredPassword accepts legacy SHA-256 and fails closed on plaintext", () => {
  const legacy = crypto.createHash("sha256").update("admin123", "utf8").digest("hex");
  assert.equal(verifyStoredPassword("admin123", legacy), true);
  assert.equal(verifyStoredPassword("admin123", legacy.toUpperCase()), true);
  assert.equal(verifyStoredPassword("salah", legacy), false);
  // Stored plaintext must never authenticate (fail-closed), even when identical.
  assert.equal(verifyStoredPassword("admin123", "admin123"), false);
  assert.equal(verifyStoredPassword("x", "pbkdf2_sha256$abc$zz$yy"), false);
  assert.equal(verifyStoredPassword("", legacy), false);
  assert.equal(isPbkdf2HashString("pbkdf2_sha256$0$0011223344556677$00112233445566778899aabbccddeeff"), false);
});

test("effectiveStaffUsername mirrors role fallbacks", () => {
  assert.equal(effectiveStaffUsername("SUPER_ADMIN", "", "X"), "widodo");
  assert.equal(effectiveStaffUsername("ADMIN", "nova", "X"), "nova");
  assert.equal(effectiveStaffUsername("GUARDIAN", "", "Budi Santoso"), "wali.budi");
  assert.equal(effectiveStaffUsername("STUDENT", "", "Aisyah Putri"), "santri.aisyah");
  assert.equal(effectiveStaffUsername("UNKNOWN_ROLE", "", ""), "");
});
