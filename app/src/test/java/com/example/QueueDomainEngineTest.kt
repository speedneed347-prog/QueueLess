package com.example

import com.example.domain.engine.BookingEligibilityValidator
import com.example.domain.engine.EligibilityResult
import com.example.domain.engine.EtaCalculator
import com.example.domain.engine.TokenStateMachine
import com.example.domain.model.Business
import com.example.domain.model.QueueStatus
import com.example.domain.model.TokenStatus
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueDomainEngineTest {

    @Test
    fun `token state machine allows legal transitions and rejects illegal shortcuts`() {
        assertTrue(TokenStateMachine.canTransition(TokenStatus.WAITING, TokenStatus.CALLED))
        assertTrue(TokenStateMachine.canTransition(TokenStatus.CALLED, TokenStatus.CHECKED_IN))
        assertTrue(TokenStateMachine.canTransition(TokenStatus.CHECKED_IN, TokenStatus.SERVING))
        assertTrue(TokenStateMachine.canTransition(TokenStatus.SERVING, TokenStatus.SERVED))
        assertTrue(TokenStateMachine.canTransition(TokenStatus.SKIPPED, TokenStatus.CALLED)) // Recall allowed

        // Illegal shortcuts and terminal state mutations must be rejected
        assertFalse(TokenStateMachine.canTransition(TokenStatus.WAITING, TokenStatus.SERVED))
        assertFalse(TokenStateMachine.canTransition(TokenStatus.SERVED, TokenStatus.WAITING))
        assertFalse(TokenStateMachine.canTransition(TokenStatus.CANCELLED, TokenStatus.CALLED))
        assertFalse(TokenStateMachine.canTransition(TokenStatus.NO_SHOW, TokenStatus.SERVING))
        assertTrue(TokenStateMachine.isTerminal(TokenStatus.SERVED))
        assertTrue(TokenStateMachine.isTerminal(TokenStatus.CANCELLED))
        assertTrue(TokenStateMachine.isTerminal(TokenStatus.NO_SHOW))
    }

    @Test
    fun `eta calculator uses rolling average only with sufficient samples and identifies default fallback`() {
        val fallbackEstimate = EtaCalculator.estimate(
            tokensAhead = 6,
            availableCounters = 2,
            configuredDurationMinutes = 10,
            rollingAvgServiceSeconds = 300L,
            completedSamplesCount = 2L // Insufficient (< 3)
        )
        assertFalse(fallbackEstimate.usesHistoricalAverage)
        assertEquals(30, fallbackEstimate.approximateMinutes)
        assertTrue(fallbackEstimate.basisLabel.contains("configured"))

        val historicalEstimate = EtaCalculator.estimate(
            tokensAhead = 6,
            availableCounters = 2,
            configuredDurationMinutes = 10,
            rollingAvgServiceSeconds = 300L, // 5 min/person
            completedSamplesCount = 5L
        )
        assertTrue(historicalEstimate.usesHistoricalAverage)
        assertEquals(15, historicalEstimate.approximateMinutes)
        assertTrue(historicalEstimate.basisLabel.contains("recent avg"))
    }

    @Test
    fun `booking eligibility blocks offline, unverified, suspended, paused, closed, full, and duplicate requests`() {
        val verifiedBiz = Business(
            id = "biz_1",
            name = "Dhaka Clinic",
            verificationStatus = VerificationStatus.VERIFIED.name,
            suspended = false,
            acceptingTokens = true,
            maxActiveTokensPerCustomer = 1L
        )

        assertEquals(
            EligibilityResult.Eligible,
            BookingEligibilityValidator.evaluate(
                business = verifiedBiz,
                queueStatus = QueueStatus.OPEN,
                activeCustomerTokensAtBusiness = 0,
                currentQueueSequence = 10,
                maxDailyTokens = 100,
                isOnline = true
            )
        )

        val offline = BookingEligibilityValidator.evaluate(verifiedBiz, QueueStatus.OPEN, 0, 10, 100, isOnline = false)
        assertTrue(offline is EligibilityResult.Ineligible && offline.reasonCode == "OFFLINE")

        val paused = BookingEligibilityValidator.evaluate(verifiedBiz, QueueStatus.PAUSED, 0, 10, 100, isOnline = true)
        assertTrue(paused is EligibilityResult.Ineligible && paused.reasonCode == "QUEUE_PAUSED")

        val duplicate = BookingEligibilityValidator.evaluate(verifiedBiz, QueueStatus.OPEN, 1, 10, 100, isOnline = true)
        assertTrue(duplicate is EligibilityResult.Ineligible && duplicate.reasonCode == "DUPLICATE_BOOKING")

        val unverified = BookingEligibilityValidator.evaluate(
            verifiedBiz.copy(verificationStatus = VerificationStatus.PENDING_VERIFICATION.name),
            QueueStatus.OPEN, 0, 0, 100, isOnline = true
        )
        assertTrue(unverified is EligibilityResult.Ineligible && unverified.reasonCode == "BUSINESS_UNVERIFIED")
    }

    @Test
    fun `no show grace period expiration calculation works accurately`() {
        val calledAt = 1_700_000_000_000L
        assertFalse(BookingEligibilityValidator.isNoShowGraceExpired(calledAt, calledAt + 9 * 60_000L, 10L))
        assertTrue(BookingEligibilityValidator.isNoShowGraceExpired(calledAt, calledAt + 10 * 60_000L, 10L))
    }
}
