const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const EMP_UID = "emp_002";
const OUTSIDER_UID = "outsider_999";
const TEAM_ID = "team_alpha_01";
const INVITE_CODE = "SG842K";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

async function seedTeamWithAdminAndEmployee() {
  const ts = pastTime(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teams").doc(TEAM_ID).set({
      name: "Tim Alfa",
      inviteCode: INVITE_CODE,
      adminUid: ADMIN_UID,
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("teamInvites").doc(INVITE_CODE).set({
      inviteCode: INVITE_CODE,
      teamId: TEAM_ID,
      teamName: "Tim Alfa",
      adminUid: ADMIN_UID,
      createdAt: ts,
    });
  });
}

test("Unauthenticated users cannot access any collection", async () => {
  await seedTeamWithAdminAndEmployee();
  const unauth = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("teamInvites").doc(INVITE_CODE).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).collection("telemetry").get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).collection("alerts").get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).collection("messages").get());
});

test("User profile PII isolation and strict schema enforcement", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const ts = pastTime(5000);

  // Valid owner create
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      displayName: "Komandan Budi",
      email: "budi@example.com",
      activeTeamId: "",
      workspaceMode: "COMMAND",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost field / @DocumentId id leakage
  await assertFails(
    empDb.collection("users").doc(EMP_UID).set({
      id: EMP_UID,
      uid: EMP_UID,
      displayName: "Andi",
      email: "andi@example.com",
      activeTeamId: "",
      workspaceMode: "FIELD",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    empDb.collection("users").doc(EMP_UID).set({
      uid: EMP_UID,
      displayName: "Andi",
      email: "andi@example.com",
      activeTeamId: "",
      workspaceMode: "FIELD",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );

  // Reject cross-user PII read & list
  await assertFails(empDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(empDb.collection("users").get());

  // Valid partial update of allowed keys
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      activeTeamId: TEAM_ID,
      updatedAt: pastTime(1000),
    })
  );

  // Reject immutable email mutation
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      email: "spoof@example.com",
      updatedAt: pastTime(1000),
    })
  );
});

test("Team creation, invite lookup (no list), and member join", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastTime(5000);

  // Admin creates team
  await assertSucceeds(
    adminDb.collection("teams").doc(TEAM_ID).set({
      name: "Tim Alfa",
      inviteCode: INVITE_CODE,
      adminUid: ADMIN_UID,
      memberUids: [ADMIN_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates invite doc
  await assertSucceeds(
    adminDb.collection("teamInvites").doc(INVITE_CODE).set({
      inviteCode: INVITE_CODE,
      teamId: TEAM_ID,
      teamName: "Tim Alfa",
      adminUid: ADMIN_UID,
      createdAt: ts,
    })
  );

  // Employee can get exact invite code, cannot list all invites
  await assertSucceeds(empDb.collection("teamInvites").doc(INVITE_CODE).get());
  await assertFails(empDb.collection("teamInvites").get());

  // Employee joins team by appending own UID
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).update({
      memberUids: [ADMIN_UID, EMP_UID],
      updatedAt: pastTime(1000),
    })
  );

  // Member can query own teams with array-contains; unfiltered fails
  await assertSucceeds(
    empDb.collection("teams").where("memberUids", "array-contains", EMP_UID).get()
  );
  await assertFails(empDb.collection("teams").get());

  // Outsider cannot read team
  await assertFails(outsiderDb.collection("teams").doc(TEAM_ID).get());

  // Non-admin cannot rename team
  await assertFails(
    empDb.collection("teams").doc(TEAM_ID).update({
      name: "Hijacked Team",
      updatedAt: pastTime(500),
    })
  );
});

test("Team members & Device telemetry: scoped queries, role anti-escalation, and owner writes", async () => {
  await seedTeamWithAdminAndEmployee();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastTime(5000);

  // Employee cannot self-assign ADMIN roleLabel
  await assertFails(
    empDb.collection("teams").doc(TEAM_ID).collection("members").doc(EMP_UID).set({
      uid: EMP_UID,
      teamId: TEAM_ID,
      displayName: "Andi Lapangan",
      roleLabel: "ADMIN",
      callsign: "UNIT-02",
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid employee member doc
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).collection("members").doc(EMP_UID).set({
      uid: EMP_UID,
      teamId: TEAM_ID,
      displayName: "Andi Lapangan",
      roleLabel: "EMPLOYEE",
      callsign: "UNIT-02",
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid telemetry create & update
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).collection("telemetry").doc(EMP_UID).set({
      uid: EMP_UID,
      teamId: TEAM_ID,
      displayName: "Andi Lapangan",
      latitude: -6.2088,
      longitude: 106.8456,
      accuracyMeters: 12.5,
      speedKmh: 18.2,
      motionState: "WALKING",
      accelMagnitude: 2.4,
      batteryPercent: 84,
      charging: false,
      networkType: "CELLULAR",
      onDuty: true,
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can query team telemetry with array-contains
  await assertSucceeds(
    adminDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("telemetry")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );

  // Unfiltered telemetry query fails; outsider cannot read emp doc or query admin's scope
  await assertFails(
    adminDb.collection("teams").doc(TEAM_ID).collection("telemetry").get()
  );
  await assertFails(
    outsiderDb.collection("teams").doc(TEAM_ID).collection("telemetry").doc(EMP_UID).get()
  );
  await assertFails(
    outsiderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("telemetry")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
  const outsiderSnap = await assertSucceeds(
    outsiderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("telemetry")
      .where("memberUids", "array-contains", OUTSIDER_UID)
      .get()
  );
  if (outsiderSnap.size !== 0) {
    throw new Error(`Expected 0 docs for outsider, got ${outsiderSnap.size}`);
  }

  // Admin cannot forge employee telemetry coordinates
  await assertFails(
    adminDb.collection("teams").doc(TEAM_ID).collection("telemetry").doc(EMP_UID).update({
      latitude: 0.0,
      updatedAt: pastTime(500),
    })
  );
});

test("Calling card alerts: creation, recipient acknowledgment, and terminal state lock", async () => {
  await seedTeamWithAdminAndEmployee();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const ts = pastTime(5000);

  const alertRef = adminDb.collection("teams").doc(TEAM_ID).collection("alerts").doc("alert_01");
  await assertSucceeds(
    alertRef.set({
      teamId: TEAM_ID,
      title: "Segera Merapat ke Pos 2",
      body: "Perlu pengecekan jalur logistik segera.",
      priority: "URGENT",
      senderUid: ADMIN_UID,
      senderName: "Komandan Budi",
      targetUid: EMP_UID,
      targetName: "Andi Lapangan",
      acknowledgedBy: [],
      status: "ACTIVE",
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Employee queries alerts with array-contains
  await assertSucceeds(
    empDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("alerts")
      .where("memberUids", "array-contains", EMP_UID)
      .get()
  );

  // Employee acknowledges alert
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).collection("alerts").doc("alert_01").update({
      acknowledgedBy: [EMP_UID],
      status: "RESOLVED",
      updatedAt: pastTime(1000),
    })
  );

  // Terminal state lock: cannot update RESOLVED alert
  await assertFails(
    empDb.collection("teams").doc(TEAM_ID).collection("alerts").doc("alert_01").update({
      status: "ACTIVE",
      updatedAt: pastTime(500),
    })
  );
});

test("2-way auto-answer intercom sessions, audio frames, and terminal lock", async () => {
  await seedTeamWithAdminAndEmployee();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastTime(5000);

  const sessionRef = adminDb
    .collection("teams")
    .doc(TEAM_ID)
    .collection("intercom")
    .doc("call_01");

  await assertSucceeds(
    sessionRef.set({
      teamId: TEAM_ID,
      callerUid: ADMIN_UID,
      callerName: "Komandan Budi",
      calleeUid: EMP_UID,
      calleeName: "Andi Lapangan",
      status: "ACTIVE",
      autoAnswer: true,
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Both caller and callee can write audio frames while ACTIVE
  await assertSucceeds(
    empDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("intercom")
      .doc("call_01")
      .collection("frames")
      .doc("f_001")
      .set({
        sessionId: "call_01",
        senderUid: EMP_UID,
        seq: 1,
        adpcmBase64: "AAAA////BBBB",
        rmsLevel: 0.42,
        memberUids: [ADMIN_UID, EMP_UID],
        createdAt: pastTime(1000),
      })
  );

  // Outsider cannot write audio frame
  await assertFails(
    outsiderDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("intercom")
      .doc("call_01")
      .collection("frames")
      .doc("f_bad")
      .set({
        sessionId: "call_01",
        senderUid: OUTSIDER_UID,
        seq: 2,
        adpcmBase64: "AAAA",
        rmsLevel: 0.1,
        memberUids: [ADMIN_UID, EMP_UID, OUTSIDER_UID],
        createdAt: pastTime(1000),
      })
  );

  // Callee ends session
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).collection("intercom").doc("call_01").update({
      status: "ENDED",
      updatedAt: pastTime(500),
    })
  );

  // Cannot write audio frames after session ENDED
  await assertFails(
    adminDb
      .collection("teams")
      .doc(TEAM_ID)
      .collection("intercom")
      .doc("call_01")
      .collection("frames")
      .doc("f_after")
      .set({
        sessionId: "call_01",
        senderUid: ADMIN_UID,
        seq: 3,
        adpcmBase64: "AAAA",
        rmsLevel: 0.2,
        memberUids: [ADMIN_UID, EMP_UID],
        createdAt: pastTime(200),
      })
  );
});

test("2-way messaging: create, read receipt, and immutability of message body", async () => {
  await seedTeamWithAdminAndEmployee();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const ts = pastTime(5000);

  await assertSucceeds(
    adminDb.collection("teams").doc(TEAM_ID).collection("messages").doc("msg_01").set({
      teamId: TEAM_ID,
      channelId: "BROADCAST",
      senderUid: ADMIN_UID,
      senderName: "Komandan Budi",
      senderRole: "ADMIN",
      body: "Laporan posisi sektor utara?",
      urgent: true,
      readBy: [ADMIN_UID],
      memberUids: [ADMIN_UID, EMP_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Employee marks message read
  await assertSucceeds(
    empDb.collection("teams").doc(TEAM_ID).collection("messages").doc("msg_01").update({
      readBy: [ADMIN_UID, EMP_UID],
      updatedAt: pastTime(1000),
    })
  );

  // Employee cannot tamper with message body
  await assertFails(
    empDb.collection("teams").doc(TEAM_ID).collection("messages").doc("msg_01").update({
      body: "Tampered body",
      updatedAt: pastTime(500),
    })
  );
});
