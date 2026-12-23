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
const ADMIN_UID = "admin_uid_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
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

function baseUserPayload(uid) {
  const now = pastDate(10000);
  return {
    userId: uid,
    displayName: "Alice Creator",
    language: "ar",
    themeMode: "dark",
    role: "user",
    subscriptionTier: "free",
    totalRequests: 0,
    dailyLimit: 25,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(baseUserPayload(ALICE_UID)));
  await assertFails(db.collection("app_config").doc("global").get());
  await assertFails(db.collection("usage_logs").get());
});

test("User profile creation, update, and privilege escalation prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const payload = baseUserPayload(ALICE_UID);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(payload));

  // Allowed partial update (displayName, language, themeMode, totalRequests, updatedAt)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "fr",
      themeMode: "light",
      totalRequests: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Reject self-elevation to admin or pro
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "pro",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyLimit: 9999,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Regular user cannot create profile as admin or pro
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...baseUserPayload(BOB_UID),
      role: "admin",
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...baseUserPayload(BOB_UID),
      subscriptionTier: "enterprise",
    })
  );

  // Regular user cannot list users or read another user's profile
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Private PII isolation under users/{uid}/private/info", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").get()
  );
});

test("Conversations, messages, and projects are owner-isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(8000);

  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      botId: "smart_chat",
      title: "AI Strategy",
      lastMessage: "Hello",
      modelName: "gemini-4-hydrogen",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    convRef.collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Hello AI Master",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").get()
  );

  // Messages are immutable on update
  await assertFails(
    convRef.collection("messages").doc("msg_1").update({
      text: "Tampered",
    })
  );

  // Projects
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  await assertSucceeds(
    projRef.set({
      userId: ALICE_UID,
      studioType: "builder",
      toolId: "website_gen",
      title: "Landing Page",
      prompt: "Build portfolio site",
      outputText: "<html></html>",
      outputFormat: "html",
      modelName: "gemini-4-hydrogen",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject @DocumentId `id` field in map payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      studioType: "files",
      toolId: "pdf_summary",
      title: "Bad Doc",
      prompt: "p",
      outputText: "out",
      outputFormat: "txt",
      modelName: "gemini-4-hydrogen",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get()
  );
});

test("Usage logs query alignment and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    aliceDb.collection("usage_logs").doc("log_1").set({
      userId: ALICE_UID,
      studioType: "chat",
      toolId: "coding",
      modelName: "gemini-4-hydrogen",
      approxTokens: 450,
      status: "success",
      createdAt: now,
    })
  );

  // Cannot log under another user's ID
  await assertFails(
    aliceDb.collection("usage_logs").doc("log_2").set({
      userId: BOB_UID,
      studioType: "chat",
      toolId: "coding",
      modelName: "gemini-4-hydrogen",
      approxTokens: 100,
      status: "success",
      createdAt: now,
    })
  );

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    aliceDb.collection("usage_logs").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list query denied for non-admin
  await assertFails(aliceDb.collection("usage_logs").get());

  // Regular user cannot read another user's log or mutate logs
  await assertFails(bobDb.collection("usage_logs").doc("log_1").get());
  await assertFails(aliceDb.collection("usage_logs").doc("log_1").update({ approxTokens: 1 }));
});

test("Admin RBAC: spoofed email rejected, verified admin can manage users and global config", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "chabrk6@gmail.com",
      email_verified: false,
    })
    .firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "chabrk6@gmail.com",
      email_verified: true,
    })
    .firestore();

  const now = pastDate(5000);
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseUserPayload(ALICE_UID)));

  const configPayload = {
    defaultModel: "gemini-4-hydrogen",
    fallbackModel: "gemini-3.5-flash-lite",
    maintenanceMode: false,
    bannerEnabled: true,
    announcementAr: "أهلاً بكم في AI Master",
    announcementFr: "Bienvenue sur AI Master",
    announcementEn: "Welcome to AI Master",
    freeDailyLimit: 25,
    proDailyLimit: 500,
    disabledBots: [],
    updatedAt: now,
  };

  // Non-admin & spoofed admin cannot write app_config or list users
  await assertFails(aliceDb.collection("app_config").doc("global").set(configPayload));
  await assertFails(spoofedAdminDb.collection("app_config").doc("global").set(configPayload));
  await assertFails(spoofedAdminDb.collection("users").get());

  // Verified admin succeeds
  await assertSucceeds(verifiedAdminDb.collection("app_config").doc("global").set(configPayload));
  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());
  await assertSucceeds(verifiedAdminDb.collection("users").get());
  await assertSucceeds(
    verifiedAdminDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "pro",
      dailyLimit: 500,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(verifiedAdminDb.collection("usage_logs").get());
});
