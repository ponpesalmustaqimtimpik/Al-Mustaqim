/**
 * Standalone unit tests for Midtrans webhook signature & status mapping logic.
 * Run with: node --test functions/test/webhook.test.js
 */
const crypto = require("node:crypto");
const { test } = require("node:test");
const assert = require("node:assert/strict");

function verifyMidtransSignature(orderId, statusCode, grossAmount, signatureKey, serverKey) {
  if (!orderId || !statusCode || !grossAmount || !signatureKey || !serverKey) {
    return false;
  }
  const raw = `${orderId}${statusCode}${grossAmount}${serverKey}`;
  const expectedHex = crypto.createHash("sha512").update(raw, "utf8").digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "utf8");
  const actualBuf = Buffer.from(String(signatureKey).trim().toLowerCase(), "utf8");
  if (expectedBuf.length !== actualBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

function mapGatewayStatus(transactionStatus, fraudStatus) {
  const s = String(transactionStatus || "").trim().toLowerCase();
  const f = String(fraudStatus || "").trim().toLowerCase();
  if (s === "capture") {
    if (f === "deny") return "CANCEL";
    if (f === "challenge") return "PENDING";
    return "SETTLEMENT";
  }
  if (s === "settlement" || s === "success") return "SETTLEMENT";
  if (s === "expire") return "EXPIRE";
  if (s === "cancel" || s === "deny") return "CANCEL";
  if (s === "failure") return "FAILURE";
  return "PENDING";
}

test("verifyMidtransSignature accepts valid SHA-512 signature and rejects tampered payload", () => {
  const serverKey = "SB-Mid-server-test-key";
  const sig = crypto
    .createHash("sha512")
    .update("ORDER-12320050000.00" + serverKey, "utf8")
    .digest("hex");

  assert.equal(verifyMidtransSignature("ORDER-123", "200", "50000.00", sig, serverKey), true);
  assert.equal(verifyMidtransSignature("ORDER-123", "200", "10000.00", sig, serverKey), false);
  assert.equal(verifyMidtransSignature("ORDER-123", "200", "50000.00", "bad", serverKey), false);
});

test("mapGatewayStatus handles capture fraud_status properly", () => {
  assert.equal(mapGatewayStatus("capture", "accept"), "SETTLEMENT");
  assert.equal(mapGatewayStatus("capture", "challenge"), "PENDING");
  assert.equal(mapGatewayStatus("capture", "deny"), "CANCEL");
  assert.equal(mapGatewayStatus("settlement", ""), "SETTLEMENT");
  assert.equal(mapGatewayStatus("expire", ""), "EXPIRE");
  assert.equal(mapGatewayStatus("failure", ""), "FAILURE");
});
