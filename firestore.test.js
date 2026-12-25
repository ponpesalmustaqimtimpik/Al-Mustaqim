const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const STAFF_UID = "staff_ustaz_01";
const TREASURER_UID = "treasurer_01";
const OFFICER_UID = "officer_01";
const ADMIN_UID = "admin_01";
const GUARDIAN_UID = "guardian_01";
const OTHER_GUARDIAN_UID = "guardian_02";
const ATTACKER_UID = "attacker_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedRoles() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ADMIN_UID).set({
      name: "Admin Pesantren",
      role: "ADMIN",
      roleTitle: "Admin Pesantren",
      isActive: true,
    });
    await db.collection("users").doc(TREASURER_UID).set({
      name: "Bendahara Pesantren",
      role: "TREASURER",
      roleTitle: "Bendahara",
      isActive: true,
    });
    await db.collection("users").doc(STAFF_UID).set({
      name: "Ustaz Pengajar",
      role: "TEACHER",
      roleTitle: "Guru / Asatidz",
      isActive: true,
    });
    await db.collection("users").doc(OFFICER_UID).set({
      name: "Pengurus Santri",
      role: "STUDENT_OFFICER",
      roleTitle: "Pengurus Santri",
      isActive: true,
    });
    await db.collection("users").doc(GUARDIAN_UID).set({
      name: "Wali Farhan",
      role: "GUARDIAN",
      roleTitle: "Wali Santri",
      linkedStudentId: "san_001",
      isActive: true,
    });
    await db.collection("users").doc(OTHER_GUARDIAN_UID).set({
      name: "Wali Lain",
      role: "GUARDIAN",
      roleTitle: "Wali Santri",
      linkedStudentId: "san_002",
      isActive: true,
    });
  });
}

test("Unauthenticated users are denied across all sensitive collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("students").get());
  await assertFails(unauthDb.collection("pocket_money_transactions").get());
  await assertFails(unauthDb.collection("invoices").get());
  await assertFails(unauthDb.collection("operational_expenses").get());
  await assertFails(unauthDb.collection("sync_devices").doc("cluster_full_snapshot").get());
});

test("Email substring spoofing (e.g. fake.admin@gmail.com, hacker.bendahara@gmail.com) is denied", async () => {
  const fakeAdminDb = testEnv.authenticatedContext(ATTACKER_UID, { email: "fake.admin@gmail.com" }).firestore();
  const fakeTreasurerDb = testEnv.authenticatedContext("attacker_bendahara", { email: "evil.bendahara@gmail.com" }).firestore();
  const fakeUstazDb = testEnv.authenticatedContext("attacker_ustaz", { email: "spoof.ustaz@gmail.com" }).firestore();

  await assertFails(fakeAdminDb.collection("students").doc("san_hack").set({ fullName: "Spoof", nis: "000" }));
  await assertFails(fakeTreasurerDb.collection("pocket_money_transactions").doc("tx_hack").set({
    studentId: "san_001",
    amount: 999999,
    status: "COMPLETED",
  }));
  await assertFails(fakeTreasurerDb.collection("operational_expenses").doc("exp_hack").set({
    title: "Fake Expense",
    amount: 500000,
  }));
  await assertFails(fakeUstazDb.collection("attendance_records").doc("att_hack").set({
    studentId: "san_001",
    status: "HADIR",
  }));
});

test("Users collection blocks role/roleTitle self-escalation and cross-user enumeration by non-staff", async () => {
  await seedRoles();

  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Guardian can read own profile, but cannot read admin/other user profile
  await assertSucceeds(guardianDb.collection("users").doc(GUARDIAN_UID).get());
  await assertFails(guardianDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(guardianDb.collection("users").doc(OTHER_GUARDIAN_UID).get());

  // Non-admin staff cannot enumerate other users' profiles (anti-enumeration rules:
  // users read is owner-or-admin only, per firestore.rules).
  await assertFails(staffDb.collection("users").doc(GUARDIAN_UID).get());

  // Self-registration cannot claim privileged roles or spoof Super Admin roleTitle
  await assertFails(attackerDb.collection("users").doc(ATTACKER_UID).set({
    name: "Attacker",
    role: "SUPER_ADMIN",
  }));
  await assertFails(attackerDb.collection("users").doc(ATTACKER_UID).set({
    name: "Attacker",
    role: "STUDENT_OFFICER",
  }));
  await assertFails(attackerDb.collection("users").doc(ATTACKER_UID).set({
    name: "Attacker",
    role: "GUARDIAN",
    roleTitle: "Super Admin",
  }));
  // Self-registration as plain GUARDIAN is allowed
  await assertSucceeds(attackerDb.collection("users").doc(ATTACKER_UID).set({
    name: "Wali Baru",
    role: "GUARDIAN",
    roleTitle: "Wali Santri",
    isActive: true,
  }));

  // Guardian cannot escalate own role, roleTitle, isActive, or linkedStudentId on update
  await assertFails(guardianDb.collection("users").doc(GUARDIAN_UID).update({ roleTitle: "Super Admin" }));
  await assertFails(guardianDb.collection("users").doc(GUARDIAN_UID).update({ linkedStudentId: "san_002" }));
  await assertFails(guardianDb.collection("users").doc(GUARDIAN_UID).update({ role: "TREASURER" }));
  // Guardian can update own non-privileged profile fields (e.g. phone)
  await assertSucceeds(guardianDb.collection("users").doc(GUARDIAN_UID).update({ phone: "08123456789" }));
});

test("Financial collections and cluster_full_snapshot enforce strict tenant & role isolation", async () => {
  await seedRoles();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("students").doc("san_001").set({ fullName: "Muhammad Farhan", nis: "001", pocketMoneyBalance: 50000 });
    await db.collection("students").doc("san_002").set({ fullName: "Ahmad Zaki", nis: "002", pocketMoneyBalance: 75000 });
    await db.collection("pocket_money_transactions").doc("tx_001").set({ studentId: "san_001", amount: 10000, status: "COMPLETED" });
    await db.collection("pocket_money_transactions").doc("tx_002").set({ studentId: "san_002", amount: 15000, status: "COMPLETED" });
    await db.collection("invoices").doc("inv_001").set({ studentId: "san_001", amount: 450000, status: "BELUM_LUNAS" });
    await db.collection("invoices").doc("inv_002").set({ studentId: "san_002", amount: 450000, status: "BELUM_LUNAS" });
    await db.collection("operational_expenses").doc("exp_001").set({ title: "Belanja Dapur", amount: 1200000 });
    await db.collection("sync_devices").doc("cluster_full_snapshot").set({ backupJson: "{\"secret\":true}" });
  });

  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Guardian linked to san_001 can read own child's records only
  await assertSucceeds(guardianDb.collection("students").doc("san_001").get());
  await assertSucceeds(guardianDb.collection("pocket_money_transactions").doc("tx_001").get());
  await assertSucceeds(guardianDb.collection("invoices").doc("inv_001").get());

  // Guardian is DENIED reading another student's records, operational expenses, or full cluster snapshot
  await assertFails(guardianDb.collection("students").doc("san_002").get());
  await assertFails(guardianDb.collection("pocket_money_transactions").doc("tx_002").get());
  await assertFails(guardianDb.collection("invoices").doc("inv_002").get());
  await assertFails(guardianDb.collection("operational_expenses").doc("exp_001").get());
  await assertFails(guardianDb.collection("sync_devices").doc("cluster_full_snapshot").get());

  // Guardian cannot forge self-approved payment proof or write pocket money
  await assertFails(guardianDb.collection("payment_proofs").doc("prf_forged").set({
    studentId: "san_001",
    amount: 450000,
    status: "DITERIMA",
  }));
  await assertSucceeds(guardianDb.collection("payment_proofs").doc("prf_valid").set({
    studentId: "san_001",
    amount: 450000,
    status: "MENUNGGU_VERIFIKASI",
  }));
  await assertFails(guardianDb.collection("payment_proofs").doc("prf_other_child").set({
    studentId: "san_002",
    amount: 450000,
    status: "MENUNGGU_VERIFIKASI",
  }));

  // Treasurer can read and write financial data and verify payment proofs
  await assertSucceeds(treasurerDb.collection("operational_expenses").doc("exp_001").get());
  await assertSucceeds(treasurerDb.collection("pocket_money_transactions").doc("tx_003").set({
    studentId: "san_001",
    amount: 20000,
    status: "COMPLETED",
  }));
  await assertSucceeds(treasurerDb.collection("payment_proofs").doc("prf_valid").update({ status: "DITERIMA" }));

  // Non-treasurer staff cannot mutate student pocketMoneyBalance directly
  await assertFails(staffDb.collection("students").doc("san_001").update({ pocketMoneyBalance: 9999999 }));
  await assertSucceeds(treasurerDb.collection("students").doc("san_001").update({ pocketMoneyBalance: 70000 }));
});

test("Payment gateway creation and mudik GPS/passenger rules block unauthorized tampering", async () => {
  await seedRoles();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("mudik_fleets").doc("flt_01").set({
      id: "flt_01",
      namaArmada: "Bus PO Haryanto 01",
      isGpsLive: false,
    });
  });

  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Linked guardian can initiate PENDING gateway transaction for own child only
  await assertSucceeds(guardianDb.collection("payment_gateway_transactions").doc("gw_1").set({
    orderId: "NISWA-01",
    invoiceId: "inv_01",
    studentId: "san_001",
    grossAmount: 452000,
    status: "PENDING",
  }));
  // Guardian cannot forge SETTLEMENT status or create tx for another student
  await assertFails(guardianDb.collection("payment_gateway_transactions").doc("gw_forged").set({
    orderId: "NISWA-02",
    invoiceId: "inv_01",
    studentId: "san_001",
    grossAmount: 452000,
    status: "SETTLEMENT",
  }));
  await assertFails(guardianDb.collection("payment_gateway_transactions").doc("gw_other").set({
    orderId: "NISWA-03",
    invoiceId: "inv_02",
    studentId: "san_002",
    grossAmount: 452000,
    status: "PENDING",
  }));

  // Guardian cannot spoof live bus GPS or mutate mudik passenger list; staff can
  await assertFails(guardianDb.collection("mudik_fleets").doc("flt_01").update({
    currentLat: -7.3506,
    currentLng: 110.5015,
    isGpsLive: true,
  }));
  await assertSucceeds(staffDb.collection("mudik_fleets").doc("flt_01").update({
    currentLat: -7.3506,
    currentLng: 110.5015,
    isGpsLive: true,
    gpsUpdatedAt: 1731580000000,
  }));
  await assertFails(guardianDb.collection("mudik_passengers").doc("pax_01").set({
    studentId: "san_001",
    fleetId: "flt_01",
  }));
  await assertSucceeds(staffDb.collection("mudik_passengers").doc("pax_01").set({
    studentId: "san_001",
    fleetId: "flt_01",
  }));
});

test("Leave requests: Wali/Santri/Pengurus can create; only Pengurus & Admin can read/verify", async () => {
  await seedRoles();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc("stu_user_01").set({
      role: "STUDENT",
      roleTitle: "Santri",
      linkedStudentId: "san_001",
      isActive: true,
    });
  });

  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const studentDb = testEnv.authenticatedContext("stu_user_01").firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  const payload = {
    id: "lev_01",
    studentId: "san_001",
    studentName: "Muhammad Farhan",
    leaveType: "Izin Pulang",
    reason: "Acara keluarga",
    startDate: "20 Nov 2026",
    endDate: "22 Nov 2026",
    destination: "Semarang",
    status: "PENDING",
    submissionDate: "17 Nov 2026",
  };

  await assertSucceeds(guardianDb.collection("leave_requests").doc("lev_01").set(payload));
  await assertSucceeds(studentDb.collection("leave_requests").doc("lev_02").set({ ...payload, id: "lev_02" }));
  await assertSucceeds(officerDb.collection("leave_requests").doc("lev_03").set({ ...payload, id: "lev_03" }));

  await assertFails(teacherDb.collection("leave_requests").doc("lev_04").set({ ...payload, id: "lev_04" }));
  // Per firestore.rules, Admin (trusted role) may create leave requests as well.
  await assertSucceeds(adminDb.collection("leave_requests").doc("lev_05").set({ ...payload, id: "lev_05" }));

  await assertFails(guardianDb.collection("leave_requests").doc("lev_01").get());
  await assertFails(studentDb.collection("leave_requests").doc("lev_02").get());
  await assertFails(teacherDb.collection("leave_requests").doc("lev_01").get());
  await assertFails(guardianDb.collection("leave_requests").doc("lev_01").update({ status: "APPROVED" }));

  await assertSucceeds(officerDb.collection("leave_requests").doc("lev_01").get());
  await assertSucceeds(adminDb.collection("leave_requests").doc("lev_01").get());
  await assertSucceeds(officerDb.collection("leave_requests").doc("lev_01").update({ status: "APPROVED" }));
  await assertSucceeds(adminDb.collection("leave_requests").doc("lev_02").update({ status: "REJECTED" }));

  // Single unified institutional Cloud account (ponpesalmustaqimtimpik@gmail.com) works for all roles on one database
  // Mirror a real Google-issued token: the bootstrap Super Admin rule
  // requires the verified institutional email.
  const unifiedCloudDb = testEnv
    .authenticatedContext("unified_cloud_device", {
      email: "ponpesalmustaqimtimpik@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(unifiedCloudDb.collection("leave_requests").doc("lev_unified").set({ ...payload, id: "lev_unified" }));
  await assertSucceeds(unifiedCloudDb.collection("leave_requests").doc("lev_unified").get());
});

test("Dapur Santri, WA Message Templates, and Permanent Attendance States enforce RBAC", async () => {
  await seedRoles();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  // dapur_santri: ADMIN, TREASURER, STUDENT_OFFICER diizinkan; TEACHER & GUARDIAN ditolak
  await assertSucceeds(treasurerDb.collection("dapur_santri").doc("active_plan").set({ totalAnggaran: 1900000 }));
  await assertSucceeds(officerDb.collection("dapur_santri").doc("active_plan").get());
  await assertFails(teacherDb.collection("dapur_santri").doc("active_plan").get());
  await assertFails(guardianDb.collection("dapur_santri").doc("active_plan").get());
  await assertFails(guardianDb.collection("dapur_santri").doc("active_plan").set({ totalAnggaran: 1 }));

  // wa_message_templates: hanya ADMIN/SUPER_ADMIN boleh menulis; Staff/Bendahara boleh baca; Wali ditolak
  await assertSucceeds(adminDb.collection("wa_message_templates").doc("PAYMENT_DUE").set({ body: "Halo {nama_wali}" }));
  await assertSucceeds(treasurerDb.collection("wa_message_templates").doc("PAYMENT_DUE").get());
  await assertSucceeds(teacherDb.collection("wa_message_templates").doc("PAYMENT_DUE").get());
  await assertFails(treasurerDb.collection("wa_message_templates").doc("PAYMENT_DUE").set({ body: "Hack" }));
  await assertFails(guardianDb.collection("wa_message_templates").doc("PAYMENT_DUE").get());

  // permanent_attendance_states: Staff/Admin boleh tulis; Wali hanya baca santri tertaut
  await assertSucceeds(teacherDb.collection("permanent_attendance_states").doc("pa_1").set({ studentId: "san_001", status: "HADIR" }));
  await assertSucceeds(guardianDb.collection("permanent_attendance_states").doc("pa_1").get());
  await assertFails(guardianDb.collection("permanent_attendance_states").doc("pa_1").set({ studentId: "san_001", status: "IZIN" }));
});

test("Student attendance notifications (pesantren_data/al_mustaqim/attendance_notifications) enforce RBAC", async () => {
  await seedRoles();

  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  const ownNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("attendance_notifications")
    .doc("attnotif_san_001_subuh");

  const otherNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("attendance_notifications")
    .doc("attnotif_san_999_subuh");

  await assertSucceeds(ownNotifRef(officerDb).set({
    id: "attnotif_san_001_subuh",
    studentId: "san_001",
    nis: "2026001",
    studentName: "Muhammad Farhan",
    sessionName: "Shalat Subuh",
    status: "Alfa",
    timestamp: "04:45 WIB",
    recordedBy: "Ust. Pengurus",
    isRead: false,
  }));

  await assertSucceeds(otherNotifRef(teacherDb).set({
    id: "attnotif_san_999_subuh",
    studentId: "san_999",
    nis: "2026999",
    studentName: "Santri Lain",
    sessionName: "Shalat Subuh",
    status: "Hadir",
    timestamp: "04:46 WIB",
    recordedBy: "Ust. Guru",
    isRead: false,
  }));

  // Admin & Staff bisa membaca; Bendahara ditolak menulis notifikasi presensi
  await assertSucceeds(ownNotifRef(adminDb).get());
  await assertFails(ownNotifRef(treasurerDb).set({ id: "x", studentId: "san_001", status: "Hadir" }));

  // Wali Santri hanya boleh membaca notifikasi anaknya (san_001), dilarang membaca anak lain (san_999)
  await assertSucceeds(ownNotifRef(guardianDb).get());
  await assertFails(otherNotifRef(guardianDb).get());

  // Wali Santri boleh menandai isRead pada anaknya, tetapi dilarang mengubah status atau membuat notifikasi
  await assertSucceeds(ownNotifRef(guardianDb).update({ isRead: true }));
  await assertFails(ownNotifRef(guardianDb).update({ status: "Hadir" }));
  await assertFails(ownNotifRef(guardianDb).set({ id: "attnotif_fake", studentId: "san_001", status: "Hadir" }));
});

test("Centralized discipline records (pesantren_data/al_mustaqim/discipline_records) enforce RBAC", async () => {
  await seedRoles();

  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  const ownRecordRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("discipline_records")
    .doc("san_001_29_nov_2026_shalat_subuh");

  const otherRecordRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("discipline_records")
    .doc("san_999_29_nov_2026_shalat_subuh");

  await assertSucceeds(officerDb.collection("pesantren_data").doc("al_mustaqim").collection("discipline_records").doc("san_001_29_nov_2026_shalat_subuh").set({
    id: "san_001_29_nov_2026_shalat_subuh",
    studentId: "san_001",
    studentName: "Muhammad Farhan",
    activityName: "Jamaah Salat Subuh",
    activityCategory: "Ibadah / Jamaah",
    incidentTime: "29 Nov 2026 • 04:45 WIB",
    location: "Masjid Pondok Al-Mustaqim",
    chronologyNote: "Tercatat Alpa pada kegiatan Shalat Subuh",
    recordedBy: "Pengurus Santri",
    sanctionDescription: "Membaca & menyetorkan Surat Al-Mulk di serambi masjid",
    sanctionStatus: "PENDING",
    points: 15,
  }));

  await assertSucceeds(otherRecordRef(teacherDb).set({
    id: "san_999_29_nov_2026_shalat_subuh",
    studentId: "san_999",
    studentName: "Santri Lain",
    activityName: "Madin Sorogan",
    activityCategory: "Madrasah Diniyah",
    sanctionStatus: "COMPLETED",
    verifiedBy: "Ust. Guru",
  }));

  // Admin & Staff bisa membaca & memperbarui status pembinaan; Bendahara ditolak menulis
  await assertSucceeds(ownRecordRef(adminDb).get());
  await assertSucceeds(ownRecordRef(adminDb).update({ sanctionStatus: "COMPLETED", verifiedBy: "Usth. Nova" }));
  await assertFails(ownRecordRef(treasurerDb).set({ id: "x", studentId: "san_001", sanctionStatus: "PENDING" }));

  // Wali Santri hanya boleh membaca catatan anaknya (san_001), dilarang membaca santri lain atau menulis
  await assertSucceeds(ownRecordRef(guardianDb).get());
  await assertFails(otherRecordRef(guardianDb).get());
  await assertFails(ownRecordRef(guardianDb).update({ sanctionStatus: "COMPLETED" }));
});

test("Shared Dapur Santri collection (pesantren_data/al_mustaqim/dapur_santri) enforces RBAC", async () => {
  await seedRoles();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc("dapur_01").set({
      name: "Koordinator Dapur",
      role: "DAPUR",
      roleTitle: "Petugas Dapur",
      isActive: true,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const dapurDb = testEnv.authenticatedContext("dapur_01").firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  const sharedPlanRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("dapur_santri")
    .doc("active_plan");

  await assertSucceeds(treasurerDb.collection("pesantren_data").doc("al_mustaqim").collection("dapur_santri").doc("active_plan").set({
    id: "active_plan",
    totalRealisasiAktual: 1850000,
    category: "Logistik Dapur",
  }));
  await assertSucceeds(adminDb.collection("pesantren_data").doc("al_mustaqim").collection("dapur_santri").doc("active_plan").get());
  await assertSucceeds(officerDb.collection("pesantren_data").doc("al_mustaqim").collection("dapur_santri").doc("active_plan").get());
  await assertSucceeds(dapurDb.collection("pesantren_data").doc("al_mustaqim").collection("dapur_santri").doc("active_plan").update({
    totalRealisasiAktual: 1920000,
  }));

  await assertFails(sharedPlanRef(teacherDb).get());
  await assertFails(sharedPlanRef(guardianDb).get());
  await assertFails(sharedPlanRef(guardianDb).set({ totalRealisasiAktual: 1 }));
});

test("Pocket money notifications, weekly spending policies, and shared WA templates enforce RBAC", async () => {
  await seedRoles();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  const ownNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("pocket_money_notifications")
    .doc("pmnotif_san_001_senin");

  const otherNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("pocket_money_notifications")
    .doc("pmnotif_san_999_senin");

  await assertSucceeds(treasurerDb.collection("pesantren_data").doc("al_mustaqim").collection("pocket_money_notifications").doc("pmnotif_san_001_senin").set({
    id: "pmnotif_san_001_senin",
    studentId: "san_001",
    studentName: "Muhammad Farhan",
    type: "WEEKLY_DISBURSEMENT",
    weeklyLimit: 35000,
    dailyLimit: 15000,
    isRead: false,
  }));
  await assertSucceeds(otherNotifRef(officerDb).set({
    id: "pmnotif_san_999_senin",
    studentId: "san_999",
    studentName: "Santri Lain",
    type: "DAILY_LIMIT_UPDATED",
    weeklyLimit: 25000,
    dailyLimit: 10000,
    isRead: false,
  }));

  // Guardian can read & mark isRead only on own student's pocket money notifications
  await assertSucceeds(ownNotifRef(guardianDb).get());
  await assertFails(otherNotifRef(guardianDb).get());
  await assertSucceeds(ownNotifRef(guardianDb).update({ isRead: true }));
  await assertFails(ownNotifRef(guardianDb).update({ weeklyLimit: 999999 }));
  await assertFails(ownNotifRef(guardianDb).set({ id: "fake", studentId: "san_001" }));

  // Pocket money policies under pesantren_data/al_mustaqim/pocket_money_policies
  const policyRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("pocket_money_policies")
    .doc("global_config");
  await assertSucceeds(treasurerDb.collection("pesantren_data").doc("al_mustaqim").collection("pocket_money_policies").doc("global_config").set({
    weeklySpendingLimit: 35000,
    normalDailyLimit: 15000,
  }));
  await assertSucceeds(policyRef(guardianDb).get());
  await assertFails(policyRef(guardianDb).set({ weeklySpendingLimit: 500000 }));

  // Shared WA message templates mirror
  const tplRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("wa_message_templates")
    .doc("global_config");
  await assertSucceeds(tplRef(adminDb).set({ updatedAt: 1731580000000 }));
  await assertSucceeds(tplRef(treasurerDb).get());
  await assertFails(tplRef(guardianDb).get());
  await assertFails(tplRef(treasurerDb).set({ updatedAt: 1 }));
});

test("Discipline takziran notifications (pesantren_data/al_mustaqim/discipline_notifications) enforce RBAC and isRead updates", async () => {
  await seedRoles();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();

  const ownNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("discipline_notifications")
    .doc("discnotif_recap_san_001_1731580000");

  const otherNotifRef = (db) => db
    .collection("pesantren_data")
    .doc("al_mustaqim")
    .collection("discipline_notifications")
    .doc("discnotif_recap_san_999_1731580000");

  // Teacher / Pengurus / Admin can create and delete discipline notifications
  await assertSucceeds(officerDb.collection("pesantren_data").doc("al_mustaqim").collection("discipline_notifications").doc("discnotif_recap_san_001_1731580000").set({
    id: "discnotif_recap_san_001_1731580000",
    studentId: "san_001",
    studentName: "Muhammad Farhan",
    eventType: "TAKZIRAN_RECAP",
    activitySummary: "Jamaah Subuh (2x), Madin (1x)",
    activeViolationCount: 3,
    isRead: false,
  }));
  await assertSucceeds(teacherDb.collection("pesantren_data").doc("al_mustaqim").collection("discipline_notifications").doc("discnotif_recap_san_999_1731580000").set({
    id: "discnotif_recap_san_999_1731580000",
    studentId: "san_999",
    studentName: "Santri Lain",
    eventType: "SANCTION_COMPLETED",
    activitySummary: "Semua tanggungan selesai",
    activeViolationCount: 0,
    isRead: false,
  }));
  await assertSucceeds(ownNotifRef(adminDb).get());

  // Treasurer (non-teacher staff) can read & mark isRead, but cannot create/delete or mutate other fields
  await assertSucceeds(ownNotifRef(treasurerDb).get());
  await assertSucceeds(ownNotifRef(treasurerDb).update({ isRead: true }));
  await assertFails(ownNotifRef(treasurerDb).update({ activeViolationCount: 0 }));
  await assertFails(ownNotifRef(treasurerDb).set({ id: "fake", studentId: "san_001" }));
  await assertFails(ownNotifRef(treasurerDb).delete());

  // Guardian can read & mark ONLY isRead on linked student (san_001), denied for other students or other fields
  await assertSucceeds(ownNotifRef(guardianDb).get());
  await assertFails(otherNotifRef(guardianDb).get());
  await assertSucceeds(ownNotifRef(guardianDb).update({ isRead: true }));
  await assertFails(otherNotifRef(guardianDb).update({ isRead: true }));
  await assertFails(ownNotifRef(guardianDb).update({ activitySummary: "Dimanipulasi" }));
  await assertFails(ownNotifRef(guardianDb).update({ activeViolationCount: 0 }));
  await assertFails(ownNotifRef(guardianDb).set({ id: "fake", studentId: "san_001" }));
  await assertFails(ownNotifRef(guardianDb).delete());
});

test("Security hardening: missing profile fails closed, leave spoofing blocked, pocket money limits scoped, and tbl_ppdb enforced", async () => {
  await seedRoles();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("pesantren_data")
      .doc("al_mustaqim")
      .collection("student_pocket_money_limits")
      .doc("san_002")
      .set({ dailyLimit: 15000, weeklyLimit: 75000 });
    await db.collection("tbl_ppdb").doc("ppdb_001").set({
      id: "ppdb_001",
      fullName: "Calon Santri",
      status: "MENUNGGU_VERIFIKASI",
    });
  });

  const orphanDb = testEnv.authenticatedContext("no_profile_uid").firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Akun tanpa dokumen profil wajib gagal tertutup (isUserActive() == false)
  await assertFails(orphanDb.collection("students").doc("san_001").get());
  await assertFails(orphanDb.collection("leave_requests").doc("lev_orphan").set({
    studentId: "san_001",
    status: "PENDING",
  }));

  // Wali tidak boleh mengajukan izin untuk santri lain atau langsung berstatus APPROVED
  await assertFails(guardianDb.collection("leave_requests").doc("lev_other_child").set({
    studentId: "san_002",
    status: "PENDING",
  }));
  await assertFails(guardianDb.collection("leave_requests").doc("lev_self_approved").set({
    studentId: "san_001",
    status: "APPROVED",
  }));

  // Batas uang saku san_002 tidak boleh dibaca wali dari san_001
  await assertFails(
    guardianDb
      .collection("pesantren_data")
      .doc("al_mustaqim")
      .collection("student_pocket_money_limits")
      .doc("san_002")
      .get()
  );
  await assertSucceeds(
    officerDb
      .collection("pesantren_data")
      .doc("al_mustaqim")
      .collection("student_pocket_money_limits")
      .doc("san_002")
      .get()
  );

  // tbl_ppdb: pengguna terautentikasi hanya boleh create berstatus MENUNGGU_VERIFIKASI; baca/update/hapus hanya Admin/Staff
  await assertSucceeds(guardianDb.collection("tbl_ppdb").doc("ppdb_new").set({
    fullName: "Pendaftar Baru",
    status: "MENUNGGU_VERIFIKASI",
  }));
  await assertFails(guardianDb.collection("tbl_ppdb").doc("ppdb_cheat").set({
    fullName: "Pendaftar Curang",
    status: "LULUS_SELEKSI",
  }));
  await assertFails(guardianDb.collection("tbl_ppdb").doc("ppdb_001").get());
  await assertFails(guardianDb.collection("tbl_ppdb").doc("ppdb_001").update({ status: "LULUS_SELEKSI" }));
  await assertSucceeds(adminDb.collection("tbl_ppdb").doc("ppdb_001").get());
  await assertSucceeds(adminDb.collection("tbl_ppdb").doc("ppdb_001").update({ status: "TERVERIFIKASI" }));
});

test("Default catch-all deny blocks unknown collections", async () => {
  await seedRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertFails(adminDb.collection("unknown_secret_collection").doc("doc1").set({ a: 1 }));
  await assertFails(adminDb.collection("unknown_secret_collection").doc("doc1").get());
});
