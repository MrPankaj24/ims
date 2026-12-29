// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

internal data class SipSmsRetryDecision(
    val shouldRetry: Boolean,
    val delayMs: Long = 0L,
)

/**
 * Schedules a single bounded retry when a carrier rejects an outgoing SIP
 * MESSAGE with a transient 408/500/503 and a valid Retry-After header, instead
 * of immediately triggering the 30-minute IMS SMS fallback cooldown.
 */
internal object SipSmsRetryPolicy {
    private val RETRYABLE_STATUS_CODES = setOf(408, 500, 503)
    const val MIN_RETRY_AFTER_MS = 1_000L
    const val MAX_RETRY_AFTER_MS = 15_000L

    fun decide(response: SipResponse, attempt: Int): SipSmsRetryDecision {
        if (attempt > 0 || response.statusCode !in RETRYABLE_STATUS_CODES) {
            return SipSmsRetryDecision(shouldRetry = false)
        }
        val retryAfterMs = SipRegistrationFailurePolicy.retryAfterMs(response)
            ?.takeIf { it in MIN_RETRY_AFTER_MS..MAX_RETRY_AFTER_MS }
            ?: return SipSmsRetryDecision(shouldRetry = false)
        return SipSmsRetryDecision(shouldRetry = true, delayMs = retryAfterMs)
    }
}
