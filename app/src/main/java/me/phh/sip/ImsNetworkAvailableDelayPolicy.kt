// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

/**
 * Pure policy helpers for reducing brief IMS registration drops during network
 * bring-up and transient loss/replacement handoffs.
 */
internal object ImsNetworkAvailableDelayPolicy {
    const val READY_LINK_SETTLE_DELAY_MS = 300L
    const val WAITING_FOR_PCSCF_DELAY_MS = 1_500L
    const val INITIAL_INCOMPLETE_LINK_DELAY_MS = 2_500L
    const val SWITCH_INCOMPLETE_LINK_DELAY_MS = 2_000L
    const val NETWORK_LOSS_DEREGISTRATION_GRACE_MS = 1_500L

    fun settleDelayMs(
        hasLocalAddress: Boolean,
        hasPcscf: Boolean,
        isInitialAttach: Boolean,
    ): Long = when {
        hasLocalAddress && hasPcscf -> READY_LINK_SETTLE_DELAY_MS
        hasLocalAddress -> WAITING_FOR_PCSCF_DELAY_MS
        isInitialAttach -> INITIAL_INCOMPLETE_LINK_DELAY_MS
        else -> SWITCH_INCOMPLETE_LINK_DELAY_MS
    }

    fun shouldSuppressFrameworkDeregistrationOnNetworkLoss(
        wasImsReady: Boolean,
        hasActiveOrPendingCall: Boolean,
        hasOutgoingCallSetupFailure: Boolean,
    ): Boolean = wasImsReady && !hasActiveOrPendingCall && !hasOutgoingCallSetupFailure
}
