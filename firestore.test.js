const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CUSTOMER_UID = "customer_alice_01";
const OWNER_UID = "owner_rahim_02";
const STAFF_UID = "staff_karim_03";
const ATTACKER_UID = "attacker_eve_04";
const ADMIN_UID = "super_admin_05";
const ADMIN_EMAIL = "manojitmi72@gmail.com";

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

// =============================================================================
// 1. DEFAULT DENY & UNAUTHENTICATED PROTECTION
// =============================================================================
test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("businesses").where("verificationStatus", "==", "VERIFIED").where("suspended", "==", false).get());
  await assertFails(unauthDb.collection("bookings").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("auditLogs").get());
  await assertFails(
    unauthDb.collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      displayName: "Anon",
      preferredLanguage: "en",
      primaryRole: "CUSTOMER",
      notificationsEnabled: true,
      privacyConsentAccepted: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

// =============================================================================
// 2. USER PROFILE PII ISOLATION & ANTI-ESCALATION
// =============================================================================
test("User can create and partially update own profile, but cannot access other users or inject ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(CUSTOMER_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const eveDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      displayName: "Alice Rahman",
      email: "alice@example.com",
      preferredLanguage: "en",
      primaryRole: "CUSTOMER",
      notificationsEnabled: true,
      privacyConsentAccepted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(CUSTOMER_UID).update({
      preferredLanguage: "bn",
      phone: "+8801700000000",
      updatedAt: pastDate(1000),
    })
  );

  // Shadow update with ghost field (isAdmin / role) MUST fail
  await assertFails(
    aliceDb.collection("users").doc(CUSTOMER_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp MUST fail
  await assertFails(
    aliceDb.collection("users").doc(CUSTOMER_UID).update({
      displayName: "Future User",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Cross-user PII read & list MUST fail
  await assertFails(eveDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(eveDb.collection("users").get());

  // Cannot self-register in /admins
  await assertFails(
    eveDb.collection("admins").doc(ATTACKER_UID).set({
      uid: ATTACKER_UID,
      grantedAt: pastDate(),
    })
  );
});

// =============================================================================
// 3. BUSINESS REGISTRATION, SELF-VERIFICATION DENIAL & SUPER ADMIN APPROVAL
// =============================================================================
test("Business owner registers PENDING_VERIFICATION business; cannot self-verify; verified Super Admin approves", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "owner@clinic.example",
    email_verified: true,
  }).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const spoofAdminDb = testEnv.authenticatedContext(ATTACKER_UID, {
    email: ADMIN_EMAIL,
    email_verified: false, // Spoof attack!
  }).firestore();
  const superAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  const ts = pastDate(5000);
  const baseBusiness = {
    ownerId: OWNER_UID,
    name: "Dhaka Care Clinic",
    category: "CLINIC",
    description: "Outpatient consultation and diagnostics",
    address: "12 Dhanmondi Road",
    city: "Dhaka",
    contactPhone: "+8801711111111",
    timezone: "Asia/Dhaka",
    openingHoursSummary: "09:00 - 20:00",
    schedulingPolicy: "SHARED_QUEUE",
    verificationStatus: "PENDING_VERIFICATION",
    suspended: false,
    acceptingTokens: true,
    maxActiveTokensPerCustomer: 2,
    noShowGraceMinutes: 10,
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner CANNOT create an already-verified business
  await assertFails(
    ownerDb.collection("businesses").doc("biz_illegal").set({
      ...baseBusiness,
      verificationStatus: "VERIFIED",
    })
  );

  // Owner CAN create a PENDING_VERIFICATION business
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_01").set(baseBusiness)
  );

  // Owner CANNOT self-verify via update
  await assertFails(
    ownerDb.collection("businesses").doc("biz_01").update({
      verificationStatus: "VERIFIED",
      updatedAt: pastDate(1000),
    })
  );

  // Unverified spoofed admin email CANNOT approve
  await assertFails(
    spoofAdminDb.collection("businesses").doc("biz_01").update({
      verificationStatus: "VERIFIED",
      updatedAt: pastDate(1000),
    })
  );

  // Customer cannot read unverified business
  await assertFails(customerDb.collection("businesses").doc("biz_01").get());

  // Verified Super Admin approves business & writes immutable audit log
  await assertSucceeds(
    superAdminDb.collection("businesses").doc("biz_01").update({
      verificationStatus: "VERIFIED",
      verificationNotes: "License verified",
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    superAdminDb.collection("auditLogs").doc("audit_01").set({
      actorId: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "APPROVE_BUSINESS",
      targetType: "BUSINESS",
      targetId: "biz_01",
      summary: "Approved Dhaka Care Clinic",
      createdAt: pastDate(900),
    })
  );

  // Audit logs are immutable even for Super Admin
  await assertFails(
    superAdminDb.collection("auditLogs").doc("audit_01").update({
      summary: "Tampered",
    })
  );

  // Owner CAN update business location coordinates and Google Maps link
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_01").update({
      latitude: 23.7461,
      longitude: 90.3742,
      googleMapsUrl: "https://www.google.com/maps?q=23.7461,90.3742",
      updatedAt: pastDate(500),
    })
  );

  // Out-of-range coordinates MUST fail
  await assertFails(
    ownerDb.collection("businesses").doc("biz_01").update({
      latitude: 120.0,
      longitude: 90.3742,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    ownerDb.collection("businesses").doc("biz_01").update({
      latitude: 23.7461,
      longitude: -200.0,
      updatedAt: pastDate(300),
    })
  );

  // Customer CAN discover verified, non-suspended businesses via filtered query
  await assertSucceeds(
    customerDb
      .collection("businesses")
      .where("verificationStatus", "==", "VERIFIED")
      .where("suspended", "==", false)
      .get()
  );

  // Customer CANNOT run unfiltered list on businesses
  await assertFails(customerDb.collection("businesses").get());
});

// =============================================================================
// 4. OWNER SERVICES, COUNTERS, MEMBERSHIPS & STAFF INVITATIONS
// =============================================================================
test("Owner can manage services, counters, memberships, and invitations; attacker blocked", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc("biz_01").set({
      ownerId: OWNER_UID,
      name: "City Health Lab",
      category: "DIAGNOSTIC_CENTRE",
      address: "45 Main St",
      city: "Kolkata",
      timezone: "Asia/Kolkata",
      openingHoursSummary: "08:00 - 18:00",
      schedulingPolicy: "COUNTER_SPECIFIC",
      verificationStatus: "VERIFIED",
      suspended: false,
      acceptingTokens: true,
      maxActiveTokensPerCustomer: 2,
      noShowGraceMinutes: 10,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Owner creates service
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_01").collection("services").doc("svc_blood").set({
      businessId: "biz_01",
      ownerId: OWNER_UID,
      name: "Blood Sample Collection",
      tokenPrefix: "B",
      estimatedDurationMinutes: 10,
      maxDailyTokens: 200,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Attacker cannot create service for another owner's business
  await assertFails(
    attackerDb.collection("businesses").doc("biz_01").collection("services").doc("svc_fake").set({
      businessId: "biz_01",
      ownerId: ATTACKER_UID,
      name: "Fake Service",
      tokenPrefix: "X",
      estimatedDurationMinutes: 5,
      maxDailyTokens: 100,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Customer can list active services with matching filter
  await assertSucceeds(
    customerDb
      .collection("businesses")
      .doc("biz_01")
      .collection("services")
      .where("active", "==", true)
      .get()
  );

  // Owner creates counter
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_01").collection("counters").doc("ctr_1").set({
      businessId: "biz_01",
      ownerId: OWNER_UID,
      name: "Counter 1",
      counterNumber: 1,
      serviceIds: ["svc_blood"],
      status: "AVAILABLE",
      publicVisible: true,
      servedTodayCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner registers own BUSINESS_OWNER membership & sends staff invitation
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_01").collection("memberships").doc(OWNER_UID).set({
      businessId: "biz_01",
      businessName: "City Health Lab",
      businessOwnerId: OWNER_UID,
      userId: OWNER_UID,
      role: "BUSINESS_OWNER",
      canPauseQueue: true,
      canTransferToken: true,
      canAddWalkIn: true,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerDb.collection("staffInvitations").doc("inv_01").set({
      businessId: "biz_01",
      businessName: "City Health Lab",
      invitedByUid: OWNER_UID,
      inviteeEmail: "staff@example.com",
      canPauseQueue: true,
      canTransferToken: false,
      canAddWalkIn: true,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

// =============================================================================
// 5. AUTHORITATIVE QUEUE ENGINE PROTECTION (CLIENTS CANNOT MINT TOKENS OR SEQUENCES)
// =============================================================================
test("Clients cannot allocate token numbers, alter queue sequence, or forge bookings", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_01").set({
      ownerId: OWNER_UID,
      name: "Metro Bank Branch",
      category: "BANK",
      address: "100 Park Street",
      city: "Kolkata",
      timezone: "Asia/Kolkata",
      openingHoursSummary: "10:00 - 16:00",
      schedulingPolicy: "SHARED_QUEUE",
      verificationStatus: "VERIFIED",
      suspended: false,
      acceptingTokens: true,
      maxActiveTokensPerCustomer: 1,
      noShowGraceMinutes: 5,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("queues").doc("biz_01_svc1_2026-12-06").set({
      businessId: "biz_01",
      ownerId: OWNER_UID,
      serviceId: "svc1",
      serviceName: "Cash Counter",
      dateKey: "2026-12-06",
      timezone: "Asia/Kolkata",
      tokenPrefix: "C",
      status: "OPEN",
      publicVisible: true,
      currentSequence: 4,
      currentServingNumber: 2,
      waitingCount: 2,
      servedCount: 1,
      cancelledCount: 0,
      noShowCount: 0,
      rollingAvgServiceSeconds: 240,
      completedSamplesCount: 1,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("bookings").doc("bkg_alice_01").set({
      customerId: CUSTOMER_UID,
      businessId: "biz_01",
      businessOwnerId: OWNER_UID,
      businessName: "Metro Bank Branch",
      serviceId: "svc1",
      serviceName: "Cash Counter",
      queueId: "biz_01_svc1_2026-12-06",
      tokenId: "tok_004",
      displayToken: "C-004",
      sequenceNumber: 4,
      status: "WAITING",
      qrTokenReference: "QL-REF-99182736",
      dateKey: "2026-12-06",
      idempotencyKey: "idem_001",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();

  // Owner CAN pause queue status
  await assertSucceeds(
    ownerDb.collection("queues").doc("biz_01_svc1_2026-12-06").update({
      status: "PAUSED",
      updatedAt: pastDate(1000),
    })
  );

  // Owner CANNOT mutate authoritative currentSequence directly
  await assertFails(
    ownerDb.collection("queues").doc("biz_01_svc1_2026-12-06").update({
      currentSequence: 99,
      updatedAt: pastDate(500),
    })
  );

  // Customer CANNOT mint a token directly into queues/{queueId}/tokens
  await assertFails(
    customerDb
      .collection("queues")
      .doc("biz_01_svc1_2026-12-06")
      .collection("tokens")
      .doc("tok_fake")
      .set({
        queueId: "biz_01_svc1_2026-12-06",
        businessId: "biz_01",
        ownerId: OWNER_UID,
        serviceId: "svc1",
        customerId: CUSTOMER_UID,
        bookingId: "bkg_fake",
        sequenceNumber: 1,
        displayToken: "C-001",
        status: "WAITING",
        walkIn: false,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );

  // Customer CAN read own bookings via filtered query, NOT unfiltered or attacker's
  await assertSucceeds(
    customerDb.collection("bookings").where("customerId", "==", CUSTOMER_UID).get()
  );
  await assertFails(customerDb.collection("bookings").get());
  await assertFails(attackerDb.collection("bookings").doc("bkg_alice_01").get());
});

// =============================================================================
// 6. NOTIFICATIONS, FAVORITES & ABUSE REPORTS
// =============================================================================
test("Customer can manage favorites, mark own notifications read, and submit abuse reports", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_01").set({
      ownerId: OWNER_UID,
      name: "Green Salon",
      category: "SALON",
      address: "5 Lake Road",
      city: "Dhaka",
      timezone: "Asia/Dhaka",
      openingHoursSummary: "10:00 - 21:00",
      schedulingPolicy: "SHARED_QUEUE",
      verificationStatus: "VERIFIED",
      suspended: false,
      acceptingTokens: true,
      maxActiveTokensPerCustomer: 1,
      noShowGraceMinutes: 10,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("notifications").doc("notif_01").set({
      userId: CUSTOMER_UID,
      type: "TOKEN_CALLED",
      title: "Token Called",
      body: "Your token A-012 has been called to Counter 2.",
      read: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();

  // Favorites subcollection
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("favorites").doc("biz_01").set({
      businessId: "biz_01",
      businessName: "Green Salon",
      category: "SALON",
      city: "Dhaka",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("favorites").get()
  );
  await assertFails(
    attackerDb.collection("users").doc(CUSTOMER_UID).collection("favorites").get()
  );

  // Notifications: customer marks read, cannot create fake notifications
  await assertSucceeds(
    customerDb.collection("notifications").where("userId", "==", CUSTOMER_UID).get()
  );
  await assertSucceeds(
    customerDb.collection("notifications").doc("notif_01").update({
      read: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    customerDb.collection("notifications").doc("notif_fake").set({
      userId: CUSTOMER_UID,
      type: "TOKEN_CALLED",
      title: "Fake",
      body: "Fake",
      read: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Abuse report: customer creates OPEN report, cannot self-resolve
  await assertSucceeds(
    customerDb.collection("reports").doc("rep_01").set({
      reporterId: CUSTOMER_UID,
      targetType: "BUSINESS",
      targetId: "biz_01",
      reason: "Misleading hours",
      details: "Listed open but physically closed",
      status: "OPEN",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    customerDb.collection("reports").doc("rep_01").update({
      status: "RESOLVED",
      updatedAt: pastDate(500),
    })
  );
});

// =============================================================================
// 7. UNIVERSAL BUSINESS FEATURES, STAFF ROSTER & ATOMIC SLOT BOOKING ISOLATION
// =============================================================================
test("Owner manages dynamic features, staffProfiles, and slotBookings with strict tenant isolation", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_hotel").set({
      ownerId: OWNER_UID,
      name: "Riverview Guest House",
      category: "HOTEL",
      address: "10 River Road",
      city: "Kolkata",
      timezone: "Asia/Kolkata",
      openingHoursSummary: "00:00 - 23:59",
      workingDays: ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"],
      openTime: "08:00",
      closeTime: "22:00",
      slotDurationMinutes: 60,
      capacityPerSlot: 5,
      temporarilyClosed: false,
      holidays: [],
      enabledFeatures: ["CATALOG", "BOOKING", "PAYMENTS", "INVENTORY", "REVIEWS"],
      customFeatures: ["Airport Pickup"],
      currencyCode: "INR",
      schedulingPolicy: "SHARED_QUEUE",
      verificationStatus: "VERIFIED",
      suspended: false,
      acceptingTokens: true,
      maxActiveTokensPerCustomer: 2,
      noShowGraceMinutes: 15,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();

  // Owner updates dynamic features, holidays & temporary closure
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_hotel").update({
      enabledFeatures: ["CATALOG", "BOOKING", "STAFF", "PAYMENTS", "REVIEWS"],
      holidays: ["2026-12-25"],
      temporarilyClosed: true,
      updatedAt: pastDate(1000),
    })
  );

  // Owner creates catalog item with price & stock
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_hotel").collection("services").doc("room_deluxe").set({
      businessId: "biz_hotel",
      ownerId: OWNER_UID,
      name: "Deluxe AC Room",
      tokenPrefix: "R",
      estimatedDurationMinutes: 60,
      maxDailyTokens: 20,
      active: true,
      itemType: "ROOM",
      price: 2500,
      offerPrice: 2100,
      available: true,
      stockQuantity: 4,
      capacity: 2,
      unitLabel: "per night",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner creates staffProfile; attacker blocked
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_hotel").collection("staffProfiles").doc("stf_1").set({
      businessId: "biz_hotel",
      ownerId: OWNER_UID,
      name: "Arjun Sen",
      roleTitle: "Front Desk Manager",
      available: true,
      workingDays: ["MON", "TUE", "WED", "THU", "FRI"],
      shiftStart: "09:00",
      shiftEnd: "18:00",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    attackerDb.collection("businesses").doc("biz_hotel").collection("staffProfiles").doc("stf_fake").set({
      businessId: "biz_hotel",
      ownerId: ATTACKER_UID,
      name: "Attacker",
      roleTitle: "Fake",
      available: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Customer creates atomic slotLock & slotBooking
  await assertSucceeds(
    customerDb.collection("businesses").doc("biz_hotel").collection("slotLocks").doc("2026-12-10_600_general").set({
      businessId: "biz_hotel",
      dateKey: "2026-12-10",
      startMinute: 600,
      resourceKey: "general",
      bookedCount: 1,
      maxCapacity: 2,
      updatedAt: pastDate(500),
    })
  );

  // Over-capacity lock write MUST fail
  await assertFails(
    customerDb.collection("businesses").doc("biz_hotel").collection("slotLocks").doc("2026-12-10_600_general").update({
      bookedCount: 3,
      updatedAt: pastDate(400),
    })
  );

  await assertSucceeds(
    customerDb.collection("businesses").doc("biz_hotel").collection("slotBookings").doc("sb_01").set({
      businessId: "biz_hotel",
      businessOwnerId: OWNER_UID,
      businessName: "Riverview Guest House",
      businessCategory: "HOTEL",
      customerId: CUSTOMER_UID,
      customerName: "Alice Rahman",
      serviceId: "room_deluxe",
      serviceName: "Deluxe AC Room",
      bookingType: "ROOM_BOOKING",
      dateKey: "2026-12-10",
      checkOutDateKey: "2026-12-11",
      startMinute: 600,
      endMinute: 660,
      quantity: 1,
      totalPrice: 2100,
      paymentStatus: "PAY_AT_VENUE",
      deliveryMode: "IN_STORE",
      status: "CONFIRMED",
      lockKeys: ["2026-12-10_600_general"],
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Tenant isolation: another user CANNOT read Alice's booking
  await assertFails(
    attackerDb.collection("businesses").doc("biz_hotel").collection("slotBookings").doc("sb_01").get()
  );

  // Customer CAN cancel own booking; Owner CAN mark checked in / completed
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_hotel").collection("slotBookings").doc("sb_01").update({
      status: "CHECKED_IN",
      updatedAt: pastDate(300),
    })
  );
});

// =============================================================================
// 11. FIRESTORE INLINE PHOTOS (SHOP COVER, GALLERY & SERVICE ITEM PHOTOS)
// =============================================================================
test("Owner can store compressed shop and service photos in Firestore; oversized or unauthorized photo writes fail", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "owner@cafe.example",
    email_verified: true,
  }).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();
  const ts = pastDate(3000);
  const sampleBase64 = "a".repeat(2048);

  // Create restaurant with cover photo + 2 gallery photos
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_cafe").set({
      ownerId: OWNER_UID,
      name: "Bengal Spice Kitchen",
      category: "RESTAURANT",
      description: "Authentic Bengali & Mughlai dishes",
      address: "18 Park Street",
      city: "Kolkata",
      timezone: "Asia/Kolkata",
      openingHoursSummary: "10:00 - 23:00",
      coverImageBase64: sampleBase64,
      galleryImagesBase64: [sampleBase64, sampleBase64],
      schedulingPolicy: "SHARED_QUEUE",
      verificationStatus: "PENDING_VERIFICATION",
      suspended: false,
      acceptingTokens: false,
      maxActiveTokensPerCustomer: 2,
      noShowGraceMinutes: 10,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates shop photos cleanly
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_cafe").update({
      coverImageBase64: "b".repeat(4096),
      galleryImagesBase64: [sampleBase64, sampleBase64, sampleBase64],
      updatedAt: pastDate(1500),
    })
  );

  // More than 3 gallery photos MUST fail
  await assertFails(
    ownerDb.collection("businesses").doc("biz_cafe").update({
      galleryImagesBase64: [sampleBase64, sampleBase64, sampleBase64, sampleBase64],
      updatedAt: pastDate(1200),
    })
  );

  // Oversized cover photo (> 180,000 chars) MUST fail
  await assertFails(
    ownerDb.collection("businesses").doc("biz_cafe").update({
      coverImageBase64: "x".repeat(180001),
      updatedAt: pastDate(1100),
    })
  );

  // Attacker cannot tamper with shop photos
  await assertFails(
    attackerDb.collection("businesses").doc("biz_cafe").update({
      coverImageBase64: sampleBase64,
      updatedAt: pastDate(1000),
    })
  );

  // Owner creates dish with photo + description
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_cafe").collection("services").doc("dish_biryani").set({
      businessId: "biz_cafe",
      ownerId: OWNER_UID,
      name: "Mutton Biryani",
      description: "Slow-cooked aromatic basmati rice with tender mutton and aloo.",
      tokenPrefix: "M",
      estimatedDurationMinutes: 20,
      maxDailyTokens: 200,
      active: true,
      itemType: "MENU_ITEM",
      price: 280,
      available: true,
      imageBase64: sampleBase64,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates dish photo
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_cafe").collection("services").doc("dish_biryani").update({
      imageBase64: "c".repeat(4096),
      updatedAt: pastDate(800),
    })
  );

  // Oversized service photo (> 180,000 chars) MUST fail
  await assertFails(
    ownerDb.collection("businesses").doc("biz_cafe").collection("services").doc("dish_biryani").update({
      imageBase64: "y".repeat(180001),
      updatedAt: pastDate(700),
    })
  );
});


