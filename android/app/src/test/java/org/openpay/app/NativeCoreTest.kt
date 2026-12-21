package org.openpay.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeCoreTest {
    @Test fun amountRules() {
        assertEquals(5000, NativeCore.amountPaise("50"))
        assertEquals(5050, NativeCore.amountPaise("50.50"))
        assertNull(NativeCore.amountPaise("0"))
        assertNull(NativeCore.amountPaise("1.234"))
        assertEquals("50.50", NativeCore.formatRupees(5050))
        assertEquals("50", NativeCore.formatRupees(5000))
    }

    @Test fun railChoice() {
        assertEquals(NativeCore.Rail.INTENT, NativeCore.pickRail(true, false, "a@okhdfc", null, false))
        assertEquals(NativeCore.Rail.USSD, NativeCore.pickRail(false, false, "a@okhdfc", null, false))
        assertEquals(NativeCore.Rail.IVR, NativeCore.pickRail(false, true, null, "9876543210", false))
        assertEquals(NativeCore.Rail.NONE, NativeCore.pickRail(false, true, null, null, false))
        assertEquals(NativeCore.Rail.USSD, NativeCore.pickRail(false, false, null, null, true))
    }

    @Test fun identifiersAndUpi() {
        assertTrue(NativeCore.validMobile("+91 98765 43210"))
        assertTrue(NativeCore.validIfsc("SBIN0123456"))
        assertTrue(NativeCore.validAccount("12345678901"))
        val parsed = NativeCore.parseUpi("upi://pay?pa=shop@okaxis&pn=Tea%20Stall&am=25.00&tr=REF1")
        assertEquals("shop@okaxis", parsed?.vpa)
        assertEquals("25", parsed?.amountText)
        assertEquals("tel:08045163666,,1,9876543210,,250,,1", NativeCore.ivrTel("9876543210", "250"))
        assertNull(NativeCore.ivrTel("9876543210", "250.50"))
    }

    @Test fun rechargeHandoffs() {
        assertEquals("MOBRC JIO 199", (NativeCore.sbiStep1(NativeCore.RechargeOperator.JIO, 199) as NativeCore.Handoff.Sms).body)
        assertNull(NativeCore.sbiStep1(NativeCore.RechargeOperator.JIO, 701))
        assertEquals("MOBACC 123456", (NativeCore.sbiStep2("123456") as NativeCore.Handoff.Sms).body)
        assertEquals("MOBILE 9876543210 AIR 299 123456",
            (NativeCore.axis("9876543210", "air", 299, "123456") as NativeCore.Handoff.Sms).body)
    }

    @Test fun bankSms() {
        val sms = NativeCore.parseBankSms("Rs 1,250.00 debited. Bal Rs 5,000.00. UTR 123456789012")
        assertEquals(125000, sms.paise)
        assertEquals(500000, sms.balancePaise)
        assertEquals("123456789012", sms.utr)
        assertEquals("sent", sms.direction)
    }
}
