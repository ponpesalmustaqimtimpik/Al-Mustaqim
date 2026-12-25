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
  hasExpectedAmountMismatch,
  isSafeOrderId,
  isSettledMidtransStatus,
  mapGatewayStatus,
  sanitizeAmount,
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
