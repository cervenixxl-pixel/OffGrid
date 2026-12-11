const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_operator_1";
const BOB_UID = "bob_operator_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validConfig(uid, ts) {
  return {
    userId: uid,
    profileId: "house_61_5",
    marketModel: "YELLOWGRID_VPP",
    strategyPreset: "BALANCED",
    buyTriggerRon: 0.78,
    sellTriggerRon: 1.02,
    socFloorPercent: 15.0,
    agentEnabled: false,
    negativePriceGuardEnabled: true,
    autoTradeEquitiesEnabled: true,
    solarRegion: "BUCHAREST",
    skyCondition: "CLEAR",
    solarSmartChargeEnabled: true,
    currentSocPercent: 15.1,
    gridSessionPnlRon: 25.39,
    realizedEquityPnlRon: 0.0,
    neutralConditionsLocked: true,
    autoApplyConsensus: false,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated requests are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(
    db
      .collection("users")
      .doc(ALICE_UID)
      .collection("desk_config")
      .doc("primary")
      .set(validConfig(ALICE_UID, now))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("ledger_entries").get()
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("openbot_frames").get()
  );
});

test("User profile create, partial update, immutable guards, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Grid",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice VPP Lead",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & immutable createdAt rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write & collection listing rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
});

test("Desk config create, update, future timestamp rejection, and shadow field block", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("desk_config")
    .doc("primary");

  await assertSucceeds(docRef.set(validConfig(ALICE_UID, created)));
  await assertSucceeds(
    docRef.update({
      buyTriggerRon: 0.72,
      sellTriggerRon: 1.15,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    docRef.update({
      buyTriggerRon: 0.7,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Extra @DocumentId "id" key rejected on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("desk_config")
      .doc("secondary")
      .set({ ...validConfig(ALICE_UID, created), id: "secondary" })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("desk_config")
      .doc("primary")
      .get()
  );
});

test("Ledger entries and OpenBot frames enforce owner scope, enum bounds, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  const ledgerRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("ledger_entries")
    .doc("entry_1");
  await assertSucceeds(
    ledgerRef.set({
      userId: ALICE_UID,
      slotLabel: "10:00",
      side: "BUY",
      instrumentType: "PZU_GRID",
      instrumentTitle: "RO PZU (61.44 kWh BESS)",
      rationale: "Manual buy override",
      quantityLabel: "1.3 kWh (5.0 kW)",
      priceLabel: "0.740 RON/kWh",
      netRon: -0.96,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger_entries")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );
  // Ledger entries are immutable
  await assertFails(ledgerRef.update({ netRon: 999.0 }));
  await assertSucceeds(ledgerRef.delete());

  const frameRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("openbot_frames")
    .doc("frame_1");
  await assertSucceeds(
    frameRef.set({
      userId: ALICE_UID,
      cycleNumber: 1,
      slotLabel: "10:00",
      timestampLabel: "10:00:12",
      fromAgent: "OB_GRID",
      toLabel: "OB-RISK",
      messageType: "TELEMETRY",
      conditionTag: "NEUTRAL",
      headline: "Neutral OPCOM PZU snapshot",
      body: "Spot 1.476 RON/kWh, frequency 49.970 Hz.",
      metricPill: "1.476 RON/kWh",
      confidencePercent: 88,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("openbot_frames")
      .orderBy("createdAt", "desc")
      .limit(72)
      .get()
  );
  // Cross-user list blocked
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("openbot_frames").get()
  );
  // Invalid agent enum blocked
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("openbot_frames")
      .doc("frame_bad")
      .set({
        userId: ALICE_UID,
        cycleNumber: 1,
        slotLabel: "10:00",
        timestampLabel: "10:00:12",
        fromAgent: "ROGUE_BOT",
        toLabel: "ALL",
        messageType: "TELEMETRY",
        conditionTag: "NEUTRAL",
        headline: "Bad",
        body: "Bad",
        metricPill: "0",
        confidencePercent: 50,
        createdAt: ts,
      })
  );
});
