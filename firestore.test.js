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
const SECOND_ADMIN_UID = "admin_uid_002";
const SECOND_ADMIN_EMAIL = "vshobha784@gmail.com";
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

test("Second admin email vshobha784@gmail.com works only when email_verified is true", async () => {
  const unverifiedSecondDb = getDb(
    testEnv.authenticatedContext("spoof_second_uid", {
      email: SECOND_ADMIN_EMAIL,
      email_verified: false,
    })
  );
  await assertFails(
    unverifiedSecondDb.collection("vehicles").doc("p1_unverified_second").set(validVehiclePayload("spoof_second_uid"))
  );

  const verifiedSecondDb = getDb(
    testEnv.authenticatedContext(SECOND_ADMIN_UID, {
      email: SECOND_ADMIN_EMAIL,
      email_verified: true,
    })
  );
  await assertSucceeds(
    verifiedSecondDb.collection("vehicles").doc("p1_verified_second").set(validVehiclePayload(SECOND_ADMIN_UID))
  );
  await assertSucceeds(
    verifiedSecondDb.collection("access_profiles").doc("Denso").set(validAccessProfilePayload(SECOND_ADMIN_UID))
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

// -----------------------------------------------------------------------------
// 5. Per-UID /userPermissions/{uid} Zero-Trust Default-Deny Tests
// -----------------------------------------------------------------------------
function validUserPermissionPayload(uid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    uid,
    displayName: "Vikas Kumar",
    email: "user@example.com",
    role: "USER",
    accountStatus: "ACTIVE",
    modules: {
      vehicleSearch: { view: true, search: true },
      busRoutes: { view: false, search: false },
      helpDesk: { view: false },
      aiAssistant: { view: false },
      teamMembers: { view: false, search: false },
    },
    showName: false,
    showMemberNo: false,
    showMobile: false,
    showDepartment: false,
    showHelpMenu: true,
    updatedBy: uid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

test("Unauthenticated client is denied all /userPermissions access", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  await assertFails(unauthDb.collection("userPermissions").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("userPermissions").get());
  await assertFails(
    unauthDb.collection("userPermissions").doc(ALICE_UID).set(validUserPermissionPayload(ALICE_UID))
  );
});

test("Normal user can ONLY create strictly default-denied /userPermissions/{uid} doc and cannot self-escalate", async () => {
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

  // Alice CANNOT create doc with restricted module enabled
  await assertFails(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(
      validUserPermissionPayload(ALICE_UID, {
        modules: {
          vehicleSearch: { view: true, search: true },
          busRoutes: { view: true, search: true },
          helpDesk: { view: false },
          aiAssistant: { view: false },
          teamMembers: { view: false, search: false },
        },
      })
    )
  );

  // Alice CANNOT create doc with ADMIN role
  await assertFails(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(
      validUserPermissionPayload(ALICE_UID, { role: "ADMIN" })
    )
  );

  // Alice CANNOT create doc with PII columns enabled
  await assertFails(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(
      validUserPermissionPayload(ALICE_UID, { showMobile: true })
    )
  );

  // Alice CAN create strictly default-denied USER doc
  await assertSucceeds(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(validUserPermissionPayload(ALICE_UID))
  );

  // Alice CAN read her own permission doc
  await assertSucceeds(aliceDb.collection("userPermissions").doc(ALICE_UID).get());

  // Alice CANNOT list all userPermissions or read Bob's doc
  await assertFails(aliceDb.collection("userPermissions").get());
  await assertFails(bobDb.collection("userPermissions").doc(ALICE_UID).get());

  // Alice CANNOT update her own role, status, or module permissions
  await assertFails(
    aliceDb.collection("userPermissions").doc(ALICE_UID).update({
      modules: {
        vehicleSearch: { view: true, search: true },
        busRoutes: { view: true, search: true },
        helpDesk: { view: false },
        aiAssistant: { view: false },
        teamMembers: { view: false, search: false },
      },
      updatedBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("userPermissions").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Verified Admin can list and grant/revoke permissions for User A without affecting User B", async () => {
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
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );
  const secondAdminDb = getDb(
    testEnv.authenticatedContext(SECOND_ADMIN_UID, {
      email: SECOND_ADMIN_EMAIL,
      email_verified: true,
    })
  );
  const spoofedAdminDb = getDb(
    testEnv.authenticatedContext("spoof_perm_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
  );

  // Alice and Bob initialize default-denied permission docs
  await assertSucceeds(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(
      validUserPermissionPayload(ALICE_UID, { displayName: "Alice Sharma" })
    )
  );
  await assertSucceeds(
    bobDb.collection("userPermissions").doc(BOB_UID).set(
      validUserPermissionPayload(BOB_UID, { displayName: "Bob Verma" })
    )
  );

  // Unverified spoofed admin cannot list or update
  await assertFails(spoofedAdminDb.collection("userPermissions").get());
  await assertFails(
    spoofedAdminDb.collection("userPermissions").doc(ALICE_UID).update({
      showName: true,
      updatedBy: "spoof_perm_uid",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified Admin can list all permission docs
  await assertSucceeds(adminDb.collection("userPermissions").get());

  // Admin grants busRoutes ONLY to Alice
  await assertSucceeds(
    adminDb.collection("userPermissions").doc(ALICE_UID).update({
      modules: {
        vehicleSearch: { view: true, search: true },
        busRoutes: { view: true, search: true },
        helpDesk: { view: false },
        aiAssistant: { view: false },
        teamMembers: { view: false, search: false },
      },
      updatedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verify Bob remains default-denied while Alice has busRoutes enabled
  const bobSnap = await assertSucceeds(bobDb.collection("userPermissions").doc(BOB_UID).get());
  if (bobSnap.data().modules.busRoutes.view !== false) {
    throw new Error("Bob must remain default-denied when Alice is granted Bus Routes");
  }

  // Second verified admin revokes Alice's busRoutes access
  await assertSucceeds(
    secondAdminDb.collection("userPermissions").doc(ALICE_UID).update({
      modules: {
        vehicleSearch: { view: true, search: true },
        busRoutes: { view: false, search: false },
        helpDesk: { view: false },
        aiAssistant: { view: false },
        teamMembers: { view: false, search: false },
      },
      updatedBy: SECOND_ADMIN_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  const aliceSnap = await assertSucceeds(aliceDb.collection("userPermissions").doc(ALICE_UID).get());
  if (aliceSnap.data().modules.busRoutes.view !== false) {
    throw new Error("Alice busRoutes access must be revoked cleanly");
  }
});

test("Backend /admins limit(1) role check passes only for authorized Admins", async () => {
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
  const spoofDb = getDb(
    testEnv.authenticatedContext("spoof_role_check", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
  );

  await assertSucceeds(adminDb.collection("admins").limit(1).get());
  await assertFails(aliceDb.collection("admins").limit(1).get());
  await assertFails(spoofDb.collection("admins").limit(1).get());
});

// -----------------------------------------------------------------------------
// 6. Mandatory Email Verification Enforcement Across ALL Collections
// -----------------------------------------------------------------------------
test("Unverified authenticated email account is blocked from ALL protected collections", async () => {
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );

  // Seed existing records as verified admin
  await assertSucceeds(
    adminDb.collection("access_profiles").doc("Denso").set(validAccessProfilePayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("vehicles").doc("p1_VEH_1_5866_345").set(validVehiclePayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("vehicle_directory").doc("p1_VEH_1_5866_345").set(validDirectoryPayload(ADMIN_UID))
  );
  const ts = new Date(Date.now() - 2000);
  await assertSucceeds(
    adminDb.collection("admins").doc("unverified_uid_999").set({
      role: "ADMIN",
      email: "fake@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Authenticated user whose email is NOT verified (email_verified: false)
  const unverifiedUid = "unverified_uid_999";
  const unverifiedDb = getDb(
    testEnv.authenticatedContext(unverifiedUid, {
      email: "fake@example.com",
      email_verified: false,
    })
  );

  // /users
  await assertFails(unverifiedDb.collection("users").doc(unverifiedUid).get());
  await assertFails(unverifiedDb.collection("users").doc(unverifiedUid).set(validUserPayload(unverifiedUid, "USER")));
  await assertFails(unverifiedDb.collection("users").get());

  // /userPermissions
  await assertFails(unverifiedDb.collection("userPermissions").doc(unverifiedUid).get());
  await assertFails(
    unverifiedDb.collection("userPermissions").doc(unverifiedUid).set(validUserPermissionPayload(unverifiedUid))
  );
  await assertFails(unverifiedDb.collection("userPermissions").get());

  // /admins (even if doc exists, email_verified: false blocks admin access & reads!)
  await assertFails(unverifiedDb.collection("admins").doc(unverifiedUid).get());
  await assertFails(unverifiedDb.collection("admins").limit(1).get());

  // /access_profiles
  await assertFails(unverifiedDb.collection("access_profiles").doc("Denso").get());
  await assertFails(unverifiedDb.collection("access_profiles").get());

  // /vehicles
  await assertFails(unverifiedDb.collection("vehicles").doc("p1_VEH_1_5866_345").get());
  await assertFails(unverifiedDb.collection("vehicles").get());
  await assertFails(
    unverifiedDb.collection("vehicles").doc("p9_unverified").set(validVehiclePayload(unverifiedUid))
  );

  // /vehicle_directory
  await assertFails(unverifiedDb.collection("vehicle_directory").doc("p1_VEH_1_5866_345").get());
  await assertFails(
    unverifiedDb.collection("vehicle_directory").where("tenantId", "==", "dnha_academy").get()
  );

  // /bus_routes, /help_desk, /team_members
  await assertFails(unverifiedDb.collection("bus_routes").where("tenantId", "==", "dnha_academy").get());
  await assertFails(unverifiedDb.collection("help_desk").where("tenantId", "==", "dnha_academy").get());
  await assertFails(unverifiedDb.collection("team_members").where("tenantId", "==", "dnha_academy").get());
});

// -----------------------------------------------------------------------------
// 7. Live Admin Broadcast & Permission-Gated Reads for Bus Routes, Help Desk,
//    Team Members, and Detail-Permitted Vehicles
// -----------------------------------------------------------------------------
function validBusRoutePayload(id, updatedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    id,
    shift: "G",
    routeNumber: "Route No - 1",
    routeName: "BASAI TO DNHA",
    stops: [
      {
        sequence: 1,
        stopName: "Basai Chowk",
        landmark: "Near Bus Stand",
        rawTime: "0700",
        normalizedTime: "07:00 AM",
        isDropOnly: false,
        isPickupOnly: false,
        stopRemark: "",
        specialNote: "",
      },
    ],
    vehicleCapacity: "40",
    vehicleNumber: "0311",
    transportName: "Sea Hawk",
    transportCategory: "Bus",
    driverSupervisorName: "Rajeev Kumar",
    driverSupervisorNumber: "+91 9899610285",
    driverName: "Ramesh",
    driverContact: "9811112222",
    supervisorName: "Sea Hawk",
    supervisorContact: "9899610285",
    coordinatorName: "Coordinator",
    coordinatorContact: "9999644915",
    destination: "DNHA",
    destinationTime: "08:10 AM",
    destinationRawTime: "0810",
    sourceDocument: "PDF Roster",
    sourcePage: 1,
    effectiveDate: "2026-01-01",
    notes: "",
    isAlternativeRoster: false,
    isAdminModified: true,
    tenantId: "dnha_academy",
    updatedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validHelpDeskPayload(updatedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    companyName: "Sea Hawk",
    supervisorName: "Rajeev Kumar",
    supervisorMobile: "+91 9899610285",
    officeMobile: "+91 9999644915",
    officeInchargeName: "Vikaram",
    officeInchargeMobile: "+91 8750696286",
    additionalContactType: "",
    additionalContactName: "",
    additionalContactMobile: "",
    notes: "",
    sortOrder: 1,
    tenantId: "dnha_academy",
    updatedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function validTeamMemberPayload(updatedByUid, extra = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    sNo: "1",
    teamMemberNumber: "3469",
    teamMemberName: "Rochak Acharya",
    contactNumber: "9799672431",
    gender: "Male",
    department: "HRD",
    tenantId: "dnha_academy",
    updatedByUid,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

test("Admin CRUD & live module-permission-gated reads for /bus_routes, /help_desk, /team_members, and /vehicles", async () => {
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
  const bobDb = getDb(
    testEnv.authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
  );

  // Admin writes records to all 4 collections
  await assertSucceeds(
    adminDb.collection("vehicles").doc("veh_0311").set(validVehiclePayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("bus_routes").doc("G_R1").set(validBusRoutePayload("G_R1", ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("help_desk").doc("hd_sea_hawk").set(validHelpDeskPayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("team_members").doc("tm_3469").set(validTeamMemberPayload(ADMIN_UID))
  );

  // Alice and Bob initialize default-denied permission docs
  await assertSucceeds(
    aliceDb.collection("userPermissions").doc(ALICE_UID).set(validUserPermissionPayload(ALICE_UID))
  );
  await assertSucceeds(
    bobDb.collection("userPermissions").doc(BOB_UID).set(validUserPermissionPayload(BOB_UID))
  );

  // With default-denied permissions, BOTH Alice and Bob are blocked from all 4 sensitive/module collections
  await assertFails(aliceDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("bus_routes").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("help_desk").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("team_members").where("tenantId", "==", "dnha_academy").get());

  // Non-admin cannot create/update/delete any module collection
  await assertFails(
    aliceDb.collection("bus_routes").doc("G_R99").set(validBusRoutePayload("G_R99", ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("help_desk").doc("hd_spoof").set(validHelpDeskPayload(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("team_members").doc("tm_spoof").set(validTeamMemberPayload(ALICE_UID))
  );

  // Admin grants Alice all 3 module permissions + showName detail permission
  await assertSucceeds(
    adminDb.collection("userPermissions").doc(ALICE_UID).update({
      modules: {
        vehicleSearch: { view: true, search: true },
        busRoutes: { view: true, search: true },
        helpDesk: { view: true },
        aiAssistant: { view: false },
        teamMembers: { view: true, search: true },
      },
      showName: true,
      updatedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Permitted Alice can read with tenantId filter, NOT unfiltered list
  await assertSucceeds(aliceDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get());
  await assertSucceeds(aliceDb.collection("bus_routes").where("tenantId", "==", "dnha_academy").get());
  await assertSucceeds(aliceDb.collection("help_desk").where("tenantId", "==", "dnha_academy").get());
  await assertSucceeds(aliceDb.collection("team_members").where("tenantId", "==", "dnha_academy").get());

  await assertFails(aliceDb.collection("bus_routes").get());
  await assertFails(aliceDb.collection("help_desk").get());
  await assertFails(aliceDb.collection("team_members").get());

  // Bob remains completely blocked
  await assertFails(bobDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get());
  await assertFails(bobDb.collection("bus_routes").where("tenantId", "==", "dnha_academy").get());
  await assertFails(bobDb.collection("help_desk").where("tenantId", "==", "dnha_academy").get());
  await assertFails(bobDb.collection("team_members").where("tenantId", "==", "dnha_academy").get());

  // Admin updates existing docs across all 3 new collections cleanly
  await assertSucceeds(
    adminDb.collection("bus_routes").doc("G_R1").update({
      vehicleNumber: "0508",
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    adminDb.collection("help_desk").doc("hd_sea_hawk").update({
      supervisorMobile: "+91 9811111111",
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    adminDb.collection("team_members").doc("tm_3469").update({
      department: "IT",
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Disabled user accountStatus is blocked even if module view flags are true
  await assertSucceeds(
    adminDb.collection("userPermissions").doc(ALICE_UID).update({
      accountStatus: "DISABLED",
      updatedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(aliceDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("bus_routes").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("help_desk").where("tenantId", "==", "dnha_academy").get());
  await assertFails(aliceDb.collection("team_members").where("tenantId", "==", "dnha_academy").get());

  // Admin deletes records cleanly
  await assertSucceeds(adminDb.collection("bus_routes").doc("G_R1").delete());
  await assertSucceeds(adminDb.collection("help_desk").doc("hd_sea_hawk").delete());
  await assertSucceeds(adminDb.collection("team_members").doc("tm_3469").delete());
});

test("Rejects invalid schema / future timestamp / ghost fields on /bus_routes, /help_desk, /team_members", async () => {
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );

  await assertFails(
    adminDb.collection("bus_routes").doc("G_bad").set(
      validBusRoutePayload("G_bad", ADMIN_UID, { shift: "Z" })
    )
  );
  await assertFails(
    adminDb.collection("help_desk").doc("hd_bad").set(
      validHelpDeskPayload(ADMIN_UID, { ghost: true })
    )
  );
  await assertFails(
    adminDb.collection("team_members").doc("tm_bad").set(
      validTeamMemberPayload(ADMIN_UID, { updatedAt: new Date(Date.now() + 60000) })
    )
  );
});

test("Cross-device vehicle edit: Admin update propagates to separate Phone B default and permitted users", async () => {
  const adminDb = getDb(
    testEnv.authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
  );
  const phoneBDefaultUserDb = getDb(
    testEnv.authenticatedContext(BOB_UID, {
      email: "phoneb.user@example.com",
      email_verified: true,
    })
  );
  const phoneBPermittedUserDb = getDb(
    testEnv.authenticatedContext(ALICE_UID, {
      email: "phoneb.permitted@example.com",
      email_verified: true,
    })
  );

  const docId = "p1_VEH_1_345";
  const batchCreate = adminDb.batch();
  batchCreate.set(adminDb.collection("vehicles").doc(docId), validVehiclePayload(ADMIN_UID));
  batchCreate.set(adminDb.collection("vehicle_directory").doc(docId), validDirectoryPayload(ADMIN_UID));
  await assertSucceeds(batchCreate.commit());

  await assertSucceeds(
    phoneBDefaultUserDb.collection("userPermissions").doc(BOB_UID).set(validUserPermissionPayload(BOB_UID))
  );
  await assertSucceeds(
    phoneBPermittedUserDb.collection("userPermissions").doc(ALICE_UID).set(validUserPermissionPayload(ALICE_UID))
  );
  await assertSucceeds(
    adminDb.collection("userPermissions").doc(ALICE_UID).update({
      showName: true,
      updatedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin on Phone A updates 5866 -> 5866-5867 atomically across /vehicles and /vehicle_directory
  const editTs = new Date(Date.now() - 100);
  const batchEdit = adminDb.batch();
  batchEdit.update(adminDb.collection("vehicles").doc(docId), {
    rawVehicleNumber: "5866-5867",
    normalizedVehicles: "5866,5867",
    updatedAt: editTs,
  });
  batchEdit.update(adminDb.collection("vehicle_directory").doc(docId), {
    rawVehicleNumber: "5866-5867",
    normalizedVehicles: "5866,5867",
    updatedAt: editTs,
  });
  await assertSucceeds(batchEdit.commit());

  // Phone B default user reads updated plate from /vehicle_directory (while /vehicles remains blocked)
  const bobDirSnap = await assertSucceeds(
    phoneBDefaultUserDb.collection("vehicle_directory").where("tenantId", "==", "dnha_academy").get()
  );
  if (bobDirSnap.docs[0].data().rawVehicleNumber !== "5866-5867") {
    throw new Error("Phone B default user did not receive updated vehicle number");
  }
  await assertFails(
    phoneBDefaultUserDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get()
  );

  // Phone B detail-permitted user reads updated record from /vehicles
  const aliceVehSnap = await assertSucceeds(
    phoneBPermittedUserDb.collection("vehicles").where("tenantId", "==", "dnha_academy").get()
  );
  if (aliceVehSnap.docs[0].data().rawVehicleNumber !== "5866-5867") {
    throw new Error("Phone B detail-permitted user did not receive updated vehicle number");
  }
});


