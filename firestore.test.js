const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-dnhaacad-2e06a7c2-39da-4c1d-a77e-9111184523ec";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "vksu1995@gmail.com";
const ALICE_UID = "user_alice_123";
const BOB_UID = "user_bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function getDb(context) {
  return context.firestore(DATABASE_ID);
}

function validUserPayload(uid, role = "USER", extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    uid,
    displayName: "Denso User",
    email: "user@example.com",
    role,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validAccessProfilePayload(updatedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    profileId: "Denso",
    role: "USER",
    showName: false,
    showMemberNo: false,
    showMobile: false,
    showDepartment: false,
    showBusRoute: false,
    showTransportHelpDesk: false,
    showAiAssistant: false,
    showHamburgerMenu: false,
    showAllTeamMembers: false,
    showHelpMenu: false,
    hasAllDetailsPermission: false,
    displayName: "Denso User",
    updatedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validVehiclePayload(uploadedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    pageNumber: 1,
    rawVehicleNumber: "5866",
    normalizedVehicles: "5866",
    teamMemberNumber: "345",
    teamMemberName: "Sunil Singh Panwar",
    mobileNumber: "9810446529",
    department: "BPD",
    vehicleLabel: "",
    vehicleCategory: "VEH 1",
    sourceBlock: 1,
    needsReview: false,
    reviewNotes: "",
    sourceFileName: "TMS VEH VIKAS 1.pdf",
    tenantId: "dnha_academy",
    uploadedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validDirectoryPayload(uploadedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    pageNumber: 1,
    rawVehicleNumber: "5866",
    normalizedVehicles: "5866",
    vehicleLabel: "",
    vehicleCategory: "VEH 1",
    sourceBlock: 1,
    sourceFileName: "TMS VEH VIKAS 1.pdf",
    tenantId: "dnha_academy",
    uploadedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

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

// -----------------------------------------------------------------------------
// 1. Unauthenticated Denials Across All Collections
// -----------------------------------------------------------------------------
test("Unauthenticated client: all reads and writes are denied", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("access_profiles").doc("Denso").get());
  await assertFails(unauthDb.collection("vehicles").get());
  await assertFails(unauthDb.collection("vehicle_directory").where("tenantId", "==", "dnha_academy").get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
});

// -----------------------------------------------------------------------------
// 2. Email Spoofing & Privilege Escalation Protection
// -----------------------------------------------------------------------------
test("Spoofed unverified admin email is rejected from admin operations", async () => {
  const spoofedAdminDb = getDb(
    testEnv.authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
  );

  await assertFails(
    spoofedAdminDb.collection("access_profiles").doc("Denso").set(validAccessProfilePayload("spoof_uid"))
  );
  await assertFails(
    spoofedAdminDb.collection("vehicles").doc("p1_veh_5866").set(validVehiclePayload("spoof_uid"))
  );
  await assertFails(
    spoofedAdminDb.collection("users").doc("spoof_uid").set(validUserPayload("spoof_uid", "ADMIN"))
  );
});

test("Standard user cannot self-escalate role to ADMIN or read other users PII", async () => {
  const aliceDb = getDb(
    testEnv.authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
  );
  const bobDb = getDb(
    testEnv.authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
  );

  // Alice cannot self-assign role = ADMIN
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "ADMIN"))
  );

  // Alice can create her own USER profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "USER"))
  );

  // Alice can perform partial update of displayName + updatedAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice cannot mutate her role on update or inject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or list Alice's PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

// -----------------------------------------------------------------------------
// 3. PII Isolation Between /vehicles and /vehicle_directory
// -----------------------------------------------------------------------------
test("Standard user is blocked from /vehicles PII, but can query /vehicle_directory with tenantId filter", async () => {
  const adminCtx = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
  const adminDb = getDb(adminCtx);

  await assertSucceeds(
    adminDb.collection("vehicles").doc("p1_VEH_1_5866_345").set(validVehiclePayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("vehicle_directory").doc("p1_VEH_1_5866_345").set(validDirectoryPayload(ADMIN_UID))
  );

  const aliceDb = getDb(
    testEnv.authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
  );

  // Full vehicle PII register strictly blocked for non-admin
  await assertFails(aliceDb.collection("vehicles").doc("p1_VEH_1_5866_345").get());
  await assertFails(aliceDb.collection("vehicles").get());
  await assertFails(
    aliceDb.collection("vehicles").doc("p99_test").set(validVehiclePayload(ALICE_UID))
  );

  // Filtered query matching Kotlin CloudSyncManager succeeds on sanitized directory
  await assertSucceeds(
    aliceDb.collection("vehicle_directory").where("tenantId", "==", "dnha_academy").get()
  );
  await assertSucceeds(
    aliceDb.collection("vehicle_directory").doc("p1_VEH_1_5866_345").get()
  );

  // Unfiltered query on /vehicle_directory fails for non-admin
  await assertFails(aliceDb.collection("vehicle_directory").get());

  // Non-admin cannot write to /vehicle_directory
  await assertFails(
    aliceDb.collection("vehicle_directory").doc("p2_test").set(validDirectoryPayload(ALICE_UID))
  );
});

// -----------------------------------------------------------------------------
// 4. Access Profiles & Schema / Timestamp Bounds Validation
// -----------------------------------------------------------------------------
test("Verified admin can manage /access_profiles/Denso; signed-in user can single-get but not write or list", async () => {
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );
  const aliceDb = getDb(
    testEnv.authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
  );

  // Admin creates Denso profile
  await assertSucceeds(
    adminDb.collection("access_profiles").doc("Denso").set(validAccessProfilePayload(ADMIN_UID))
  );

  // Alice can get Denso profile document, cannot list or write
  await assertSucceeds(aliceDb.collection("access_profiles").doc("Denso").get());
  await assertFails(aliceDb.collection("access_profiles").get());
  await assertFails(
    aliceDb.collection("access_profiles").doc("Denso").update({
      showMobile: true,
      updatedByUid: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin partial update succeeds while preserving createdAt
  await assertSucceeds(
    adminDb.collection("access_profiles").doc("Denso").update({
      showName: true,
      showDepartment: true,
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin cannot mutate immutable createdAt
  await assertFails(
    adminDb.collection("access_profiles").doc("Denso").update({
      createdAt: new Date(Date.now() - 100),
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Rejects future timestamps, ghost fields, invalid IDs, and oversized strings", async () => {
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("vehicles").doc("p1_future").set(
      validVehiclePayload(ADMIN_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Ghost field rejected (Shadow Update test)
  await assertFails(
    adminDb.collection("vehicles").doc("p1_ghost").set(
      validVehiclePayload(ADMIN_UID, {
        ghostField: "malicious",
      })
    )
  );

  // PII rejected in non-PII /vehicle_directory
  await assertFails(
    adminDb.collection("vehicle_directory").doc("p1_pii_leak").set(
      validDirectoryPayload(ADMIN_UID, {
        mobileNumber: "9810446529",
      })
    )
  );

  // Oversized string rejected
  await assertFails(
    adminDb.collection("vehicles").doc("p1_oversize").set(
      validVehiclePayload(ADMIN_UID, {
        rawVehicleNumber: "X".repeat(120),
      })
    )
  );

  // Invalid document ID characters rejected
  await assertFails(
    adminDb.collection("vehicles").doc("bad$id!").set(validVehiclePayload(ADMIN_UID))
  );
});
