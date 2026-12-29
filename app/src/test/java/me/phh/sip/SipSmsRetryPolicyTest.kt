// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SipSmsRetryPolicyTest {
    private fun response(status: Int, retryAfter: String? = null): SipResponse {
        val headers = buildMap<String, List<String>> {
            put("via", listOf("SIP/2.0/TCP 192.0.2.1:5060;branch=z9hG4bK1"))
            put("call-id", listOf("sms-test-call"))
            put("cseq", listOf("1 MESSAGE"))
            if (retryAfter != null) {
                put("retry-after", listOf(retryAfter))
            }
        }
        return SipResponse(status, "Status", headers, ByteArray(0))
    }

    @Test
    fun retriesOnceWhenTransientFailureIncludesBoundedRetryAfter() {
        val decision = SipSmsRetryPolicy.decide(response(503, "3"), attempt = 0)
        assertTrue(decision.shouldRetry)
        assertEquals(3_000L, decision.delayMs)
    }

    @Test
    fun doesNotRetryTwiceOrWithoutBoundedRetryAfter() {
        assertFalse(SipSmsRetryPolicy.decide(response(503, "3"), attempt = 1).shouldRetry)
        assertFalse(SipSmsRetryPolicy.decide(response(503), attempt = 0).shouldRetry)
        assertFalse(SipSmsRetryPolicy.decide(response(503, "0"), attempt = 0).shouldRetry)
        assertFalse(SipSmsRetryPolicy.decide(response(503, "60"), attempt = 0).shouldRetry)
        assertFalse(SipSmsRetryPolicy.decide(response(403, "3"), attempt = 0).shouldRetry)
    }
}
