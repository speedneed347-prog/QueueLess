import * as crypto from "node:crypto";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { assertValidTokenTransition, TokenStatus } from "../queue/stateMachine";

const NAMED_DATABASE_ID =
  process.env.QUEUELESS_FIRESTORE_DB_ID ||
  "ai-studio-android-queueles-7a39bed7-9a47-4919-a318-917347775239";

function db() {
  return getFirestore(NAMED_DATABASE_ID);
}

interface CreateTokenRequest {
  businessId: string;
  serviceId: string;
  dateKey: string;
  idempotencyKey: string;
  walkIn?: boolean;
  walkInGuestLabel?: string;
}

/**
 * Authoritative Transactional Queue Engine (Section 7):
 * 1. Validate authenticated user
 * 2. Validate business and service
 * 3. Validate operating status & queue status
 * 4. Validate booking eligibility & walk-in staff authorization
 * 5. Check idempotency key (retry-safe)
 * 6. Atomically allocate next sequence in Firestore transaction
 * 7. Create token, booking, immutable queueEvent, and notification
 */
export const createToken = onCall<CreateTokenRequest>({ enforceAppCheck: false }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }

  const uid = request.auth.uid;
  const { businessId, serviceId, dateKey, idempotencyKey, walkIn = false } = request.data || {};
  if (!businessId || !serviceId || !dateKey || !idempotencyKey) {
    throw new HttpsError("invalid-argument", "Missing required booking parameters.");
  }

  const firestore = db();
  const idempotencyRef = firestore.collection("idempotencyKeys").doc(`${uid}_${idempotencyKey}`);
  const businessRef = firestore.collection("businesses").doc(businessId);
  const serviceRef = businessRef.collection("services").doc(serviceId);
  const queueId = `${businessId}_${serviceId}_${dateKey}`;
  const queueRef = firestore.collection("queues").doc(queueId);

  return firestore.runTransaction(async (tx) => {
    // 1. Idempotency check (retry-safe)
    const existingIdem = await tx.get(idempotencyRef);
    if (existingIdem.exists) {
      return existingIdem.data()?.result;
    }

    // 2. Validate business & service
    const [bizSnap, svcSnap, queueSnap] = await Promise.all([
      tx.get(businessRef),
      tx.get(serviceRef),
      tx.get(queueRef),
    ]);

    if (!bizSnap.exists) throw new HttpsError("not-found", "Business not found.");
    const biz = bizSnap.data()!;
    if (biz.suspended === true) {
      throw new HttpsError("failed-precondition", "Business is suspended.");
    }
    if (biz.verificationStatus !== "VERIFIED") {
      throw new HttpsError("failed-precondition", "Business is not verified.");
    }
    if (biz.acceptingTokens !== true) {
      throw new HttpsError("failed-precondition", "Business is not accepting tokens.");
    }

    if (!svcSnap.exists || svcSnap.data()?.active !== true) {
      throw new HttpsError("not-found", "Service is unavailable.");
    }
    const svc = svcSnap.data()!;

    // 3. Walk-in staff authorization check
    if (walkIn) {
      const memberSnap = await tx.get(businessRef.collection("memberships").doc(uid));
      if (
        !memberSnap.exists ||
        memberSnap.data()?.active !== true ||
        memberSnap.data()?.canAddWalkIn !== true
      ) {
        throw new HttpsError("permission-denied", "Staff walk-in permission required.");
      }
    }

    // 4. Validate queue state
    if (!queueSnap.exists) {
      throw new HttpsError("failed-precondition", "Queue has not been opened for this date.");
    }
    const queue = queueSnap.data()!;
    if (queue.status !== "OPEN") {
      throw new HttpsError("failed-precondition", `Queue is currently ${queue.status}.`);
    }

    const currentSequence = Number(queue.currentSequence || 0);
    if (currentSequence >= Number(svc.maxDailyTokens || 200)) {
      throw new HttpsError("resource-exhausted", "Daily token limit reached.");
    }

    // 5. Duplicate active booking prevention for online customers
    if (!walkIn) {
      const existingBookings = await tx.get(
        firestore
          .collection("bookings")
          .where("customerId", "==", uid)
          .where("businessId", "==", businessId)
          .where("dateKey", "==", dateKey)
      );
      const activeCount = existingBookings.docs.filter((d) =>
        ["WAITING", "CALLED", "CHECKED_IN", "SERVING"].includes(d.data().status)
      ).length;
      if (activeCount >= Number(biz.maxActiveTokensPerCustomer || 1)) {
        throw new HttpsError("already-exists", "Maximum active bookings reached for this business.");
      }
    }

    // 6. Atomic sequence allocation
    const nextSequence = currentSequence + 1;
    const prefix = String(svc.tokenPrefix || "A");
    const displayToken = `${prefix}-${String(nextSequence).padStart(3, "0")}`;
    const tokenId = `tok_${String(nextSequence).padStart(5, "0")}`;
    const bookingId = `bkg_${crypto.randomBytes(10).toString("hex")}`;
    const qrTokenReference = `QL-${crypto.randomBytes(8).toString("hex").toUpperCase()}`;
    const qrVerificationHash = crypto.createHash("sha256").update(qrTokenReference).digest("hex");

    const now = FieldValue.serverTimestamp();
    const tokenRef = queueRef.collection("tokens").doc(tokenId);
    const bookingRef = firestore.collection("bookings").doc(bookingId);
    const eventRef = firestore.collection("queueEvents").doc();
    const notifRef = firestore.collection("notifications").doc();

    tx.update(queueRef, {
      currentSequence: nextSequence,
      waitingCount: FieldValue.increment(1),
      updatedAt: now,
    });

    tx.set(tokenRef, {
      queueId,
      businessId,
      ownerId: biz.ownerId,
      serviceId,
      customerId: uid,
      bookingId,
      sequenceNumber: nextSequence,
      displayToken,
      status: "WAITING",
      walkIn,
      qrVerificationHash,
      createdAt: now,
      updatedAt: now,
    });

    tx.set(bookingRef, {
      customerId: uid,
      businessId,
      businessOwnerId: biz.ownerId,
      businessName: biz.name,
      serviceId,
      serviceName: svc.name,
      queueId,
      tokenId,
      displayToken,
      sequenceNumber: nextSequence,
      status: "WAITING",
      qrTokenReference,
      dateKey,
      idempotencyKey,
      createdAt: now,
      updatedAt: now,
    });

    tx.set(eventRef, {
      queueId,
      businessId,
      businessOwnerId: biz.ownerId,
      tokenId,
      actorUid: uid,
      toStatus: "WAITING",
      createdAt: now,
    });

    if (!walkIn) {
      tx.set(notifRef, {
        userId: uid,
        type: "BOOKING_CONFIRMED",
        title: `Token ${displayToken} Confirmed`,
        body: `Your free token ${displayToken} for ${svc.name} at ${biz.name} is active.`,
        relatedBookingId: bookingId,
        read: false,
        createdAt: now,
        updatedAt: now,
      });
    }

    const result = { bookingId, tokenId, displayToken, sequenceNumber: nextSequence, qrTokenReference };
    tx.set(idempotencyRef, { result, createdAt: now });
    return result;
  });
});

interface TransitionTokenRequest {
  queueId: string;
  tokenId: string;
  targetStatus: TokenStatus;
  counterId?: string;
}

export const transitionTokenStatus = onCall<TransitionTokenRequest>(async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Authentication required.");
  const uid = request.auth.uid;
  const { queueId, tokenId, targetStatus, counterId } = request.data || {};
  if (!queueId || !tokenId || !targetStatus) {
    throw new HttpsError("invalid-argument", "Missing queueId, tokenId, or targetStatus.");
  }

  const firestore = db();
  const queueRef = firestore.collection("queues").doc(queueId);
  const tokenRef = queueRef.collection("tokens").doc(tokenId);

  return firestore.runTransaction(async (tx) => {
    const tokenSnap = await tx.get(tokenRef);
    if (!tokenSnap.exists) throw new HttpsError("not-found", "Token not found.");
    const token = tokenSnap.data()!;

    const isCustomerCancel = targetStatus === "CANCELLED" && token.customerId === uid;
    if (!isCustomerCancel) {
      const memberSnap = await tx.get(
        firestore.collection("businesses").doc(token.businessId).collection("memberships").doc(uid)
      );
      if (!memberSnap.exists || memberSnap.data()?.active !== true) {
        throw new HttpsError("permission-denied", "Authorized business staff membership required.");
      }
    }

    const currentStatus = token.status as TokenStatus;
    try {
      assertValidTokenTransition(currentStatus, targetStatus);
    } catch (err) {
      throw new HttpsError("failed-precondition", (err as Error).message);
    }

    const now = FieldValue.serverTimestamp();
    const tokenUpdates: Record<string, unknown> = { status: targetStatus, updatedAt: now };
    if (counterId) tokenUpdates.assignedCounterId = counterId;

    tx.update(tokenRef, tokenUpdates);
    tx.update(firestore.collection("bookings").doc(token.bookingId), {
      status: targetStatus,
      updatedAt: now,
    });

    const queueUpdates: Record<string, unknown> = { updatedAt: now };
    if (targetStatus === "SERVING") {
      queueUpdates.currentServingNumber = token.sequenceNumber;
    } else if (targetStatus === "SERVED") {
      queueUpdates.servedCount = FieldValue.increment(1);
      queueUpdates.waitingCount = FieldValue.increment(-1);
    } else if (targetStatus === "CANCELLED") {
      queueUpdates.cancelledCount = FieldValue.increment(1);
      queueUpdates.waitingCount = FieldValue.increment(-1);
    } else if (targetStatus === "NO_SHOW") {
      queueUpdates.noShowCount = FieldValue.increment(1);
      queueUpdates.waitingCount = FieldValue.increment(-1);
    }
    tx.update(queueRef, queueUpdates);

    tx.set(firestore.collection("queueEvents").doc(), {
      queueId,
      businessId: token.businessId,
      businessOwnerId: token.ownerId,
      tokenId,
      actorUid: uid,
      fromStatus: currentStatus,
      toStatus: targetStatus,
      createdAt: now,
    });

    return { ok: true, fromStatus: currentStatus, toStatus: targetStatus };
  });
});
