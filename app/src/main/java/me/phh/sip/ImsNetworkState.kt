// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.telephony.AccessNetworkConstants
import android.telephony.NetworkRegistrationInfo
import android.telephony.Rlog
import android.telephony.TelephonyManager
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_IWLAN
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_LTE
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_NR
import java.net.Inet6Address
import java.net.InetAddress

internal sealed class ImsNetworkEndpointResolution {
    data class Success(
        val pcscfAddr: InetAddress,
        val localAddr: InetAddress,
    ) : ImsNetworkEndpointResolution()

    object WaitingForPcscf : ImsNetworkEndpointResolution()
    object NoLocalAddress : ImsNetworkEndpointResolution()
}

internal object ImsNetworkState {
    fun isCellularRegistrationTech(tech: Int): Boolean =
        tech == REGISTRATION_TECH_LTE || tech == REGISTRATION_TECH_NR

    fun registrationTechName(tech: Int): String =
        when (tech) {
            REGISTRATION_TECH_IWLAN -> "IWLAN"
            REGISTRATION_TECH_LTE -> "LTE"
            REGISTRATION_TECH_NR -> "NR"
            else -> "unknown($tech)"
        }

    fun detectCellularRegistrationTech(
        psWwanRegistered: Boolean?,
        psWwanRat: Int,
        dataNetworkType: Int,
        nrVoiceAllowed: Boolean,
        nrVopsSupported: Boolean? = null,
    ): Int {
        if (!nrVoiceAllowed) {
            return REGISTRATION_TECH_LTE
        }

        if (psWwanRegistered != null) {
            val onRegisteredNrSa =
                psWwanRegistered && psWwanRat == TelephonyManager.NETWORK_TYPE_NR
            return if (onRegisteredNrSa && nrVopsSupported != false) {
                REGISTRATION_TECH_NR
            } else {
                REGISTRATION_TECH_LTE
            }
        }

        return if (dataNetworkType == TelephonyManager.NETWORK_TYPE_NR && nrVopsSupported != false) {
            REGISTRATION_TECH_NR
        } else {
            REGISTRATION_TECH_LTE
        }
    }

    private fun readNrVopsSupported(registration: NetworkRegistrationInfo?): Boolean? {
        if (registration == null) return null
        return try {
            val dataSpecificInfo = registration.javaClass
                .getMethod("getDataSpecificInfo")
                .invoke(registration) ?: return null
            val vopsSupportInfo = dataSpecificInfo.javaClass
                .getMethod("getVopsSupportInfo")
                .invoke(dataSpecificInfo) ?: return null
            vopsSupportInfo.javaClass
                .getMethod("isVopsSupported")
                .invoke(vopsSupportInfo) as? Boolean
        } catch (_: Throwable) {
            null
        }
    }

    fun detectRegistrationTech(
        connectivityManager: ConnectivityManager,
        network: Network?,
        lp: LinkProperties,
        telephonyManager: TelephonyManager? = null,
        nrVoiceAllowed: Boolean = false,
    ): Int {
        val iface = lp.interfaceName ?: ""
        if (iface.startsWith("ipsec", ignoreCase = true)) {
            return REGISTRATION_TECH_IWLAN
        }

        val caps = if (network != null) {
            try {
                connectivityManager.getNetworkCapabilities(network)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            return REGISTRATION_TECH_IWLAN
        }

        if (!nrVoiceAllowed || telephonyManager == null) {
            return REGISTRATION_TECH_LTE
        }

        val psWwanRegistration = try {
            telephonyManager.serviceState?.getNetworkRegistrationInfo(
                NetworkRegistrationInfo.DOMAIN_PS,
                AccessNetworkConstants.TRANSPORT_TYPE_WWAN,
            )
        } catch (_: Throwable) {
            null
        }

        val dataRat = try {
            telephonyManager.dataNetworkType
        } catch (_: Throwable) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        return detectCellularRegistrationTech(
            psWwanRegistered = psWwanRegistration?.isNetworkRegistered,
            psWwanRat = psWwanRegistration?.accessNetworkTechnology ?: TelephonyManager.NETWORK_TYPE_UNKNOWN,
            dataNetworkType = dataRat,
            nrVoiceAllowed = nrVoiceAllowed,
            nrVopsSupported = readNrVopsSupported(psWwanRegistration),
        )
    }

    fun getPcscfServers(
        lp: LinkProperties,
        ipVersionPolicy: SipIpVersionPolicy = SipIpVersionPolicy.ANY,
    ): List<InetAddress> {
        val addresses = (lp.javaClass.getMethod("getPcscfServers").invoke(lp) as List<*>)
            .filterIsInstance<InetAddress>()
            .sortedBy { if (it is Inet6Address) 0 else 1 }
        val matching = addresses.filter(ipVersionPolicy::accepts)
        return matching.ifEmpty { addresses }
    }

    fun getImsLocalAddress(
        lp: LinkProperties,
        ipVersionPolicy: SipIpVersionPolicy = SipIpVersionPolicy.ANY,
        peerAddress: InetAddress? = null,
    ): InetAddress? {
        val addresses = lp.linkAddresses
            .map { it.address }
            .filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            .sortedBy { if (it is Inet6Address) 0 else 1 }
        val sameFamily = peerAddress?.let { peer ->
            addresses.filter { candidate ->
                (candidate is Inet6Address) == (peer is Inet6Address)
            }
        }.orEmpty()
        return sameFamily.firstOrNull(ipVersionPolicy::accepts)
            ?: addresses.firstOrNull(ipVersionPolicy::accepts)
            ?: sameFamily.firstOrNull()
            ?: addresses.firstOrNull()
    }

    fun resolveEndpoint(
        tag: String,
        lp: LinkProperties,
        mnc: String,
        mcc: String,
        preferredPcscf: InetAddress? = null,
        ipVersionPolicy: SipIpVersionPolicy = SipIpVersionPolicy.ANY,
    ): ImsNetworkEndpointResolution {
        val pcscfs = getPcscfServers(lp, ipVersionPolicy)
        val pcscf = preferredPcscf ?: if (pcscfs.isNotEmpty()) {
            pcscfs[0]
        } else {
            // RIL did not provide P-CSCF via LinkProperties. Try standard
            // 3GPP DNS discovery (TS 23.003 §13.2): resolve the well-known
            // IMS domain for this PLMN.
            val dnsFallback = try {
                InetAddress.getAllByName(
                    "ims.mnc${mnc}.mcc${mcc}.pub.3gppnetwork.org",
                ).firstOrNull(ipVersionPolicy::accepts)
            } catch (t: Throwable) {
                null
            } ?: try {
                InetAddress.getAllByName(
                    "ims.mnc${mnc}.mcc${mcc}.3gppnetwork.org",
                ).firstOrNull(ipVersionPolicy::accepts)
            } catch (t: Throwable) {
                null
            } ?: android.os.SystemProperties
                .get("persist.ims.pcscf_fallback", "")
                .takeIf { it.isNotEmpty() }
                ?.let {
                    try {
                        InetAddress.getByName(it)
                    } catch (t: Throwable) {
                        null
                    }
                }

            if (dnsFallback != null) {
                Rlog.w(tag, "No P-CSCF from RIL, using fallback: $dnsFallback")
                dnsFallback
            } else {
                Rlog.w(tag, "No P-CSCF and all fallbacks failed, waiting for onLinkPropertiesChanged")
                return ImsNetworkEndpointResolution.WaitingForPcscf
            }
        }

        val localAddr = getImsLocalAddress(lp, ipVersionPolicy, pcscf)
        if (localAddr == null) {
            Rlog.w(tag, "No usable local address on IMS link properties")
            return ImsNetworkEndpointResolution.NoLocalAddress
        }

        return ImsNetworkEndpointResolution.Success(pcscf, localAddr)
    }

    fun ratName(rat: Int): String =
        when (rat) {
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_NR -> "NR"
            TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN"
            TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE"
            TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS"
            TelephonyManager.NETWORK_TYPE_GSM -> "GSM"
            TelephonyManager.NETWORK_TYPE_UMTS -> "UMTS"
            TelephonyManager.NETWORK_TYPE_HSPA -> "HSPA"
            TelephonyManager.NETWORK_TYPE_HSDPA -> "HSDPA"
            TelephonyManager.NETWORK_TYPE_HSUPA -> "HSUPA"
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "UNKNOWN"
            else -> "rat($rat)"
        }

    fun isRatReadyForImsNetworkRequest(
        tag: String,
        telephonyManager: TelephonyManager,
    ): Boolean {
        val dataRat = try {
            telephonyManager.dataNetworkType
        } catch (t: Throwable) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        val voiceRat = try {
            telephonyManager.voiceNetworkType
        } catch (t: Throwable) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        val ready =
            dataRat == TelephonyManager.NETWORK_TYPE_LTE ||
                dataRat == TelephonyManager.NETWORK_TYPE_NR ||
                dataRat == TelephonyManager.NETWORK_TYPE_IWLAN ||
                voiceRat == TelephonyManager.NETWORK_TYPE_LTE ||
                voiceRat == TelephonyManager.NETWORK_TYPE_NR

        Rlog.d(
            tag,
            "IMS network request RAT gate: data=${ratName(dataRat)} voice=${ratName(voiceRat)} ready=$ready",
        )

        return ready
    }
}
