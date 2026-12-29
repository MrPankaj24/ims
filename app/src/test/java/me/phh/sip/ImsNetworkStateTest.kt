// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import android.telephony.TelephonyManager
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_IWLAN
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_LTE
import android.telephony.ims.stub.ImsRegistrationImplBase.REGISTRATION_TECH_NR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImsNetworkStateTest {
    @Test
    fun isCellularRegistrationTech_matchesLteAndNrOnly() {
        assertTrue(ImsNetworkState.isCellularRegistrationTech(REGISTRATION_TECH_LTE))
        assertTrue(ImsNetworkState.isCellularRegistrationTech(REGISTRATION_TECH_NR))
        assertFalse(ImsNetworkState.isCellularRegistrationTech(REGISTRATION_TECH_IWLAN))
        assertFalse(ImsNetworkState.isCellularRegistrationTech(-1))
    }

    @Test
    fun detectCellularRegistrationTech_returnsNrForNrSaWhenVopsSupportedAndAllowed() {
        val tech = ImsNetworkState.detectCellularRegistrationTech(
            psWwanRegistered = true,
            psWwanRat = TelephonyManager.NETWORK_TYPE_NR,
            dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
            nrVoiceAllowed = true,
            nrVopsSupported = true,
        )

        assertEquals(REGISTRATION_TECH_NR, tech)
    }

    @Test
    fun detectCellularRegistrationTech_keepsLteWhenVopsUnsupported() {
        val tech = ImsNetworkState.detectCellularRegistrationTech(
            psWwanRegistered = true,
            psWwanRat = TelephonyManager.NETWORK_TYPE_NR,
            dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
            nrVoiceAllowed = true,
            nrVopsSupported = false,
        )

        assertEquals(REGISTRATION_TECH_LTE, tech)
    }

    @Test
    fun detectCellularRegistrationTech_keepsLteOnNrNsaEnDcEvenWhenDataRatIsNr() {
        val tech = ImsNetworkState.detectCellularRegistrationTech(
            psWwanRegistered = true,
            psWwanRat = TelephonyManager.NETWORK_TYPE_LTE,
            dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
            nrVoiceAllowed = true,
            nrVopsSupported = true,
        )

        assertEquals(REGISTRATION_TECH_LTE, tech)
    }

    @Test
    fun detectCellularRegistrationTech_keepsLteWhenNrVoiceDisabled() {
        val tech = ImsNetworkState.detectCellularRegistrationTech(
            psWwanRegistered = true,
            psWwanRat = TelephonyManager.NETWORK_TYPE_NR,
            dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
            nrVoiceAllowed = false,
            nrVopsSupported = true,
        )

        assertEquals(REGISTRATION_TECH_LTE, tech)
    }

    @Test
    fun detectCellularRegistrationTech_fallsBackToDataRatWithoutServiceStateRegistration() {
        assertEquals(
            REGISTRATION_TECH_NR,
            ImsNetworkState.detectCellularRegistrationTech(
                psWwanRegistered = null,
                psWwanRat = TelephonyManager.NETWORK_TYPE_UNKNOWN,
                dataNetworkType = TelephonyManager.NETWORK_TYPE_NR,
                nrVoiceAllowed = true,
                nrVopsSupported = null,
            ),
        )
        assertEquals(
            REGISTRATION_TECH_LTE,
            ImsNetworkState.detectCellularRegistrationTech(
                psWwanRegistered = null,
                psWwanRat = TelephonyManager.NETWORK_TYPE_UNKNOWN,
                dataNetworkType = TelephonyManager.NETWORK_TYPE_LTE,
                nrVoiceAllowed = true,
                nrVopsSupported = null,
            ),
        )
    }
}
