// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import android.telephony.AccessNetworkConstants
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.NetworkRegistrationInfo
import android.telephony.Rlog
import android.telephony.TelephonyManager
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_LTE
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_NR

internal object SipAccessNetworkHeaders {
    private const val MAX_NR_TAC = 0xffffff
    private const val MAX_NR_NCI = 0xfffffffffL
    private val NR_TDD_BANDS = setOf(34, 38, 39, 40, 41, 46, 48, 50, 51, 53, 77, 78, 79, 90, 96, 102, 104)

    fun forOutgoingInvite(
        logTag: String,
        telephonyManager: TelephonyManager,
        registrationTech: Int,
        policy: SipCarrierPolicy.OutgoingPaniPolicy,
        visitedNetworkPolicy: SipCarrierPolicy.OutgoingVisitedNetworkPolicy,
        visitedNetworkId: String,
    ): SipHeadersMap {
        if ((registrationTech != REGISTRATION_TECH_LTE && registrationTech != REGISTRATION_TECH_NR) ||
            policy != SipCarrierPolicy.OutgoingPaniPolicy.LTE_CELL_IDENTITY
        ) {
            return emptyMap()
        }

        return try {
            val registration = telephonyManager.serviceState
                ?.networkRegistrationInfoList
                ?.firstOrNull {
                    it.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN &&
                        (it.domain and NetworkRegistrationInfo.DOMAIN_PS) != 0 &&
                        it.isNetworkRegistered
                }
            val visited = visitedNetworkId.takeIf {
                visitedNetworkPolicy ==
                    SipCarrierPolicy.OutgoingVisitedNetworkPolicy.REGISTRATION_REALM
            }
            when (val cellIdentity = registration?.cellIdentity) {
                is CellIdentityLte -> lteHeaders(
                    mcc = cellIdentity.mccString,
                    mnc = cellIdentity.mncString,
                    tac = cellIdentity.tac,
                    ci = cellIdentity.ci,
                    visitedNetworkId = visited,
                )

                is CellIdentityNr -> nrHeaders(
                    mcc = cellIdentity.mccString,
                    mnc = cellIdentity.mncString,
                    tac = cellIdentity.tac,
                    nci = cellIdentity.nci,
                    isTdd = isNrTddBand(cellIdentity.bands),
                    visitedNetworkId = visited,
                )

                else -> {
                    Rlog.w(logTag, "No registered LTE/NR identity for SIP access headers")
                    emptyMap()
                }
            }
        } catch (e: RuntimeException) {
            Rlog.w(logTag, "Could not read LTE/NR identity for SIP access headers", e)
            emptyMap()
        }
    }

    internal fun isNrTddBand(bands: IntArray): Boolean =
        bands.isEmpty() || bands.any { it in NR_TDD_BANDS }

    internal fun nrHeaders(
        mcc: String?,
        mnc: String?,
        tac: Int,
        nci: Long,
        isTdd: Boolean = true,
        visitedNetworkId: String?,
    ): SipHeadersMap {
        val normalizedMcc = mcc
            ?.takeIf { it.length == 3 && it.all(Char::isDigit) }
            ?: return emptyMap()
        val normalizedMnc = mnc
            ?.takeIf { it.length in 2..3 && it.all(Char::isDigit) }
            ?: return emptyMap()
        if (tac !in 0..MAX_NR_TAC || nci !in 0L..MAX_NR_NCI) return emptyMap()

        val cellIdentity = normalizedMcc + normalizedMnc +
            tac.toString(16).padStart(6, '0') +
            nci.toString(16).padStart(9, '0')
        val accessType = if (isTdd) "3GPP-NR-TDD" else "3GPP-NR-FDD"
        val headers = mutableMapOf(
            "P-Access-Network-Info" to listOf(
                "$accessType;utran-cell-id-3gpp=${cellIdentity.lowercase()}",
            ),
        )
        visitedNetworkId?.takeIf(String::isNotBlank)?.let {
            headers["P-Visited-Network-ID"] = listOf("\"$it\"")
        }
        return headers
    }

    internal fun lteHeaders(
        mcc: String?,
        mnc: String?,
        tac: Int,
        ci: Int,
        visitedNetworkId: String?,
    ): SipHeadersMap {
        val normalizedMcc = mcc
            ?.takeIf { it.length == 3 && it.all(Char::isDigit) }
            ?: return emptyMap()
        val normalizedMnc = mnc
            ?.takeIf { it.length in 2..3 && it.all(Char::isDigit) }
            ?: return emptyMap()
        if (tac !in 0..0xffff || ci !in 0..0x0fffffff) return emptyMap()

        val cellIdentity = normalizedMcc + normalizedMnc +
            tac.toString(16).padStart(4, '0') +
            ci.toString(16).padStart(7, '0')
        val headers = mutableMapOf(
            "P-Access-Network-Info" to listOf(
                "3GPP-E-UTRAN-FDD;utran-cell-id-3gpp=${cellIdentity.uppercase()}",
            ),
        )
        visitedNetworkId?.takeIf(String::isNotBlank)?.let {
            headers["P-Visited-Network-ID"] = listOf("\"$it\"")
        }
        return headers
    }
}
