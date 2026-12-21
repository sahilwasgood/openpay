package org.openpay.app

import java.net.URLDecoder
import java.util.Locale

/** Pure payment and handoff rules. No Android types, so the JVM tests cover them directly. */

object NativeCore {
    fun digits(raw: String?): String = (raw ?: "").filter { it.isDigit() }

    fun mobileDigits(raw: String?): String {
        var d = digits(raw)
        if (d.length == 12 && d.startsWith("91")) d = d.drop(2)
        return d
    }

    fun validMobile(raw: String?): Boolean = Regex("^[6-9]\\d{9}$").matches(mobileDigits(raw))

    fun validAmountText(raw: String?): Boolean {
        if (raw == null || !Regex("^\\d+(\\.\\d{1,2})?$").matches(raw.trim())) return false
        val value = raw.toDoubleOrNull() ?: return false
        return value > 0.0
    }

    fun amountPaise(raw: String?): Int? {
        if (!validAmountText(raw)) return null
        return Math.round(raw!!.trim().toDouble() * 100).toInt()
    }

    fun formatRupees(paise: Int): String {
        val rupees = paise / 100
        val p = paise % 100
        return if (p == 0) rupees.toString() else "$rupees.${String.format(Locale.US, "%02d", p)}"
    }

    fun validAccount(raw: String?): Boolean = Regex("^\\d{9,18}$").matches(digits(raw))

    fun validIfsc(raw: String?): Boolean =
        Regex("^[A-Z]{4}0[A-Z0-9]{6}$").matches((raw ?: "").trim().uppercase(Locale.US))

    enum class Rail { INTENT, USSD, IVR, NONE }

    fun pickRail(online: Boolean, isJio: Boolean, vpa: String?, phone: String?, accountValid: Boolean): Rail {
        val hasVpa = !vpa.isNullOrBlank()
        val hasPhone = !phone.isNullOrBlank()
        if (accountValid && !hasVpa && !hasPhone) return Rail.USSD
        if (online) return when {
            hasVpa -> Rail.INTENT
            hasPhone -> Rail.IVR
            else -> Rail.NONE
        }
        if (isJio) return if (hasPhone) Rail.IVR else Rail.NONE
        return when {
            hasVpa -> Rail.USSD
            hasPhone -> Rail.IVR
            else -> Rail.NONE
        }
    }

    fun upiIntentUri(vpa: String, name: String, amountText: String, note: String): String {
        val amount = StringBuilder()
        amount.append(amountText.trim())
        val uri = StringBuilder("upi://pay?pa=")
        uri.append(java.net.URLEncoder.encode(vpa.trim(), "UTF-8"))
        val displayName = name.ifBlank { "Payee" }
        uri.append("&pn=").append(java.net.URLEncoder.encode(displayName, "UTF-8"))
        uri.append("&am=").append(amount)
        uri.append("&cu=INR")
        if (note.isNotBlank()) uri.append("&tn=").append(java.net.URLEncoder.encode(note.trim(), "UTF-8"))
        return uri.toString()
    }

    fun ivrTel(phone: String, amountText: String): String? {
        val amount = amountText.trim().toDoubleOrNull() ?: return null
        if (amount % 1.0 != 0.0) return null
        return "tel:08045163666,,1,${mobileDigits(phone)},,${amount.toLong()},,1"
    }

    data class ParsedPay(val vpa: String, val name: String, val amountText: String, val reference: String)

    fun parseUpi(text: String?): ParsedPay? {
        val t = text?.trim().orEmpty()
        val match = Regex("upi://pay\\?([^#\\s]*)", RegexOption.IGNORE_CASE).find(t)
        if (match != null) {
            val values = mutableMapOf<String, String>()
            try {
                match.groupValues[1].split("&").forEach { kv ->
                    val parts = kv.split("=", limit = 2)
                    val key = URLDecoder.decode(parts[0], "UTF-8").lowercase(Locale.US)
                    val value = if (parts.size > 1) URLDecoder.decode(parts[1].replace("+", " "), "UTF-8") else ""
                    values[key] = value
                }
            } catch (e: Exception) {
                return null
            }
            val vpa = values["pa"].orEmpty()
            if (vpa.isNotBlank()) {
                return ParsedPay(vpa, values["pn"].orEmpty(), values["am"]?.let { formatAmountText(it) } ?: "", values["tr"].orEmpty())
            }
        }
        val bare = Regex("[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}").find(t)
        return bare?.let { ParsedPay(it.value, "", "", "") }
    }

    private fun formatAmountText(raw: String): String {
        val value = raw.toDoubleOrNull() ?: return ""
        return formatRupees(Math.round(value * 100).toInt())
    }

    sealed interface Handoff {
        data class Sms(val target: String, val body: String, val step: Int, val steps: Int) : Handoff
        data class Dial(val number: String) : Handoff
    }

    enum class RechargeOperator(val label: String, val sbiToken: String?) {
        JIO("Jio", "JIO"),
        AIRTEL("Airtel", "AIR"),
        VI("Vi", "VI"),
        BSNL("BSNL", "BSN"),
        MTNL_DELHI("MTNL Delhi", "MTD"),
        MTNL_MUMBAI("MTNL Mumbai", "MTM")
    }

    const val SBI_NUMBER = "917208933145"
    const val SBI_REG_NUMBER = "07208933148"
    const val SBI_MAX_RUPEES = 700
    const val AXIS_NUMBER = "9951860002"
    const val UPI_123PAY_NUMBER = "08045163666"

    fun sbiRegister(account: String): Handoff.Sms? {
        val acc = account.trim()
        if (!acc.all { it.isDigit() } || acc.isEmpty()) return null
        return Handoff.Sms(SBI_REG_NUMBER, "REG $acc", 1, 2)
    }

    fun sbiStep1(operator: RechargeOperator, amountRupees: Int): Handoff.Sms? {
        if (amountRupees <= 0 || amountRupees > SBI_MAX_RUPEES) return null
        val token = operator.sbiToken ?: return null
        return Handoff.Sms(SBI_NUMBER, "MOBRC $token $amountRupees", 1, 2)
    }

    fun sbiStep2(otp: String): Handoff.Sms? {
        val code = digits(otp)
        if (code.length != 6) return null
        return Handoff.Sms(SBI_NUMBER, "MOBACC $code", 2, 2)
    }

    fun axis(phone: String, operator: String, amountRupees: Int, accountLast6: String): Handoff.Sms? {
        if (!validMobile(phone)) return null
        if (amountRupees <= 0 || amountRupees > 10_000) return null
        val last6 = digits(accountLast6)
        if (last6.length != 6) return null
        val op = operator.trim().uppercase(Locale.US)
        if (op.isEmpty()) return null
        return Handoff.Sms(AXIS_NUMBER, "MOBILE ${mobileDigits(phone)} $op $amountRupees $last6", 1, 1)
    }

    fun upi123Pay(): Handoff.Dial = Handoff.Dial(UPI_123PAY_NUMBER)

    fun selfService(operator: RechargeOperator): Handoff.Dial? = when (operator) {
        RechargeOperator.JIO -> null
        RechargeOperator.AIRTEL -> Handoff.Dial("*121#")
        RechargeOperator.VI -> Handoff.Dial("*199#")
        RechargeOperator.BSNL -> Handoff.Dial("*123#")
        RechargeOperator.MTNL_DELHI, RechargeOperator.MTNL_MUMBAI -> Handoff.Dial("*444#")
    }

    data class BankSms(val paise: Int?, val balancePaise: Int?, val utr: String?, val direction: String?)

    fun parseBankSms(text: String?): BankSms {
        val t = text.orEmpty()
        val amount = Regex("(?:Rs\\.?|INR|₹)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE).find(t)
        val balance = Regex(
            "bal(?:ance)?(?:\\s*is)?\\s*(?:Rs\\.?|INR|₹)?\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)",
            RegexOption.IGNORE_CASE
        ).find(t)
        val utr = Regex("\\b(?:UTR|Ref(?:erence)?(?:\\s*No\\.?)?|Transaction\\s*ID)\\s*[:#-]*\\s*(\\d{12})\\b", RegexOption.IGNORE_CASE).find(t)
            ?: Regex("\\b(\\d{12})\\b").find(t)
        val lower = t.lowercase(Locale.US)
        val direction = when {
            Regex("(credit|credited|received|deposited)").containsMatchIn(lower) -> "received"
            Regex("(debit|debited|paid|sent|payment of)").containsMatchIn(lower) -> "sent"
            else -> null
        }
        fun money(raw: String?): Int? = raw?.let { Math.round(it.replace(",", "").toDouble() * 100).toInt() }
        return BankSms(money(amount?.groupValues?.get(1)), money(balance?.groupValues?.get(1)), utr?.groupValues?.get(1), direction)
    }
}
