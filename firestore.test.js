const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CAROL_UID = "carol_uid_003";
const GROUP_ID = "grp_santos_01";
const INVITE_CODE = "ELO492";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("familyGroups").get());
  await assertFails(unauth.collection("inviteCodes").doc(INVITE_CODE).get());
  await assertFails(
    unauth.collection("familyGroups").doc(GROUP_ID).set({
      name: "Hack",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profiles are strictly owner-only (PII isolation)", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Santos",
      email: "alice@example.com",
      trackingEnabled: true,
      offlineAlertsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update preserves immutable fields
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      activeGroupId: GROUP_ID,
      offlineAlertsEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field / @DocumentId id injection
  await assertFails(
    alice.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      displayName: "Bob",
      trackingEnabled: true,
      offlineAlertsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's profile or list /users
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").get());
});

test("Atomic FamilyGroup + InviteCode creation, join, and cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  const batch = alice.batch();
  batch.set(alice.collection("familyGroups").doc(GROUP_ID), {
    name: "Família Santos",
    inviteCode: INVITE_CODE,
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(alice.collection("inviteCodes").doc(INVITE_CODE), {
    groupId: GROUP_ID,
    groupName: "Família Santos",
    ownerId: ALICE_UID,
    createdAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Unfiltered list on familyGroups fails
  await assertFails(alice.collection("familyGroups").get());
  // Filtered query succeeds for member
  await assertSucceeds(
    alice.collection("familyGroups").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Invite code enumeration fails, exact lookup succeeds
  await assertFails(bob.collection("inviteCodes").get());
  await assertSucceeds(bob.collection("inviteCodes").doc(INVITE_CODE).get());

  // Carol cannot read group before joining
  await assertFails(carol.collection("familyGroups").doc(GROUP_ID).get());

  // Bob joins using valid invite code
  await assertSucceeds(
    bob.collection("familyGroups").doc(GROUP_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob can now read group and create his own member status
  await assertSucceeds(bob.collection("familyGroups").doc(GROUP_ID).get());
  await assertSucceeds(
    bob.collection("familyGroups").doc(GROUP_ID).collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob Santos",
      latitude: -23.5505,
      longitude: -46.6333,
      accuracyMeters: 12.5,
      batteryPercent: 84,
      charging: false,
      statusLabel: "ONLINE",
      note: "Cheguei em casa",
      sharingLocation: true,
      recordedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Alice can direct-get Bob's status; list on members is disabled
  await assertSucceeds(
    alice.collection("familyGroups").doc(GROUP_ID).collection("members").doc(BOB_UID).get()
  );
  await assertFails(
    alice.collection("familyGroups").doc(GROUP_ID).collection("members").get()
  );

  // Carol cannot read Bob's status
  await assertFails(
    carol.collection("familyGroups").doc(GROUP_ID).collection("members").doc(BOB_UID).get()
  );
});

test("SafeZones and Alerts validate schema, future timestamps, and query filters", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("familyGroups").doc(GROUP_ID).set({
      name: "Família Santos",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Create valid SafeZone
  await assertSucceeds(
    alice.collection("familyGroups").doc(GROUP_ID).collection("safeZones").doc("zone_home").set({
      groupId: GROUP_ID,
      name: "Casa",
      category: "HOME",
      latitude: -23.5505,
      longitude: -46.6333,
      radiusMeters: 250,
      notifyEnter: true,
      notifyExit: true,
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("familyGroups").doc(GROUP_ID).collection("safeZones").doc("zone_future").set({
      groupId: GROUP_ID,
      name: "Escola",
      category: "SCHOOL",
      latitude: -23.55,
      longitude: -46.63,
      radiusMeters: 200,
      notifyEnter: true,
      notifyExit: true,
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Filtered query succeeds for member; unfiltered fails; non-member direct get/unfiltered fails and filtered returns 0 docs
  await assertSucceeds(
    bob.collection("familyGroups").doc(GROUP_ID).collection("safeZones")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bob.collection("familyGroups").doc(GROUP_ID).collection("safeZones").get()
  );
  await assertFails(
    carol.collection("familyGroups").doc(GROUP_ID).collection("safeZones").doc("zone_home").get()
  );
  await assertFails(
    carol.collection("familyGroups").doc(GROUP_ID).collection("safeZones").get()
  );
  const carolSnap = await assertSucceeds(
    carol.collection("familyGroups").doc(GROUP_ID).collection("safeZones")
      .where("memberUids", "array-contains", CAROL_UID).get()
  );
  if (carolSnap.size !== 0) {
    throw new Error(`Expected 0 docs for Carol, got ${carolSnap.size}`);
  }

  // Alert creation (including offlineOrigin = true)
  await assertSucceeds(
    bob.collection("familyGroups").doc(GROUP_ID).collection("alerts").doc("alert_01").set({
      groupId: GROUP_ID,
      userId: BOB_UID,
      userName: "Bob Santos",
      type: "EXIT_ZONE",
      message: "Bob saiu de Casa (registrado offline)",
      zoneName: "Casa",
      latitude: -23.554,
      longitude: -46.639,
      offlineOrigin: true,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    alice.collection("familyGroups").doc(GROUP_ID).collection("alerts")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Reject spoofing another userId on alert
  await assertFails(
    bob.collection("familyGroups").doc(GROUP_ID).collection("alerts").doc("alert_spoof").set({
      groupId: GROUP_ID,
      userId: ALICE_UID,
      userName: "Alice",
      type: "SOS",
      message: "Spoofed SOS",
      latitude: -23.55,
      longitude: -46.63,
      offlineOrigin: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
    })
  );
});

test("DailyTasks validate schema, cross-member completion toggle, and isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("familyGroups").doc(GROUP_ID).set({
      name: "Família Santos",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceTasks = alice.collection("familyGroups").doc(GROUP_ID).collection("dailyTasks");
  const bobTasks = bob.collection("familyGroups").doc(GROUP_ID).collection("dailyTasks");
  const carolTasks = carol.collection("familyGroups").doc(GROUP_ID).collection("dailyTasks");

  // Create valid daily task
  await assertSucceeds(
    aliceTasks.doc("task_01").set({
      groupId: GROUP_ID,
      title: "Revisar gastos da semana",
      assignedToUid: BOB_UID,
      assignedToName: "Bob Santos",
      createdBy: ALICE_UID,
      dateKey: "2026-12-22",
      category: "FINANCE",
      completed: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Another group member can toggle completed
  await assertSucceeds(
    bobTasks.doc("task_01").update({
      completed: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject invalid dateKey
  await assertFails(
    aliceTasks.doc("task_bad_date").set({
      groupId: GROUP_ID,
      title: "Tarefa inválida",
      assignedToUid: ALICE_UID,
      assignedToName: "Alice",
      createdBy: ALICE_UID,
      dateKey: "22/12/2026",
      category: "HOME",
      completed: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceTasks.doc("task_future").set({
      groupId: GROUP_ID,
      title: "Tarefa futura",
      assignedToUid: ALICE_UID,
      assignedToName: "Alice",
      createdBy: ALICE_UID,
      dateKey: "2026-12-22",
      category: "STUDY",
      completed: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdBy change
  await assertFails(
    bobTasks.doc("task_01").update({
      createdBy: BOB_UID,
      updatedAt: pastDate(500),
    })
  );

  // Unfiltered list fails; filtered list succeeds for member and returns 0 for non-member
  await assertFails(bobTasks.get());
  await assertSucceeds(bobTasks.where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(carolTasks.doc("task_01").get());
  const carolSnap = await assertSucceeds(
    carolTasks.where("memberUids", "array-contains", CAROL_UID).get()
  );
  if (carolSnap.size !== 0) {
    throw new Error(`Expected 0 tasks for Carol, got ${carolSnap.size}`);
  }
});

test("MonthlyGoals enforce owner-only updates/deletes and positive cents amounts", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("familyGroups").doc(GROUP_ID).set({
      name: "Família Santos",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceGoals = alice.collection("familyGroups").doc(GROUP_ID).collection("monthlyGoals");
  const bobGoals = bob.collection("familyGroups").doc(GROUP_ID).collection("monthlyGoals");
  const carolGoals = carol.collection("familyGroups").doc(GROUP_ID).collection("monthlyGoals");

  await assertSucceeds(
    aliceGoals.doc("goal_01").set({
      groupId: GROUP_ID,
      ownerUid: ALICE_UID,
      ownerName: "Alice Santos",
      title: "Reserva de emergência",
      pillar: "SAVE",
      monthKey: "2026-12",
      targetAmountCents: 100000,
      savedAmountCents: 25000,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates saved progress
  await assertSucceeds(
    aliceGoals.doc("goal_01").update({
      savedAmountCents: 40000,
      updatedAt: pastDate(1000),
    })
  );

  // Non-owner member can read via filtered query but cannot update or delete
  await assertSucceeds(bobGoals.where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(
    bobGoals.doc("goal_01").update({
      savedAmountCents: 90000,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobGoals.doc("goal_01").delete());

  // Reject zero or negative targetAmountCents
  await assertFails(
    bobGoals.doc("goal_zero").set({
      groupId: GROUP_ID,
      ownerUid: BOB_UID,
      ownerName: "Bob Santos",
      title: "Meta zerada",
      pillar: "STUDY",
      monthKey: "2026-12",
      targetAmountCents: 0,
      savedAmountCents: 0,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject non-member direct read; filtered returns 0
  await assertFails(carolGoals.doc("goal_01").get());
  const carolSnap = await assertSucceeds(
    carolGoals.where("memberUids", "array-contains", CAROL_UID).get()
  );
  if (carolSnap.size !== 0) {
    throw new Error(`Expected 0 goals for Carol, got ${carolSnap.size}`);
  }

  // Owner deletes own goal
  await assertSucceeds(aliceGoals.doc("goal_01").delete());
});

test("FinanceEntries are append-only, validate optional goalId, and isolate non-members", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("familyGroups").doc(GROUP_ID).set({
      name: "Família Santos",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceEntries = alice.collection("familyGroups").doc(GROUP_ID).collection("financeEntries");
  const bobEntries = bob.collection("familyGroups").doc(GROUP_ID).collection("financeEntries");
  const carolEntries = carol.collection("familyGroups").doc(GROUP_ID).collection("financeEntries");

  // Create income without goalId
  await assertSucceeds(
    aliceEntries.doc("entry_income").set({
      groupId: GROUP_ID,
      ownerUid: ALICE_UID,
      ownerName: "Alice Santos",
      title: "Salário mensal",
      entryType: "INCOME",
      pillar: "ESSENTIAL",
      amountCents: 450000,
      monthKey: "2026-12",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
    })
  );

  // Create saving entry linked to a goalId
  await assertSucceeds(
    aliceEntries.doc("entry_saving").set({
      groupId: GROUP_ID,
      ownerUid: ALICE_UID,
      ownerName: "Alice Santos",
      title: "Aporte reserva",
      entryType: "SAVING",
      pillar: "SAVE",
      amountCents: 50000,
      monthKey: "2026-12",
      goalId: "goal_01",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
    })
  );

  // Reject spoofing ownerUid
  await assertFails(
    bobEntries.doc("entry_spoof").set({
      groupId: GROUP_ID,
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      title: "Gasto falso",
      entryType: "EXPENSE",
      pillar: "LEISURE",
      amountCents: 1000,
      monthKey: "2026-12",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
    })
  );

  // Reject content mutation (append-only ledger)
  await assertFails(
    aliceEntries.doc("entry_income").update({
      amountCents: 999999,
    })
  );

  // Non-owner cannot delete
  await assertFails(bobEntries.doc("entry_income").delete());

  // Non-member cannot read directly; filtered returns 0
  await assertFails(carolEntries.doc("entry_income").get());
  const carolSnap = await assertSucceeds(
    carolEntries.where("memberUids", "array-contains", CAROL_UID).get()
  );
  if (carolSnap.size !== 0) {
    throw new Error(`Expected 0 entries for Carol, got ${carolSnap.size}`);
  }

  // Owner can delete own entry
  await assertSucceeds(aliceEntries.doc("entry_saving").delete());
});

