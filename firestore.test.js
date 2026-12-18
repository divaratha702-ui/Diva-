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
const ADMIN_EMAIL = "divakar.skilljobbie@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

async function seedApprovedUser(uid, username, email) {
  const now = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(uid).set({
      uid,
      email,
      username,
      usernameLower: username.toLowerCase(),
      displayName: username,
      bio: "Private user",
      avatarPreset: "AMETHYST",
      passwordSalt: "salt_12345678",
      passwordHash: "hash_1234567890abcdef1234567890abcdef",
      approvalStatus: "APPROVED",
      role: "USER",
      online: true,
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("user_directory").doc(uid).set({
      uid,
      username,
      usernameLower: username.toLowerCase(),
      displayName: username,
      bio: "Private user",
      avatarPreset: "AMETHYST",
      approvalStatus: "APPROVED",
      online: true,
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("usernames").doc(username.toLowerCase()).set({
      uid,
      username,
      createdAt: now,
    });
  });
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated context: cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("user_directory").where("approvalStatus", "==", "APPROVED").get());
  await assertFails(unauthDb.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Registration: user can register as PENDING/USER, cannot self-approve or escalate role", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = pastDate(2000);

  // Escalated role/approval must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      passwordSalt: "salt_12345678",
      passwordHash: "hash_1234567890abcdef1234567890abcdef",
      approvalStatus: "APPROVED",
      role: "USER",
      online: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      passwordSalt: "salt_12345678",
      passwordHash: "hash_1234567890abcdef1234567890abcdef",
      approvalStatus: "PENDING",
      role: "ADMIN",
      online: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid PENDING registration succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      avatarPreset: "AMETHYST",
      passwordSalt: "salt_12345678",
      passwordHash: "hash_1234567890abcdef1234567890abcdef",
      approvalStatus: "PENDING",
      role: "USER",
      online: true,
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      avatarPreset: "AMETHYST",
      approvalStatus: "PENDING",
      online: true,
      lastSeenAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Pending user cannot list directory
  await assertFails(
    aliceDb.collection("user_directory").where("approvalStatus", "==", "APPROVED").get()
  );
});

test("Email spoofing & PII isolation: unverified admin email rejected, users PII isolated", async () => {
  await seedApprovedUser(ALICE_UID, "alice_dev", "alice@example.com");
  await seedApprovedUser(BOB_UID, "bob_sec", "bob@example.com");

  const spoofedDb = testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofedDb.collection("users").get());

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertSucceeds(aliceDb.collection("user_directory").where("approvalStatus", "==", "APPROVED").get());
  await assertFails(aliceDb.collection("user_directory").get());
});

test("Admin approval workflow: bootstrap admin approves pending user", async () => {
  const now = pastDate(3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      passwordSalt: "salt_12345678",
      passwordHash: "hash_1234567890abcdef1234567890abcdef",
      approvalStatus: "PENDING",
      role: "USER",
      online: false,
      createdAt: now,
      updatedAt: now,
    });
    await ctx.firestore().collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "alice_dev",
      usernameLower: "alice_dev",
      displayName: "Alice",
      approvalStatus: "PENDING",
      online: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("user_directory").doc(ALICE_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
});

test("1-to-1 Conversations & Messages: participants chat, receipts advance, third-party denied", async () => {
  await seedApprovedUser(ALICE_UID, "alice_dev", "alice@example.com");
  await seedApprovedUser(BOB_UID, "bob_sec", "bob@example.com");
  await seedApprovedUser(CHARLIE_UID, "charlie_x", "charlie@example.com");

  const convId = `${ALICE_UID}_${BOB_UID}`;
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Hey Bob",
      lastMessageType: "TEXT",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      recipientId: BOB_UID,
      type: "TEXT",
      text: "Hey Bob",
      status: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read conversation, direct message, or run unfiltered query
  await assertFails(
    charlieDb.collection("conversations").doc(convId).get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").get()
  );

  // Bob marks delivered then seen
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      status: "DELIVERED",
      deliveredAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      status: "SEEN",
      seenAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  // Cannot regress SEEN -> DELIVERED
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      status: "DELIVERED",
      updatedAt: pastDate(100),
    })
  );

  // Alice can edit her own TEXT message
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      text: "Hey Bob (edited)",
      editedAt: pastDate(50),
      updatedAt: pastDate(50),
    })
  );

  // Bob (recipient) cannot edit Alice's text
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      text: "Tampered",
      editedAt: pastDate(40),
      updatedAt: pastDate(40),
    })
  );

  // Alice (sender) cannot spoof receipt status
  await assertFails(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      status: "SENT",
      updatedAt: pastDate(30),
    })
  );

  // Third-party (Charlie) cannot delete messages or conversation; both participants can delete any message or conversation
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").delete()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).delete()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).delete()
  );
});

test("Blocks & Reports: blocked user cannot message or call; reports isolated", async () => {
  await seedApprovedUser(ALICE_UID, "alice_dev", "alice@example.com");
  await seedApprovedUser(BOB_UID, "bob_sec", "bob@example.com");

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(2000);
  const convId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("blocks").doc(`${ALICE_UID}_${BOB_UID}`).set({
      blockerId: ALICE_UID,
      blockedId: BOB_UID,
      blockedUsername: "bob_sec",
      createdAt: now,
    })
  );

  // Bob cannot send message or initiate call to Alice while blocked
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_blocked").set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      recipientId: ALICE_UID,
      type: "TEXT",
      text: "Bypass",
      status: "SENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("calls").doc("call_blocked").set({
      callerId: BOB_UID,
      callerUsername: "bob_sec",
      callerDisplayName: "Bob",
      calleeId: ALICE_UID,
      calleeUsername: "alice_dev",
      calleeDisplayName: "Alice",
      participantUids: [BOB_UID, ALICE_UID],
      callType: "VOICE",
      status: "RINGING",
      durationSec: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can submit report, Bob cannot read it
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      reportedUserId: BOB_UID,
      reportedUsername: "bob_sec",
      reason: "Spam",
      details: "Unwanted messages",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
});

test("Calls: terminal state locking prevents mutating ENDED or REJECTED call", async () => {
  await seedApprovedUser(ALICE_UID, "alice_dev", "alice@example.com");
  await seedApprovedUser(BOB_UID, "bob_sec", "bob@example.com");

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerUsername: "alice_dev",
      callerDisplayName: "Alice",
      calleeId: BOB_UID,
      calleeUsername: "bob_sec",
      calleeDisplayName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0...",
      durationSec: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "REJECTED",
      endedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Cannot mutate terminal state
  await assertFails(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ACCEPTED",
      updatedAt: pastDate(500),
    })
  );

  // Outsider cannot delete call, participants can delete call from history
  await seedApprovedUser(CHARLIE_UID, "charlie_x", "charlie@example.com");
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("calls").doc("call_1").delete());
  await assertSucceeds(bobDb.collection("calls").doc("call_1").delete());
});
