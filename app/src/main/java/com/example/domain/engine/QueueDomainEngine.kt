package com.example.domain.engine

import com.example.domain.model.Business
import com.example.domain.model.QueueStatus
import com.example.domain.model.TokenStatus
import com.example.domain.model.VerificationStatus
import kotlin.math.ceil
import kotlin.math.max

/**
 * Authoritative client-side mirror of the backend Token State Machine.
 * All production transitions are re-validated in Firebase Cloud Functions.
 */
object TokenStateMachine {
    private val legalTransitions: Map<TokenStatus, Set<TokenStatus>> = mapOf(
        TokenStatus.WAITING to setOf(
            TokenStatus.CALLED,
            TokenStatus.CANCELLED,
            TokenStatus.TRANSFERRED
        ),
        TokenStatus.CALLED to setOf(
            TokenStatus.CHECKED_IN,
            TokenStatus.SERVING,
            TokenStatus.SKIPPED,
            TokenStatus.NO_SHOW,
            TokenStatus.CANCELLED,
            TokenStatus.TRANSFERRED
        ),
        TokenStatus.CHECKED_IN to setOf(
            TokenStatus.SERVING,
            TokenStatus.CANCELLED,
            TokenStatus.TRANSFERRED
        ),
        TokenStatus.SERVING to setOf(
            TokenStatus.SERVED,
            TokenStatus.TRANSFERRED
        ),
        TokenStatus.SKIPPED to setOf(
            TokenStatus.CALLED, // Recall permitted by authorized staff
            TokenStatus.NO_SHOW,
            TokenStatus.CANCELLED
        ),
        TokenStatus.TRANSFERRED to setOf(
            TokenStatus.WAITING,
            TokenStatus.CALLED,
            TokenStatus.CANCELLED
        ),
        // Terminal states: immutable once reached
        TokenStatus.SERVED to emptySet(),
        TokenStatus.CANCELLED to emptySet(),
        TokenStatus.NO_SHOW to emptySet()
    )

    fun canTransition(from: TokenStatus, to: TokenStatus): Boolean =
        legalTransitions[from]?.contains(to) == true

    fun isTerminal(status: TokenStatus): Boolean =
        legalTransitions[status].isNullOrEmpty()

    fun canRecall(status: TokenStatus): Boolean =
        status == TokenStatus.SKIPPED

    fun canCustomerCancel(status: TokenStatus): Boolean =
        status == TokenStatus.WAITING || status == TokenStatus.CALLED || status == TokenStatus.CHECKED_IN
}

data class WaitTimeEstimate(
    val approximateMinutes: Int,
    val tokensAhead: Int,
    val activeCounters: Int,
    val usesHistoricalAverage: Boolean,
    val basisLabel: String
)

/**
 * Computes approximate waiting time from real persisted metrics only.
 * Never fabricates historical averages; clearly identifies fallback to configured duration.
 */
object EtaCalculator {
    const val MIN_HISTORICAL_SAMPLES = 3

    fun estimate(
        tokensAhead: Int,
        availableCounters: Int,
        configuredDurationMinutes: Int,
        rollingAvgServiceSeconds: Long,
        completedSamplesCount: Long
    ): WaitTimeEstimate {
        val safeAhead = max(0, tokensAhead)
        val safeCounters = max(1, availableCounters)
        val safeDefaultSec = max(60, configuredDurationMinutes * 60)

        val useHistorical = completedSamplesCount >= MIN_HISTORICAL_SAMPLES && rollingAvgServiceSeconds > 0L
        val effectiveServiceSeconds = if (useHistorical) rollingAvgServiceSeconds.toDouble() else safeDefaultSec.toDouble()

        val estimatedMinutes = if (safeAhead == 0) {
            0
        } else {
            val totalSeconds = (safeAhead.toDouble() * effectiveServiceSeconds) / safeCounters.toDouble()
            max(1, ceil(totalSeconds / 60.0).toInt())
        }

        val basisLabel = if (useHistorical) {
            "Approximate (~${(rollingAvgServiceSeconds / 60).coerceAtLeast(1)} min/person recent avg)"
        } else {
            "Approximate (based on configured $configuredDurationMinutes min/person)"
        }

        return WaitTimeEstimate(
            approximateMinutes = estimatedMinutes,
            tokensAhead = safeAhead,
            activeCounters = safeCounters,
            usesHistoricalAverage = useHistorical,
            basisLabel = basisLabel
        )
    }
}

sealed interface EligibilityResult {
    data object Eligible : EligibilityResult
    data class Ineligible(val reasonCode: String, val message: String) : EligibilityResult
}

object BookingEligibilityValidator {
    fun evaluate(
        business: Business,
        queueStatus: QueueStatus,
        activeCustomerTokensAtBusiness: Int,
        currentQueueSequence: Long,
        maxDailyTokens: Long,
        isOnline: Boolean
    ): EligibilityResult {
        if (!isOnline) {
            return EligibilityResult.Ineligible(
                "OFFLINE",
                "Internet connection is required to obtain a live queue token."
            )
        }
        if (business.suspended) {
            return EligibilityResult.Ineligible(
                "BUSINESS_SUSPENDED",
                "This business is currently suspended and cannot issue tokens."
            )
        }
        if (business.verificationEnum() != VerificationStatus.VERIFIED) {
            return EligibilityResult.Ineligible(
                "BUSINESS_UNVERIFIED",
                "This business is pending verification and cannot accept public bookings yet."
            )
        }
        if (!business.acceptingTokens) {
            return EligibilityResult.Ineligible(
                "NOT_ACCEPTING_TOKENS",
                "This business is not accepting digital tokens right now."
            )
        }
        if (queueStatus == QueueStatus.CLOSED) {
            return EligibilityResult.Ineligible(
                "QUEUE_CLOSED",
                "This queue is currently closed."
            )
        }
        if (queueStatus == QueueStatus.PAUSED) {
            return EligibilityResult.Ineligible(
                "QUEUE_PAUSED",
                "This queue is temporarily paused by staff."
            )
        }
        if (currentQueueSequence >= maxDailyTokens) {
            return EligibilityResult.Ineligible(
                "QUEUE_FULL",
                "Daily token capacity has been reached for this service."
            )
        }
        if (activeCustomerTokensAtBusiness >= business.maxActiveTokensPerCustomer) {
            return EligibilityResult.Ineligible(
                "DUPLICATE_BOOKING",
                "You already hold the maximum allowed active token(s) for this business."
            )
        }
        return EligibilityResult.Eligible
    }

    fun isNoShowGraceExpired(
        calledAtEpochMillis: Long,
        nowEpochMillis: Long,
        graceMinutes: Long
    ): Boolean {
        if (calledAtEpochMillis <= 0L) return false
        val elapsedMillis = nowEpochMillis - calledAtEpochMillis
        return elapsedMillis >= graceMinutes * 60_000L
    }
}
