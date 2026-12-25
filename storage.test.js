/**
 * Security Rules tests for Firebase Storage (`storage.rules`).
 * Run via:
 *   firebase emulators:exec --only storage "node --test storage.test.js"
 */
const fs = require("node:fs");
const path = require("node:path");
const { before, after, beforeEach, test } = require("node:test");
const assert = require("node:assert/strict");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { ref, uploadBytes, getBytes, deleteObject } = require("firebase/storage");

const PROJECT_ID = "niswa-storage-rules-test";
const SMALL_JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]);

let testEnv;

before(async () => {
  const rulesPath = path.join(__dirname, "storage.rules");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    storage: {
      rules: fs.readFileSync(rulesPath, "utf8"),
      host: "127.0.0.1",
      port: 9199,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  await testEnv.clearStorage();
});

test("unauthenticated users cannot read or upload student photos", async () => {
  const anon = testEnv.unauthenticatedContext().storage();
  const target = ref(anon, "students/s1/photo.jpg");
  await assertFails(uploadBytes(target, SMALL_JPEG, { contentType: "image/jpeg" }));
  await assertFails(getBytes(target));
});

test("guardian can upload image only for linked student with valid metadata", async () => {
  const guardian = testEnv.authenticatedContext("guardian-1", {
    role: "GUARDIAN",
    isActive: true,
    linkedStudentId: "s1",
  }).storage();

  const ownRef = ref(guardian, "students/s1/photo.jpg");
  await assertSucceeds(
    uploadBytes(ownRef, SMALL_JPEG, {
      contentType: "image/jpeg",
      customMetadata: { uploadedBy: "guardian-1" },
    })
  );

  const otherRef = ref(guardian, "students/s2/photo.jpg");
  await assertFails(
    uploadBytes(otherRef, SMALL_JPEG, {
      contentType: "image/jpeg",
      customMetadata: { uploadedBy: "guardian-1" },
    })
  );
});

test("non-image upload is rejected even for authenticated staff", async () => {
  const staff = testEnv.authenticatedContext("staff-1", {
    role: "ADMIN",
    isActive: true,
  }).storage();

  const target = ref(staff, "students/s1/malware.html");
  await assertFails(
    uploadBytes(target, new Uint8Array([0x3c, 0x68, 0x74, 0x6d, 0x6c, 0x3e]), {
      contentType: "text/html",
      customMetadata: { uploadedBy: "staff-1" },
    })
  );
});

test("guardian cannot delete payment proofs", async () => {
  const admin = testEnv.authenticatedContext("admin-1", {
    role: "ADMIN",
    isActive: true,
  }).storage();
  const guardian = testEnv.authenticatedContext("guardian-1", {
    role: "GUARDIAN",
    isActive: true,
    linkedStudentId: "s1",
  }).storage();

  const proofPath = "payment_proofs/s1/proof.jpg";
  await assertSucceeds(
    uploadBytes(ref(admin, proofPath), SMALL_JPEG, {
      contentType: "image/jpeg",
      customMetadata: { uploadedBy: "admin-1" },
    })
  );
  await assertFails(deleteObject(ref(guardian, proofPath)));
  // storage.rules intentionally makes payment_proofs append-only
  // (`allow update, delete: if false`), so even admins cannot delete proofs.
  await assertFails(deleteObject(ref(admin, proofPath)));
});

test("storage rules file exists and denies fallback paths", async () => {
  const rulesText = fs.readFileSync(path.join(__dirname, "storage.rules"), "utf8");
  assert.match(rulesText, /allow read, write: if false;/);
});
