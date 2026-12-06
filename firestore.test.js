const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_commander_01";
const BOB_UID = "bob_commander_02";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("matches").where("mode", "==", "MULTIPLAYER").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Ghost",
      preferredRole: "INFANTRY",
      matchesPlayed: 0,
      wins: 0,
      kills: 0,
      trenchesDug: 0,
      barricadesBuilt: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("UserProfile create, update, isolation, and shadow-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create payload (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Rommel44",
      preferredRole: "TANK",
      matchesPlayed: 0,
      wins: 0,
      kills: 0,
      trenchesDug: 0,
      barricadesBuilt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      kills: 14,
      trenchesDug: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ kills: 999 }));

  // Reject ghost field & @DocumentId `id` injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      callsign: "Bob",
      preferredRole: "INFANTRY",
      matchesPlayed: 0,
      wins: 0,
      kills: 0,
      trenchesDug: 0,
      barricadesBuilt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      kills: 20,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("MatchRoom create, multiplayer join, battle updates, and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_normandy_01").set({
      hostUid: ALICE_UID,
      title: "Normandy Coastal Assault",
      mode: "MULTIPLAYER",
      status: "LOBBY",
      maxPlayers: 20,
      alliesTickets: 250,
      axisTickets: 250,
      zoneAOwner: "NEUTRAL",
      zoneBOwner: "NEUTRAL",
      zoneCOwner: "NEUTRAL",
      winnerTeam: "NONE",
      playerCount: 1,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Solo match owned by Alice
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_solo_01").set({
      hostUid: ALICE_UID,
      title: "Solo Skirmish",
      mode: "SOLO",
      status: "IN_PROGRESS",
      maxPlayers: 1,
      alliesTickets: 200,
      axisTickets: 200,
      zoneAOwner: "NEUTRAL",
      zoneBOwner: "NEUTRAL",
      zoneCOwner: "NEUTRAL",
      winnerTeam: "NONE",
      playerCount: 1,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob can query MULTIPLAYER lobbies, cannot read Alice's SOLO match, cannot run unfiltered query
  await assertSucceeds(bobDb.collection("matches").where("mode", "==", "MULTIPLAYER").get());
  await assertFails(bobDb.collection("matches").doc("match_solo_01").get());
  await assertFails(bobDb.collection("matches").get());

  // Bob joins MULTIPLAYER lobby
  await assertSucceeds(
    bobDb.collection("matches").doc("match_normandy_01").update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host starts match and updates Zone B capture
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_normandy_01").update({
      status: "IN_PROGRESS",
      zoneBOwner: "ALLIES",
      axisTickets: 230,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Third player (Charlie) can join an active IN_PROGRESS multiplayer room
  const charlieDb = testEnv.authenticatedContext("charlie_commander_03").firestore();
  await assertSucceeds(
    charlieDb.collection("matches").doc("match_normandy_01").update({
      memberUids: [ALICE_UID, BOB_UID, "charlie_commander_03"],
      playerCount: 3,
      updatedAt: new Date(Date.now() - 350),
    })
  );

  // Cannot hijack room by dropping existing members while joining
  const rogueDb = testEnv.authenticatedContext("rogue_04").firestore();
  await assertFails(
    rogueDb.collection("matches").doc("match_normandy_01").update({
      memberUids: ["rogue_04"],
      playerCount: 1,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Finish match -> terminal state locking prevents further updates
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_normandy_01").update({
      status: "FINISHED",
      winnerTeam: "ALLIES",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("matches").doc("match_normandy_01").update({
      alliesTickets: 500,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Participants, TacticalOrders, and Fortifications parity and ownership checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").set({
      hostUid: ALICE_UID,
      title: "Beachhead 10v10",
      mode: "MULTIPLAYER",
      status: "IN_PROGRESS",
      maxPlayers: 20,
      alliesTickets: 250,
      axisTickets: 250,
      zoneAOwner: "NEUTRAL",
      zoneBOwner: "NEUTRAL",
      zoneCOwner: "NEUTRAL",
      winnerTeam: "NONE",
      playerCount: 2,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Participant doc ID must match caller UID
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").collection("participants").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "AlphaLead",
      team: "ALLIES",
      role: "INFANTRY",
      commandRank: "FIELD_COMMANDER",
      posX: 12.5,
      posY: 1.5,
      posZ: -20.0,
      yaw: 90.0,
      pitch: 0.0,
      hp: 100,
      alive: true,
      kills: 0,
      matchMode: "MULTIPLAYER",
      updatedAt: now,
    })
  );

  // Bob cannot spoof Alice's participant document
  await assertFails(
    bobDb.collection("matches").doc("match_mp_2").collection("participants").doc(ALICE_UID).update({
      hp: 0,
      alive: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // TacticalOrder creation & aligned query
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").collection("orders").doc("order_01").set({
      userId: ALICE_UID,
      issuerCallsign: "AlphaLead",
      team: "ALLIES",
      orderType: "ATTACK_ZONE",
      targetZone: "B",
      targetX: 0.0,
      targetZ: 15.0,
      matchMode: "MULTIPLAYER",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").collection("orders").doc("order_02").set({
      userId: ALICE_UID,
      issuerCallsign: "AlphaLead",
      team: "ALLIES",
      orderType: "DEFEND_ZONE",
      targetZone: "A",
      targetX: -28.0,
      targetZ: 18.0,
      matchMode: "MULTIPLAYER",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").collection("orders").doc("order_03").set({
      userId: ALICE_UID,
      issuerCallsign: "AlphaLead",
      team: "ALLIES",
      orderType: "ATTACK_ENEMY_COMMANDER",
      targetZone: "NONE",
      targetX: 4.0,
      targetZ: 52.0,
      matchMode: "MULTIPLAYER",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_mp_2").collection("orders").where("matchMode", "==", "MULTIPLAYER").get()
  );

  // Fortification creation (trench) & aligned query
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_mp_2").collection("fortifications").doc("fort_01").set({
      userId: ALICE_UID,
      team: "ALLIES",
      fortType: "TRENCH",
      gridX: 4,
      gridZ: 12,
      yaw: 0.0,
      hp: 250,
      matchMode: "MULTIPLAYER",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_mp_2").collection("fortifications").where("matchMode", "==", "MULTIPLAYER").get()
  );
});
