// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImsNetworkAvailableDelayPolicyTest {
    @Test
    fun usesMinimalSettleDelayWhenLocalAddressAndPcscfAreAlreadyPresent() {
        assertEquals(
            ImsNetworkAvailableDelayPolicy.READY_LINK_SETTLE_DELAY_MS,
            ImsNetworkAvailableDelayPolicy.settleDelayMs(
                hasLocalAddress = true,
                hasPcscf = true,
                isInitialAttach = true,
            ),
        )
        assertEquals(
            ImsNetworkAvailableDelayPolicy.READY_LINK_SETTLE_DELAY_MS,
            ImsNetworkAvailableDelayPolicy.settleDelayMs(
                hasLocalAddress = true,
                hasPcscf = true,
                isInitialAttach = false,
            ),
        )
    }

    @Test
    fun usesBoundedWaitWhenLinkPropertiesAreStillIncomplete() {
        assertEquals(
            ImsNetworkAvailableDelayPolicy.WAITING_FOR_PCSCF_DELAY_MS,
            ImsNetworkAvailableDelayPolicy.settleDelayMs(
                hasLocalAddress = true,
                hasPcscf = false,
                isInitialAttach = false,
            ),
        )
        assertEquals(
            ImsNetworkAvailableDelayPolicy.INITIAL_INCOMPLETE_LINK_DELAY_MS,
            ImsNetworkAvailableDelayPolicy.settleDelayMs(
                hasLocalAddress = false,
                hasPcscf = false,
                isInitialAttach = true,
            ),
        )
    }

    @Test
    fun suppressesTransientDeregistrationOnlyWithoutActiveOrFailedCall() {
        assertTrue(
            ImsNetworkAvailableDelayPolicy.shouldSuppressFrameworkDeregistrationOnNetworkLoss(
                wasImsReady = true,
                hasActiveOrPendingCall = false,
                hasOutgoingCallSetupFailure = false,
            ),
        )
        assertFalse(
            ImsNetworkAvailableDelayPolicy.shouldSuppressFrameworkDeregistrationOnNetworkLoss(
                wasImsReady = false,
                hasActiveOrPendingCall = false,
                hasOutgoingCallSetupFailure = false,
            ),
        )
        assertFalse(
            ImsNetworkAvailableDelayPolicy.shouldSuppressFrameworkDeregistrationOnNetworkLoss(
                wasImsReady = true,
                hasActiveOrPendingCall = true,
                hasOutgoingCallSetupFailure = false,
            ),
        )
        assertFalse(
            ImsNetworkAvailableDelayPolicy.shouldSuppressFrameworkDeregistrationOnNetworkLoss(
                wasImsReady = true,
                hasActiveOrPendingCall = false,
                hasOutgoingCallSetupFailure = true,
            ),
        )
    }
}
