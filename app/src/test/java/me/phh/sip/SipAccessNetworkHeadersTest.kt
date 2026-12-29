// SPDX-License-Identifier: GPL-2.0
package me.phh.sip

import org.junit.Test

class SipAccessNetworkHeadersTest {
    @Test
    fun `LTE headers contain padded PLMN TAC and ECI`() {
        val headers = SipAccessNetworkHeaders.lteHeaders(
            mcc = "001",
            mnc = "01",
            tac = 0x1234,
            ci = 0x0056789a,
            visitedNetworkId = "ims.example.test",
        )

        require(
            headers["P-Access-Network-Info"] == listOf(
                "3GPP-E-UTRAN-FDD;utran-cell-id-3gpp=001011234056789A",
            ),
        )
        require(headers["P-Visited-Network-ID"] == listOf("\"ims.example.test\""))
    }

    @Test
    fun `invalid LTE identity produces no headers`() {
        require(
            SipAccessNetworkHeaders.lteHeaders(
                mcc = "001",
                mnc = null,
                tac = 0x1234,
                ci = 0x0056789a,
                visitedNetworkId = "ims.example.test",
            ).isEmpty(),
        )
    }

    @Test
    fun `NR headers format 6-digit TAC and 9-digit NCI per 3GPP TS 24_229`() {
        val headers = SipAccessNetworkHeaders.nrHeaders(
            mcc = "405",
            mnc = "861",
            tac = 0x001100,
            nci = 0x3b9302024L,
            isTdd = true,
            visitedNetworkId = "ims.mnc861.mcc405.3gppnetwork.org",
        )

        require(
            headers["P-Access-Network-Info"] == listOf(
                "3GPP-NR-TDD;utran-cell-id-3gpp=4058610011003b9302024",
            ),
        )
        require(
            headers["P-Visited-Network-ID"] == listOf("\"ims.mnc861.mcc405.3gppnetwork.org\""),
        )
    }

    @Test
    fun `visited network header is independently optional`() {
        val headers = SipAccessNetworkHeaders.lteHeaders(
            mcc = "001",
            mnc = "01",
            tac = 0x1234,
            ci = 0x0056789a,
            visitedNetworkId = null,
        )

        require("P-Access-Network-Info" in headers)
        require("P-Visited-Network-ID" !in headers)
    }
}
