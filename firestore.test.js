const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_walletto_uid";
const BOB_UID = "bob_walletto_uid";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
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

test("Unauthenticated user cannot read or write profiles or financial collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cash_sources").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_sources")
      .doc("src-1")
      .set({
        userId: ALICE_UID,
        localId: 1,
        name: "Teaching",
        iconKey: "teaching",
        colorHex: "#00B04F",
        description: "Tuition",
        sortOrder: 0,
        archived: false,
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

test("User profile: owner create, partial update, immutable createdAt, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Kumar",
      email: "alice@example.com",
      currencyCode: "INR",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update preserves immutable createdAt & userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice K.",
      updatedAt: pastDate(1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field (shadow update attack)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read, list, or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
});

test("Cash Sources, Cash Earnings, and Payments: owner CRUD, partial update, and strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  const srcRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cash_sources")
    .doc("sync-src-teaching");

  await assertSucceeds(
    srcRef.set({
      userId: ALICE_UID,
      localId: 1,
      name: "Teaching",
      iconKey: "teaching",
      colorHex: "#00B04F",
      description: "Private math coaching",
      sortOrder: 0,
      archived: false,
      deleted: false,
      version: 1,
      clientUpdatedAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const earnRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cash_earnings")
    .doc("sync-earn-student1");

  await assertSucceeds(
    earnRef.set({
      userId: ALICE_UID,
      localId: 10,
      sourceId: 1,
      personName: "Student 1",
      customerName: "Student 1",
      serviceDescription: "December Tuition",
      totalAmountPaise: 50000,
      dateMillis: Date.now() - 86400000,
      expectedPaymentDateMillis: Date.now() + 86400000,
      status: "PENDING",
      paymentMethod: "Cash",
      notes: "Batch A",
      deleted: false,
      version: 1,
      clientUpdatedAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Mark as received update mirrors Kotlin sync update
  await assertSucceeds(
    earnRef.update({
      status: "RECEIVED",
      actualPaymentDateMillis: Date.now(),
      destinationWalletId: 1,
      version: 2,
      clientUpdatedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  // Payment record
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_earning_payments")
      .doc("sync-pay-1")
      .set({
        userId: ALICE_UID,
        localId: 100,
        cashEarningId: 10,
        walletId: 1,
        transactionId: 500,
        amountPaise: 50000,
        paymentDateMillis: Date.now(),
        paymentMethod: "UPI",
        notes: "Paid in full",
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Owner list queries succeed (even on empty subcollections)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cash_sources").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cash_earnings").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").get()
  );

  // Reject invalid status enum
  await assertFails(
    earnRef.update({
      status: "INVALID_STATUS",
      version: 3,
      updatedAt: pastDate(500),
    })
  );

  // Reject negative/zero amount
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_earnings")
      .doc("sync-earn-bad")
      .set({
        userId: ALICE_UID,
        localId: 11,
        sourceId: 1,
        personName: "Bad",
        customerName: "Bad",
        serviceDescription: "Zero amount",
        totalAmountPaise: 0,
        dateMillis: Date.now(),
        status: "PENDING",
        paymentMethod: "Cash",
        notes: "",
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject identity spoofing (userId != auth.uid)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_sources")
      .doc("sync-src-spoof")
      .set({
        userId: BOB_UID,
        localId: 2,
        name: "Spoof",
        iconKey: "cash",
        colorHex: "#00B04F",
        description: "",
        sortOrder: 1,
        archived: false,
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Cross-user isolation: Bob cannot read, list, or write Alice's cash sources/earnings
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cash_sources").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_earnings")
      .doc("sync-earn-student1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cash_earnings")
      .doc("sync-earn-student1")
      .update({ notes: "Hacked", updatedAt: pastDate(500) })
  );
});

test("Transactions and Wallets sync payloads enforce allowlists and reject extra keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("sync-wallet-cash")
      .set({
        userId: ALICE_UID,
        localId: 1,
        name: "Cash",
        initialBalancePaise: 0,
        iconKey: "cash",
        colorHex: "#00B04F",
        description: "Cash in hand",
        sortOrder: 0,
        archived: false,
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("sync-tx-1")
      .set({
        userId: ALICE_UID,
        localId: 1,
        type: "INCOME_RECEIVED",
        amountPaise: 50000,
        dateMillis: Date.now(),
        walletId: 1,
        cashSourceId: 1,
        referenceId: 10,
        relatedPerson: "Student 1",
        description: "Tuition received",
        notes: "",
        paymentMethod: "Cash",
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject extra @DocumentId 'id' key in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("sync-wallet-extra")
      .set({
        id: "sync-wallet-extra",
        userId: ALICE_UID,
        localId: 2,
        name: "Bank",
        initialBalancePaise: 0,
        iconKey: "bank",
        colorHex: "#26A69A",
        description: "",
        sortOrder: 1,
        archived: false,
        deleted: false,
        version: 1,
        clientUpdatedAtMillis: Date.now(),
        createdAt: ts,
        updatedAt: ts,
      })
  );
});
