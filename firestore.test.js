const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user: cannot read or write any user inventory collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").set({
      userId: ALICE_UID,
      name: "Unauthorized Milk",
      categoryName: "Dairy & Eggs",
      unit: "LTR",
      lowStockThreshold: 5,
      clientUpdatedAt: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated owner: valid category, product, batch, and transaction creates and partial updates succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_dairy").set({
      userId: ALICE_UID,
      name: "Dairy & Eggs",
      colorHex: "#0EA5E9",
      iconName: "egg",
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").set({
      userId: ALICE_UID,
      name: "Fresh Milk 1L",
      barcode: "8901234567890",
      brand: "Aarong",
      categoryId: "cat_dairy",
      categoryName: "Dairy & Eggs",
      unit: "LTR",
      lowStockThreshold: 5,
      defaultSupplier: "Dhaka Dairy",
      defaultLocation: "Chiller 1",
      notes: "Keep cold",
      imageStoragePath: `users/${ALICE_UID}/product_images/prod_1.jpg`,
      imageSizeBytes: 24576,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").update({
      name: "Fresh Milk 1L Organic",
      imageStoragePath: `users/${ALICE_UID}/product_images/prod_1.jpg`,
      imageSizeBytes: 32768,
      clientUpdatedAt: 2000,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("batches").doc("batch_1").set({
      userId: ALICE_UID,
      productId: "prod_1",
      batchNumber: "B-001",
      quantity: 12,
      purchasePrice: 80,
      sellingPrice: 95,
      expiryDateEpochDay: 21000,
      receivedDateEpochDay: 20950,
      supplier: "Dhaka Dairy",
      location: "Chiller 1",
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stockTransactions").doc("tx_1").set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "Fresh Milk 1L Organic",
      batchId: "batch_1",
      batchNumber: "B-001",
      type: "ADD",
      quantityDelta: 12,
      previousQty: 0,
      newQty: 12,
      toLocation: "Chiller 1",
      unitCost: 80,
      reason: "Initial stock",
      performedBy: "Alice",
      clientCreatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List queries succeed on owner's subcollections (including empty ones)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("batches").get());
});

test("Security bounds: reject ghost fields, negative quantities, future timestamps, and immutable field mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Ghost field rejected (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_ghost").set({
      userId: ALICE_UID,
      name: "Milk",
      categoryName: "Dairy",
      unit: "LTR",
      lowStockThreshold: 5,
      isAdmin: true,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Extra @DocumentId 'id' field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_id").set({
      id: "prod_id",
      userId: ALICE_UID,
      name: "Milk",
      categoryName: "Dairy",
      unit: "LTR",
      lowStockThreshold: 5,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Negative batch quantity rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("batches").doc("batch_neg").set({
      userId: ALICE_UID,
      productId: "prod_1",
      batchNumber: "B-NEG",
      quantity: -1,
      purchasePrice: 10,
      sellingPrice: 12,
      expiryDateEpochDay: 21000,
      receivedDateEpochDay: 20950,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_future").set({
      userId: ALICE_UID,
      name: "Future",
      colorHex: "#000000",
      iconName: "star",
      clientUpdatedAt: 1000,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Create valid product then try mutating createdAt on update -> fail
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_imm").set({
      userId: ALICE_UID,
      name: "Butter",
      categoryName: "Dairy",
      unit: "PACK",
      lowStockThreshold: 2,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_imm").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's inventory", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("products").doc("bob_prod").set({
      userId: BOB_UID,
      name: "Bob Juice",
      categoryName: "Beverages",
      unit: "LTR",
      lowStockThreshold: 3,
      clientUpdatedAt: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("products").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("products").doc("bob_prod").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("products").doc("bob_prod").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("products").doc("bob_prod").delete());
});
