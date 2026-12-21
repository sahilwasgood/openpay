package org.openpay.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PaymentRecord(
    var at: Long = System.currentTimeMillis(),
    var rail: String = "intent",
    var name: String = "",
    var vpa: String = "",
    var phone: String = "",
    var account: String = "",
    var ifsc: String = "",
    var note: String = "",
    var utr: String = "",
    var dir: String = "sent",
    var paise: Int = 0,
    var state: String = "pending"
) {
    fun effectiveDir(): String = if (dir == "received") "received" else "sent"
    fun displayName(): String = name.ifBlank { vpa.ifBlank { phone.ifBlank { if (account.isBlank()) "" else "••" + account.takeLast(4) } } }

    fun toJson(): JSONObject = JSONObject()
        .put("at", at).put("rail", rail).put("name", name).put("vpa", vpa)
        .put("phone", phone).put("account", account).put("ifsc", ifsc)
        .put("note", note).put("utr", utr).put("dir", effectiveDir())
        .put("paise", paise).put("state", state)

    companion object {
        fun fromJson(obj: JSONObject): PaymentRecord = PaymentRecord(
            at = obj.optLong("at", System.currentTimeMillis()),
            rail = obj.optString("rail", "intent"),
            name = obj.optString("name"),
            vpa = obj.optString("vpa"),
            phone = obj.optString("phone"),
            account = obj.optString("account"),
            ifsc = obj.optString("ifsc"),
            note = obj.optString("note"),
            utr = obj.optString("utr"),
            dir = if (obj.optString("dir") == "received") "received" else "sent",
            paise = obj.optInt("paise"),
            state = if (obj.optString("state") == "paid") "paid" else "pending"
        )
    }
}

data class PayeeRecord(
    var name: String = "",
    var vpa: String = "",
    var phone: String = "",
    var account: String = "",
    var ifsc: String = "",
    var note: String = ""
) {
    fun displayName(): String = name.ifBlank { vpa.ifBlank { phone.ifBlank { if (account.isBlank()) "Payee" else "••" + account.takeLast(4) } } }

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("vpa", vpa).put("phone", phone)
        .put("account", account).put("ifsc", ifsc).put("note", note)

    companion object {
        fun fromJson(obj: JSONObject): PayeeRecord = PayeeRecord(
            obj.optString("name"), obj.optString("vpa"), obj.optString("phone"),
            obj.optString("account"), obj.optString("ifsc"), obj.optString("note")
        )
    }
}

data class SetupPrefs(
    var bank: String = "",
    var primary: String = "",
    var secondary: String = "",
    var dual: Boolean = false,
    var ussdWorks: Boolean = false,
    var ivrWorks: Boolean = false
)

class AppStore(context: Context) {
    private val prefs = context.getSharedPreferences("openpay", Context.MODE_PRIVATE)

    fun loadPayments(): MutableList<PaymentRecord> {
        val raw = prefs.getString("payments", null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { PaymentRecord.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) { mutableListOf() }
    }

    fun savePayments(payments: List<PaymentRecord>) {
        val arr = JSONArray()
        payments.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("payments", arr.toString()).apply()
    }

    fun loadPayees(key: String): MutableList<PayeeRecord> {
        val raw = prefs.getString(key, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { PayeeRecord.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) { mutableListOf() }
    }

    fun savePayees(key: String, payees: List<PayeeRecord>) {
        val arr = JSONArray()
        payees.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun loadSetup(): SetupPrefs {
        val raw = prefs.getString("setup", null) ?: return SetupPrefs()
        return try {
            val o = JSONObject(raw)
            SetupPrefs(o.optString("bank"), o.optString("primary"), o.optString("secondary"),
                o.optBoolean("dual"), o.optBoolean("ussdWorks"), o.optBoolean("ivrWorks"))
        } catch (e: Exception) { SetupPrefs() }
    }

    fun saveSetup(setup: SetupPrefs) {
        val o = JSONObject().put("bank", setup.bank).put("primary", setup.primary)
            .put("secondary", setup.secondary).put("dual", setup.dual)
            .put("ussdWorks", setup.ussdWorks).put("ivrWorks", setup.ivrWorks)
        prefs.edit().putString("setup", o.toString()).apply()
    }

    fun bool(key: String, def: Boolean): Boolean = prefs.getBoolean(key, def)
    fun setBool(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun str(key: String, def: String = ""): String = prefs.getString(key, def) ?: def
    fun setStr(key: String, value: String) = prefs.edit().putString(key, value).apply()

    fun backupJson(payments: List<PaymentRecord>): String {
        val root = JSONObject()
        val arr = JSONArray(payments.map { it.toJson() })
        root.put("format", "openpay-backup-v1")
        root.put("payments", arr)
        root.put("payees", JSONArray(loadPayees("payees").map { it.toJson() }))
        root.put("favourites", JSONArray(loadPayees("favourites").map { it.toJson() }))
        root.put("settings", JSONObject()
            .put("lang", str("lang", "en")).put("elder", bool("elder", false))
            .put("voice_enabled", bool("voice_enabled", false)).put("voice_lang", str("voice_lang", "auto"))
            .put("success_sound", str("success_sound", "voice")).put("tap_sound", str("tap_sound", "off"))
            .put("name", str("name")).put("carrier", str("carrier")))
        root.put("setup", JSONObject(loadSetup().let {
            mapOf("bank" to it.bank, "primary" to it.primary, "secondary" to it.secondary,
                "dual" to it.dual, "ussdWorks" to it.ussdWorks, "ivrWorks" to it.ivrWorks)
        }))
        return root.toString(2)
    }

    fun restoreBackup(text: String): Boolean {
        return try {
            val root = JSONObject(text)
            val paymentsRaw = root.opt("payments") ?: return false
            val payments = if (paymentsRaw is String) JSONArray(paymentsRaw) else paymentsRaw as? JSONArray ?: return false
            val parsed = MutableList(payments.length()) { PaymentRecord.fromJson(payments.getJSONObject(it)) }
            savePayments(parsed)
            val payeesRaw = root.opt("payees")
            if (payeesRaw != null) {
                val arr = if (payeesRaw is String) JSONArray(payeesRaw) else payeesRaw as? JSONArray
                if (arr != null) savePayees("payees", MutableList(arr.length()) { PayeeRecord.fromJson(arr.getJSONObject(it)) })
            }
            val favRaw = root.opt("favourites")
            if (favRaw != null) {
                val arr = if (favRaw is String) JSONArray(favRaw) else favRaw as? JSONArray
                if (arr != null) savePayees("favourites", MutableList(arr.length()) { PayeeRecord.fromJson(arr.getJSONObject(it)) })
            }
            root.optJSONObject("setup")?.let { o ->
                saveSetup(SetupPrefs(o.optString("bank"), o.optString("primary"), o.optString("secondary"),
                    o.optBoolean("dual"), o.optBoolean("ussdWorks"), o.optBoolean("ivrWorks")))
            }
            true
        } catch (e: Exception) { false }
    }

    fun clearAll() = prefs.edit().clear().apply()
}
