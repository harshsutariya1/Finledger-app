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

test("Unauthenticated user cannot read or write any FinLedger data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").doc("cash_1").set({
      userId: ALICE_UID,
      name: "Cash",
      type: "CASH",
      balance: 0,
      initialBalance: 0,
      linkedPaymentModes: [],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated user can manage own profile, accounts, and transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // UserProfile create & partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      currencySymbol: "₹",
      showBalance: true,
      monthlyBudget: 25000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      showBalance: false,
      updatedAt: updated,
    })
  );

  // Account create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("cash_1").set({
      userId: ALICE_UID,
      name: "Cash",
      type: "CASH",
      balance: 2100,
      initialBalance: 2100,
      linkedPaymentModes: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("bank_1").set({
      userId: ALICE_UID,
      name: "HDFC Bank",
      type: "BANK_ACCOUNT",
      balance: 50000,
      initialBalance: 50000,
      linkedPaymentModes: ["UPI", "Debit Card"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Expense Transaction (mirrors Kotlin map without @DocumentId `id` and without null optional fields)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 100,
      category: "Shopping",
      accountId: "cash_1",
      accountName: "Cash",
      note: "Milk",
      tags: ["groceries"],
      timestampEpochMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Transfer Transaction referencing both existing accounts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_2").set({
      userId: ALICE_UID,
      type: "TRANSFER",
      amount: 500,
      category: "Transfer",
      accountId: "bank_1",
      accountName: "HDFC Bank",
      toAccountId: "cash_1",
      toAccountName: "Cash",
      tags: [],
      timestampEpochMs: Date.now() - 1500,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Account balance update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("cash_1").update({
      balance: 2000,
      updatedAt: updated,
    })
  );

  // List queries match Kotlin repositories
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").orderBy("timestampEpochMs", "desc").get()
  );
});

test("Cross-user isolation and schema/security violations are rejected", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").set({
      userId: BOB_UID,
      name: "Bob Cash",
      type: "CASH",
      balance: 1000,
      initialBalance: 1000,
      linkedPaymentModes: [],
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").update({
      balance: 99999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & @DocumentId `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("bad_acc").set({
      id: "bad_acc",
      userId: ALICE_UID,
      name: "Bad",
      type: "CASH",
      balance: 0,
      initialBalance: 0,
      linkedPaymentModes: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("future_acc").set({
      userId: ALICE_UID,
      name: "Future",
      type: "CASH",
      balance: 0,
      initialBalance: 0,
      linkedPaymentModes: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Orphaned transaction referencing non-existent account rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("orphan_tx").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 50,
      category: "Food",
      accountId: "non_existent",
      accountName: "Ghost",
      tags: [],
      timestampEpochMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Prerequisite valid account for negative amount test
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_ok").set({
      userId: ALICE_UID,
      name: "OK",
      type: "CASH",
      balance: 100,
      initialBalance: 100,
      linkedPaymentModes: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  // Invalid negative amount rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("neg_tx").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: -25,
      category: "Food",
      accountId: "acc_ok",
      accountName: "OK",
      tags: [],
      timestampEpochMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Loan / Borrowed / Lent accounts with optional metadata allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("loan_home").set({
      userId: ALICE_UID,
      name: "Home Loan",
      type: "LOAN",
      balance: -2500000,
      initialBalance: -2500000,
      linkedPaymentModes: ["Autopay"],
      creditLimit: 3000000,
      dueDay: 5,
      counterparty: "SBI",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("lent_rahul").set({
      userId: ALICE_UID,
      name: "Rahul",
      type: "LENT",
      balance: 5000,
      initialBalance: 5000,
      linkedPaymentModes: ["UPI"],
      counterparty: "Rahul Verma",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid dueDay rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("bad_due").set({
      userId: ALICE_UID,
      name: "Bad Card",
      type: "CREDIT_CARD",
      balance: -1000,
      initialBalance: -1000,
      linkedPaymentModes: [],
      dueDay: 35,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Editing an existing transaction allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_edit").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 100,
      category: "Shopping",
      accountId: "acc_ok",
      accountName: "OK",
      tags: [],
      timestampEpochMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_edit").update({
      amount: 150,
      note: "Updated note",
      category: "Groceries",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Credit card statementDay, emiAmount, EMIs, and bills rules enforce ownership and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Valid credit card with statementDay & dueDay
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("cc_hdfc").set({
      userId: ALICE_UID,
      name: "HDFC Millennia",
      type: "CREDIT_CARD",
      balance: -15000,
      initialBalance: -15000,
      linkedPaymentModes: ["Credit Card"],
      creditLimit: 100000,
      statementDay: 15,
      dueDay: 5,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid loan with emiAmount
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("loan_car").set({
      userId: ALICE_UID,
      name: "Car Loan",
      type: "LOAN",
      balance: -400000,
      initialBalance: -400000,
      linkedPaymentModes: ["Autopay"],
      creditLimit: 500000,
      dueDay: 10,
      emiAmount: 11250,
      counterparty: "ICICI",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid statementDay rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("cc_bad_stmt").set({
      userId: ALICE_UID,
      name: "Bad Card",
      type: "CREDIT_CARD",
      balance: 0,
      initialBalance: 0,
      linkedPaymentModes: [],
      statementDay: 32,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid CreditCardEmi linked to existing card
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("emis").doc("emi_phone").set({
      userId: ALICE_UID,
      accountId: "cc_hdfc",
      accountName: "HDFC Millennia",
      title: "iPhone 16 No-Cost EMI",
      totalAmount: 60000,
      monthlyInstallment: 10000,
      interestRateAnnual: 0,
      processingFee: 199,
      tenureMonths: 6,
      paidMonths: 1,
      remainingAmount: 50000,
      billingDay: 15,
      limitBlocked: true,
      startTimestampMs: Date.now() - 3000000,
      status: "ACTIVE",
      note: "Amazon order",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update EMI installment progress
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("emis").doc("emi_phone").update({
      paidMonths: 2,
      remainingAmount: 40000,
      lastPaidTimestampMs: Date.now() - 500,
      updatedAt: updated,
    })
  );

  // Orphaned EMI referencing missing card rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("emis").doc("emi_orphan").set({
      userId: ALICE_UID,
      accountId: "missing_card",
      accountName: "Ghost Card",
      title: "Laptop",
      totalAmount: 50000,
      monthlyInstallment: 5000,
      tenureMonths: 10,
      paidMonths: 0,
      remainingAmount: 50000,
      billingDay: 5,
      limitBlocked: true,
      startTimestampMs: Date.now() - 1000,
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid EMI paidMonths > tenureMonths rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("emis").doc("emi_bad_paid").set({
      userId: ALICE_UID,
      accountId: "cc_hdfc",
      accountName: "HDFC Millennia",
      title: "Bad EMI",
      totalAmount: 10000,
      monthlyInstallment: 2000,
      tenureMonths: 5,
      paidMonths: 6,
      remainingAmount: 0,
      billingDay: 5,
      limitBlocked: true,
      startTimestampMs: Date.now() - 1000,
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid CreditCardBill linked to existing card
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_dec").set({
      userId: ALICE_UID,
      accountId: "cc_hdfc",
      accountName: "HDFC Millennia",
      periodLabel: "Dec 2026",
      statementDateMs: Date.now() - 100000,
      dueDateMs: Date.now() + 864000000,
      totalDue: 15000,
      minimumDue: 750,
      paidAmount: 0,
      status: "UNPAID",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Pay partial bill
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_dec").update({
      paidAmount: 5000,
      status: "PARTIAL",
      updatedAt: updated,
    })
  );

  // Invalid bill status rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_dec").update({
      status: "CANCELLED",
      updatedAt: updated,
    })
  );

  // Cross-user isolation on emis and bills
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("emis").doc("emi_phone").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_dec").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("emis").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bills").get());

  // List queries match Kotlin repository
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("emis").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").orderBy("statementDateMs", "desc").get()
  );
});

test("Recurring transactions rules enforce ownership, schema, and auto-post links", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_1").set({
      userId: ALICE_UID,
      name: "HDFC Bank",
      type: "BANK_ACCOUNT",
      balance: 80000,
      initialBalance: 80000,
      linkedPaymentModes: ["UPI"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_netflix").set({
      userId: ALICE_UID,
      title: "Netflix",
      type: "EXPENSE",
      amount: 649,
      category: "Subscriptions",
      accountId: "hdfc_1",
      accountName: "HDFC Bank",
      frequency: "MONTHLY",
      dayOfMonth: 5,
      startTimestampMs: Date.now() - 86400000,
      nextDueTimestampMs: Date.now() + 86400000,
      active: true,
      autoPost: true,
      occurrencesPosted: 0,
      note: "Standard plan",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Auto-posted transaction referencing recurringId succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("rec_rec_netflix_20261205").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 649,
      category: "Subscriptions",
      accountId: "hdfc_1",
      accountName: "HDFC Bank",
      note: "Netflix",
      tags: [],
      recurringId: "rec_netflix",
      timestampEpochMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update schedule & pause succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_netflix").update({
      active: false,
      lastPostedTimestampMs: Date.now() - 1000,
      updatedAt: updated,
    })
  );

  // Invalid frequency rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_bad_freq").set({
      userId: ALICE_UID,
      title: "Bad Rule",
      type: "EXPENSE",
      amount: 100,
      category: "Subscriptions",
      accountId: "hdfc_1",
      accountName: "HDFC Bank",
      frequency: "BIWEEKLY",
      dayOfMonth: 1,
      startTimestampMs: Date.now(),
      nextDueTimestampMs: Date.now(),
      active: true,
      autoPost: true,
      occurrencesPosted: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-positive amount rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_zero").set({
      userId: ALICE_UID,
      title: "Zero",
      type: "EXPENSE",
      amount: 0,
      category: "Subscriptions",
      accountId: "hdfc_1",
      accountName: "HDFC Bank",
      frequency: "MONTHLY",
      dayOfMonth: 1,
      startTimestampMs: Date.now(),
      nextDueTimestampMs: Date.now(),
      active: true,
      autoPost: true,
      occurrencesPosted: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Missing account rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_orphan").set({
      userId: ALICE_UID,
      title: "Orphan",
      type: "EXPENSE",
      amount: 500,
      category: "Bills & Utilities",
      accountId: "missing_acc",
      accountName: "Ghost",
      frequency: "MONTHLY",
      dayOfMonth: 1,
      startTimestampMs: Date.now(),
      nextDueTimestampMs: Date.now(),
      active: true,
      autoPost: true,
      occurrencesPosted: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_netflix").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recurring").get());

  // List & delete succeed for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recurring").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_netflix").delete());
});

