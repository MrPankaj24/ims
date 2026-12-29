// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

internal data class MainSipFlowRecoveryState(
    val controlTransportIsTcp: Boolean,
    val imsReady: Boolean,
    val ipsecResourcesOpen: Boolean,
    val inboundServerListening: Boolean,
    val networkUsable: Boolean,
    val recoverableFlowLoss: Boolean,
    val reconnecting: Boolean,
    val accessMigrationPending: Boolean,
    val activeOrPendingCall: Boolean,
)

internal object MainSipFlowRecoveryPolicy {
    // Carrier/NAT idle closures under one minute indicate unstable transport;
    // keep those on the controlled full reconnect path while recovering older
    // flows in place without forcing full IMS re-registration.
    const val MIN_RECOVERABLE_FLOW_AGE_MS = 60_000L

    fun isRecoverableFlowAge(flowAgeMs: Long): Boolean =
        flowAgeMs >= MIN_RECOVERABLE_FLOW_AGE_MS

    fun mayKeepRegistration(state: MainSipFlowRecoveryState): Boolean {
        return state.controlTransportIsTcp &&
            state.imsReady &&
            state.ipsecResourcesOpen &&
            state.inboundServerListening &&
            state.networkUsable &&
            state.recoverableFlowLoss &&
            !state.reconnecting &&
            !state.accessMigrationPending &&
            !state.activeOrPendingCall
    }
}
