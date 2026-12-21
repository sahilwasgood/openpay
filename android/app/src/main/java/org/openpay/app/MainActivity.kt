package org.openpay.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanIntentResult
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OpenPayApp() }
    }
}

private enum class Tab { PAY, RECHARGE, HISTORY, SETTINGS }

private fun isOnline(context: Context): Boolean = try {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
} catch (e: Exception) { false }

private fun dateLabel(epoch: Long, hindi: Boolean): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, if (hindi) Locale("hi", "IN") else Locale("en", "IN")).format(Date(epoch))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenPayApp() {
    val context = LocalContext.current
    val store = remember { AppStore(context) }
    var tab by rememberSaveable { mutableStateOf(Tab.PAY) }
    var hindi by remember { mutableStateOf(store.str("lang") == "hi") }
    var elder by remember { mutableStateOf(store.bool("elder", false)) }
    fun tr(en: String, hi: String): String = if (hindi) hi else en

    var payments by remember { mutableStateOf<List<PaymentRecord>>(store.loadPayments()) }
    var payees by remember { mutableStateOf<List<PayeeRecord>>(store.loadPayees("payees")) }
    var favourites by remember { mutableStateOf<List<PayeeRecord>>(store.loadPayees("favourites")) }
    var setup by remember { mutableStateOf(store.loadSetup()) }
    var carrierJio by remember { mutableStateOf(store.str("carrier") == "jio" || setup.primary == "jio") }
    var online by remember { mutableStateOf(isOnline(context)) }

    var pName by rememberSaveable { mutableStateOf("") }
    var pVpa by rememberSaveable { mutableStateOf("") }
    var pPhone by rememberSaveable { mutableStateOf("") }
    var pAccount by rememberSaveable { mutableStateOf("") }
    var pIfsc by rememberSaveable { mutableStateOf("") }
    var pAmt by rememberSaveable { mutableStateOf("") }
    var pNote by rememberSaveable { mutableStateOf("") }

    var voiceEnabled by remember { mutableStateOf(store.bool("voice_enabled", false)) }
    var voiceLang by remember { mutableStateOf(store.str("voice_lang", "auto")) }
    var successSound by remember { mutableStateOf(store.str("success_sound", "voice")) }
    var tapSound by remember { mutableStateOf(store.str("tap_sound", "off")) }
    var reduceBlur by remember { mutableStateOf(store.bool("reduce_blur", false)) }
    var reduceMotion by remember { mutableStateOf(store.bool("reduce_motion", false)) }
    var payerName by remember { mutableStateOf(store.str("name")) }
    var myQrName by remember { mutableStateOf(store.str("myqr_name", payerName)) }
    var myQrVpa by remember { mutableStateOf(store.str("myqr_vpa")) }
    var myQrAmt by remember { mutableStateOf(store.str("myqr_amt")) }

    var smsText by rememberSaveable { mutableStateOf("") }
    var smsResult by remember { mutableStateOf("") }
    var recvName by rememberSaveable { mutableStateOf("") }
    var recvAmt by rememberSaveable { mutableStateOf("") }
    var recvUtr by rememberSaveable { mutableStateOf("") }
    var histSearch by rememberSaveable { mutableStateOf("") }
    var histFilter by rememberSaveable { mutableStateOf("all") }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<PaymentRecord?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) tts = engine
        }
        onDispose { engine.stop(); engine.shutdown() }
    }
    val tone = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }
    DisposableEffect(Unit) { onDispose { tone.release() } }

    LaunchedEffect(Unit) {
        while (true) {
            online = isOnline(context)
            delay(3000)
        }
    }
    LaunchedEffect(Unit) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.createNotificationChannel(
            android.app.NotificationChannel("payments", "Payment results", android.app.NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun toast(msg: String) { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }

    fun voiceLocale(): Locale = when {
        voiceLang == "hi-IN" -> Locale("hi", "IN")
        voiceLang == "mr-IN" -> Locale("mr", "IN")
        voiceLang == "en-IN" -> Locale("en", "IN")
        hindi -> Locale("hi", "IN")
        else -> Locale("en", "IN")
    }

    fun speak(paise: Int, received: Boolean) {
        if (!voiceEnabled) return
        val engine = tts ?: return
        val locale = voiceLocale()
        try { engine.language = locale } catch (e: Exception) { engine.language = Locale.ENGLISH }
        val amount = NativeCore.formatRupees(paise)
        val text = when {
            locale.language == "hi" -> if (received) "₹$amount प्राप्त हुए" else "₹$amount भेजे गए"
            locale.language == "mr" -> if (received) "₹$amount मिळाले" else "₹$amount पाठवले"
            else -> if (received) "Received rupees $amount" else "Sent rupees $amount"
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "openpay")
    }

    fun playTone(kind: String) {
        try {
            when (kind) {
                "click" -> tone.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
                "pop" -> tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
                "coins" -> tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                "chime" -> tone.startTone(ToneGenerator.TONE_PROP_ACK, 220)
            }
        } catch (e: Exception) { }
    }

    fun tapFeedback() { if (tapSound != "off") playTone(tapSound) }

    fun notify(title: String, body: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            val notification = NotificationCompat.Builder(context, "payments")
                .setSmallIcon(android.R.drawable.sym_def_app_icon)
                .setContentTitle(title).setContentText(body).setAutoCancel(true).build()
            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        } catch (e: Exception) { }
    }

    fun successFeedback(paise: Int, received: Boolean) {
        if (successSound == "chime") playTone("chime") else if (successSound == "coins") playTone("coins")
        speak(paise, received)
        notify(if (received) tr("Payment received", "भुगतान प्राप्त") else tr("Payment marked paid", "भुगतान चिह्नित"), "₹" + NativeCore.formatRupees(paise))
    }

    var backupCreateUri by remember { mutableStateOf<Uri?>(null) }
    val backupCreateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(store.backupJson(payments).toByteArray()) }
                toast(tr("Backup downloaded, keep it private", "बैकअप डाउनलोड हुआ, इसे निजी रखें"))
            } catch (e: Exception) { toast(tr("Backup failed", "बैकअप विफल")) }
        }
        backupCreateUri = null
    }
    val backupOpenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                pendingRestore = text
            } catch (e: Exception) { toast(tr("Not a backup file", "यह बैकअप फ़ाइल नहीं है")) }
        }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        toast(tr("Notification permission updated", "नोटिफ़िकेशन अनुमति अपडेट हुई"))
    }
    val qrSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            val bmp = myQrBitmap(myQrName, myQrVpa, myQrAmt)
            if (bmp != null) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    toast(tr("QR code saved", "QR कोड सहेजा गया"))
                } catch (e: Exception) { toast(tr("QR save failed", "QR सहेजना विफल")) }
            }
        }
    }

    fun scanResult(result: ScanIntentResult?) {
        val text = result?.contents ?: return
        val parsed = NativeCore.parseUpi(text)
        if (parsed == null) {
            toast(tr("Not a UPI QR code", "यह UPI QR नहीं है"))
            return
        }
        pVpa = parsed.vpa
        if (parsed.name.isNotBlank()) pName = parsed.name
        if (parsed.amountText.isNotBlank()) pAmt = parsed.amountText
        tab = Tab.PAY
        toast(tr("Filled from QR", "QR से भर दिया"))
    }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { scanResult(it) }
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            val text = bitmap?.let { bmp ->
                try {
                    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(BitmapLuminance(bmp)))).text
                } catch (e: Exception) { null }
            }
            val parsed = text?.let { NativeCore.parseUpi(it) }
            if (parsed != null) {
                pVpa = parsed.vpa
                if (parsed.name.isNotBlank()) pName = parsed.name
                if (parsed.amountText.isNotBlank()) pAmt = parsed.amountText
                tab = Tab.PAY
                toast(tr("Filled from QR image", "QR तस्वीर से भर दिया"))
            } else toast(tr("No UPI QR found in that image", "इस तस्वीर में UPI QR नहीं मिला"))
        } catch (e: Exception) {
            toast(tr("Could not read that image", "तस्वीर पढ़ी नहीं गई"))
        }
    }
    val contactLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        try {
            context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) pName = c.getString(0) ?: pName
            }
            val id = uri.lastPathSegment
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(id), null
            )?.use { c -> if (c.moveToFirst()) pPhone = NativeCore.mobileDigits(c.getString(0)) }
            toast(tr("Contact filled", "कॉन्टैक्ट भरा गया"))
        } catch (e: Exception) { toast(tr("Could not read that contact", "कॉन्टैक्ट पढ़ा नहीं गया")) }
    }

    fun persistPayments(list: List<PaymentRecord>) {
        payments = list
        store.savePayments(list)
    }
    fun persistPayees(list: List<PayeeRecord>) {
        payees = list
        store.savePayees("payees", list)
    }
    fun persistFavourites(list: List<PayeeRecord>) {
        favourites = list
        store.savePayees("favourites", list)
    }
    fun updateSetup(next: SetupPrefs) {
        setup = next
        store.saveSetup(next)
        if (next.primary.isNotBlank()) {
            carrierJio = next.primary == "jio"
            store.setStr("carrier", if (carrierJio) "jio" else "other")
        }
    }

    val colorScheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF72D69B),
        onPrimary = androidx.compose.ui.graphics.Color(0xFF05371E),
        primaryContainer = androidx.compose.ui.graphics.Color(0xFF145134),
        onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFC8F0D7),
        secondary = androidx.compose.ui.graphics.Color(0xFFA8C7B4),
        surface = androidx.compose.ui.graphics.Color(0xFF151816),
        onSurface = androidx.compose.ui.graphics.Color(0xFFE4E7E2)
    ) else lightColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF0E7C46),
        onPrimary = androidx.compose.ui.graphics.Color.White,
        primaryContainer = androidx.compose.ui.graphics.Color(0xFFC8F0D7),
        onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF05371E),
        secondary = androidx.compose.ui.graphics.Color(0xFF4B6357),
        surface = androidx.compose.ui.graphics.Color.White,
        onSurface = androidx.compose.ui.graphics.Color(0xFF141814)
    )

    MaterialTheme(colorScheme = colorScheme) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides Density(density = LocalDensity.current.density, fontScale = if (elder) 1.25f else 1f)
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(title = { Text("OpenPay") })
                },
                bottomBar = {
                    NavigationBar {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tapFeedback(); tab = item },
                                label = { Text(tr(item.labelEn, item.labelHi)) },
                                icon = { Box(Modifier.size(24.dp)) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        Tab.PAY -> PayScreen(
                            tr = ::tr, online = online, carrierJio = carrierJio,
                            onCarrierToggle = {
                                carrierJio = !carrierJio
                                store.setStr("carrier", if (carrierJio) "jio" else "other")
                            },
                            name = pName, onName = { pName = it },
                            vpa = pVpa, onVpa = { pVpa = it },
                            phone = pPhone, onPhone = { pPhone = it },
                            account = pAccount, onAccount = { pAccount = it },
                            ifsc = pIfsc, onIfsc = { pIfsc = it },
                            amount = pAmt, onAmount = { pAmt = it },
                            note = pNote, onNote = { pNote = it },
                            payees = payees, favourites = favourites,
                            onSaveFavourite = {
                                val entry = PayeeRecord(pName.trim(), pVpa.trim(), NativeCore.mobileDigits(pPhone), NativeCore.digits(pAccount), pIfsc.trim().uppercase(Locale.US), pNote.trim())
                                if (entry.name.isBlank() && entry.vpa.isBlank() && entry.phone.isBlank() && entry.account.isBlank()) {
                                    toast(tr("Enter a payee first", "पहले प्राप्तकर्ता दर्ज करें"))
                                } else {
                                    persistFavourites(listOf(entry) + favourites.filterNot { samePayee(it, entry) }.take(11))
                                    toast(tr("Favourite saved", "पसंदीदा सहेजा गया"))
                                }
                            },
                            onPickPayee = { p ->
                                pName = p.name; pVpa = p.vpa; pPhone = p.phone; pAccount = p.account; pIfsc = p.ifsc; pNote = p.note
                            },
                            onScan = {
                                tapFeedback()
                                val options = ScanOptions().apply {
                                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    setPrompt("Scan a UPI QR code")
                                    setBeepEnabled(false)
                                    setOrientationLocked(true)
                                }
                                scanLauncher.launch(options)
                            },
                            onImportImage = { imageLauncher.launch("image/*") },
                            onPickContact = {
                                val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                                contactLauncher.launch(intent)
                            },
                            onPay = { draft, rail ->
                                val paise = NativeCore.amountPaise(draft.amount) ?: return@PayScreen
                                val duplicate = payments.any { p ->
                                    p.state == "pending" && System.currentTimeMillis() - p.at < 600000 &&
                                        p.paise == paise && p.vpa == draft.vpa && p.phone == draft.phone &&
                                        p.account == draft.account && p.ifsc == draft.ifsc
                                }
                                if (duplicate) {
                                    toast(tr("A matching payment is already pending. Check your bank SMS before paying again.", "यही भुगतान पहले से लंबित है। दोबारा भुगतान करने से पहले बैंक SMS देखें।"))
                                    return@PayScreen
                                }
                                val payment = PaymentRecord(
                                    rail = rail.name.lowercase(Locale.US), name = draft.name, vpa = draft.vpa,
                                    phone = draft.phone, account = draft.account, ifsc = draft.ifsc,
                                    note = draft.note, paise = paise, dir = "sent", state = "pending"
                                )
                                persistPayments(listOf(payment) + payments)
                                val existing = payees.filterNot { samePayee(it, PayeeRecord(draft.name, draft.vpa, draft.phone, draft.account, draft.ifsc, draft.note)) }
                                persistPayees(listOf(PayeeRecord(draft.name, draft.vpa, draft.phone, draft.account, draft.ifsc, draft.note)) + existing.take(5))
                                toast(tr("Saved as pending. Check your bank SMS to confirm.", "लंबित के रूप में सहेजा गया। पुष्टि के लिए बैंक SMS देखें।"))
                            }
                        )
                        Tab.RECHARGE -> RechargeScreen(
                            tr = ::tr,
                            onSms = { target, body ->
                                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$target"))
                                intent.putExtra("sms_body", body)
                                openIntent(context, intent)
                            },
                            onDial = { number -> dialNumber(context, number) }
                        )
                        Tab.HISTORY -> HistoryScreen(
                            tr = ::tr,
                            payments = payments,
                            search = histSearch, onSearch = { histSearch = it },
                            filter = histFilter, onFilter = { histFilter = it },
                            smsText = smsText, onSmsText = { smsText = it },
                            smsResult = smsResult,
                            onMatchSms = {
                                val parsed = NativeCore.parseBankSms(smsText)
                                if (parsed.paise == null) {
                                    smsResult = tr("No amount found in that SMS. Paste the full bank message.", "इस SMS में रक़म नहीं मिली। पूरा बैंक संदेश पेस्ट करें।")
                                    return@HistoryScreen
                                }
                                val index = payments.indexOfFirst { p ->
                                    p.state == "pending" && p.paise == parsed.paise &&
                                        (parsed.direction == null || p.effectiveDir() == parsed.direction)
                                }
                                if (index < 0) {
                                    smsResult = tr("Parsed Rs " + NativeCore.formatRupees(parsed.paise) + ", but no matching pending payment was found.",
                                        "Rs " + NativeCore.formatRupees(parsed.paise) + " मिला, लेकिन कोई मेल खाता लंबित भुगतान नहीं मिला।")
                                    return@HistoryScreen
                                }
                                val updated = payments.toMutableList()
                                updated[index] = updated[index].copy(state = "paid", utr = parsed.utr ?: updated[index].utr)
                                persistPayments(updated)
                                smsResult = tr("Matched and marked paid." + (parsed.utr?.let { " UTR $it." } ?: ""),
                                    "मेल खा गया और भुगतान चिह्नित किया।" + (parsed.utr?.let { " UTR $it।" } ?: ""))
                                successFeedback(updated[index].paise, updated[index].effectiveDir() == "received")
                            },
                            recvName = recvName, onRecvName = { recvName = it },
                            recvAmt = recvAmt, onRecvAmt = { recvAmt = it },
                            recvUtr = recvUtr, onRecvUtr = { recvUtr = it },
                            onAddReceived = {
                                val paise = NativeCore.amountPaise(recvAmt)
                                val utr = NativeCore.digits(recvUtr)
                                when {
                                    paise == null -> toast(tr("Enter a valid amount received", "प्राप्त सही रक़म डालें"))
                                    utr.isNotEmpty() && utr.length != 12 -> toast(tr("UTR must be 12 digits", "UTR 12 अंकों का होना चाहिए"))
                                    else -> {
                                        val payment = PaymentRecord(
                                            rail = "received", name = recvName.trim(), paise = paise,
                                            dir = "received", state = "paid", utr = utr
                                        )
                                        persistPayments(listOf(payment) + payments)
                                        recvName = ""; recvAmt = ""; recvUtr = ""; histFilter = "all"
                                        successFeedback(paise, true)
                                        toast(tr("Received payment logged", "प्राप्त भुगतान दर्ज किया गया"))
                                    }
                                }
                            },
                            onTogglePaid = { payment ->
                                val updated = payments.map {
                                    if (it === payment) it.copy(state = if (it.state == "paid") "pending" else "paid") else it
                                }
                                persistPayments(updated)
                                val changed = updated.firstOrNull { it.at == payment.at && it.paise == payment.paise }
                                if (changed?.state == "paid") successFeedback(changed.paise, changed.effectiveDir() == "received")
                            },
                            onReuse = { p ->
                                if (p.effectiveDir() == "received") {
                                    speak(p.paise, true)
                                    toast(tr("Received payment recorded", "प्राप्त भुगतान दर्ज है"))
                                } else if (p.state == "pending") {
                                    toast(tr("Payment still pending. Check your bank SMS before paying again.", "भुगतान अभी लंबित है। दोबारा भुगतान करने से पहले अपने बैंक का SMS देखें।"))
                                } else {
                                    pName = p.name; pVpa = p.vpa; pPhone = p.phone; pAccount = p.account; pIfsc = p.ifsc; pNote = p.note
                                    pAmt = NativeCore.formatRupees(p.paise)
                                    tab = Tab.PAY
                                    toast(tr("Filled, pay again", "भर गया, फिर से भुगतान करें"))
                                }
                            },
                            onDelete = { pendingDelete = it },
                            onShare = { p -> shareReceipt(context, p, ::tr) },
                            onExport = {
                                val text = payments.joinToString("\n") { paymentExportLine(it, ::tr) }
                                    .ifBlank { tr("No payments yet.", "अभी कुछ नहीं।") }
                                shareText(context, text)
                            }
                        )
                        Tab.SETTINGS -> SettingsScreen(
                            tr = ::tr,
                            hindi = hindi,
                            onHindi = { hindi = it; store.setStr("lang", if (it) "hi" else "en") },
                            elder = elder,
                            onElder = { elder = it; store.setBool("elder", it) },
                            payerName = payerName,
                            onPayerName = { payerName = it; store.setStr("name", it) },
                            voiceEnabled = voiceEnabled,
                            onVoiceEnabled = {
                                voiceEnabled = it
                                store.setBool("voice_enabled", it)
                                if (it) speak(5000, true)
                            },
                            voiceLang = voiceLang,
                            onVoiceLang = { voiceLang = it; store.setStr("voice_lang", it) },
                            onVoiceTest = {
                                val was = voiceEnabled
                                voiceEnabled = true
                                speak(5000, true)
                                voiceEnabled = was
                            },
                            setup = setup,
                            onSetup = { updateSetup(it) },
                            myQrName = myQrName, onMyQrName = { myQrName = it; store.setStr("myqr_name", it) },
                            myQrVpa = myQrVpa, onMyQrVpa = { myQrVpa = it; store.setStr("myqr_vpa", it) },
                            myQrAmt = myQrAmt, onMyQrAmt = { myQrAmt = it; store.setStr("myqr_amt", it) },
                            successSound = successSound,
                            onSuccessSound = { successSound = it; store.setStr("success_sound", it); if (it == "chime" || it == "coins") playTone(it) },
                            tapSound = tapSound,
                            onTapSound = { tapSound = it; store.setStr("tap_sound", it); if (it != "off") playTone(it) },
                            reduceBlur = reduceBlur,
                            onReduceBlur = { reduceBlur = it; store.setBool("reduce_blur", it) },
                            reduceMotion = reduceMotion,
                            onReduceMotion = { reduceMotion = it; store.setBool("reduce_motion", it) },
                            onNotify = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else toast(tr("Notifications are on", "नोटिफ़िकेशन चालू हैं"))
                            },
                            onBackup = { backupCreateUri = Uri.parse("content://openpay/backup.json"); backupCreateLauncher.launch("openpay-backup.json") },
                            onRestore = { backupOpenLauncher.launch(arrayOf("application/json", "text/plain")) },
                            onClear = { confirmClear = true }
                        )
                    }
                }
            }

            if (pendingDelete != null) {
                AlertDialog(
                    onDismissRequest = { pendingDelete = null },
                    title = { Text(tr("Delete this transaction?", "यह लेन-देन हटाएँ?")) },
                    text = { Text(tr("This removes the local record only. It does not affect your bank.", "यह केवल स्थानीय रिकॉर्ड हटाएगा। बैंक पर असर नहीं पड़ेगा।")) },
                    confirmButton = {
                        TextButton(onClick = {
                            persistPayments(payments.filterNot { it === pendingDelete })
                            pendingDelete = null
                        }) { Text(tr("Delete", "हटाएँ")) }
                    },
                    dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(tr("Cancel", "रद्द करें")) } }
                )
            }
            if (pendingRestore != null) {
                AlertDialog(
                    onDismissRequest = { pendingRestore = null },
                    title = { Text(tr("Restore backup?", "बैकअप पुनर्स्थापित करें?")) },
                    text = { Text(tr("Replace the history and settings in this browser with the backup?", "इस ब्राउज़र के इतिहास और सेटिंग्स को बैकअप से बदलें?")) },
                    confirmButton = {
                        TextButton(onClick = {
                            val ok = store.restoreBackup(pendingRestore!!)
                            pendingRestore = null
                            if (ok) {
                                payments = store.loadPayments()
                                payees = store.loadPayees("payees")
                                favourites = store.loadPayees("favourites")
                                setup = store.loadSetup()
                                toast(tr("Restored", "पुनर्स्थापित किया गया"))
                            } else toast(tr("Not a backup file", "यह बैकअप फ़ाइल नहीं है"))
                        }) { Text(tr("Restore", "पुनर्स्थापित करें")) }
                    },
                    dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(tr("Cancel", "रद्द करें")) } }
                )
            }
            if (confirmClear) {
                AlertDialog(
                    onDismissRequest = { confirmClear = false },
                    title = { Text(tr("Clear this browser?", "इस ब्राउज़र को साफ़ करें?")) },
                    text = { Text(tr("This permanently deletes your transaction history and resets all offline settings.", "यह आपका लेन-देन इतिहास स्थायी रूप से हटाएगा और सभी ऑफ़लाइन सेटिंग्स रीसेट करेगा।")) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmClear = false
                            store.clearAll()
                            payments = emptyList(); payees = emptyList(); favourites = emptyList()
                            setup = SetupPrefs(); payerName = ""; myQrName = ""; myQrVpa = ""; myQrAmt = ""
                            pName = ""; pVpa = ""; pPhone = ""; pAccount = ""; pIfsc = ""; pAmt = ""; pNote = ""
                            toast(tr("Local data cleared", "स्थानीय डेटा साफ़ किया गया"))
                        }) { Text(tr("Wipe everything", "सब मिटाएँ")) }
                    },
                    dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("Cancel", "रद्द करें")) } }
                )
            }
        }
    }
}

private val Tab.labelEn: String
    get() = when (this) { Tab.PAY -> "Pay"; Tab.RECHARGE -> "Recharge"; Tab.HISTORY -> "History"; Tab.SETTINGS -> "Settings" }
private val Tab.labelHi: String
    get() = when (this) { Tab.PAY -> "भुगतान"; Tab.RECHARGE -> "रिचार्ज"; Tab.HISTORY -> "इतिहास"; Tab.SETTINGS -> "सेटिंग्स" }

private fun samePayee(a: PayeeRecord, b: PayeeRecord): Boolean {
    return when {
        b.vpa.isNotBlank() -> a.vpa == b.vpa
        b.phone.isNotBlank() -> a.phone == b.phone
        b.account.isNotBlank() -> a.account == b.account
        else -> a.name == b.name
    }
}

private fun openIntent(context: Context, intent: Intent) {
    try { context.startActivity(intent) } catch (e: Exception) { Toast.makeText(context, "No app found", Toast.LENGTH_SHORT).show() }
}

private fun dialNumber(context: Context, number: String) {
    openIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.replace("#", "%23"))))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    openIntent(context, Intent.createChooser(intent, "Share"))
}

private fun shareReceipt(context: Context, p: PaymentRecord, tr: (String, String) -> String) {
    val text = "${dateLabel(p.at, false)} · ${tr("Rs ", "₹ ")}${NativeCore.formatRupees(p.paise)} · " +
        "${p.displayName()} · ${p.rail} · ${p.state}" + if (p.utr.isNotBlank()) " · UTR ${p.utr}" else ""
    shareText(context, text)
}

private fun paymentExportLine(p: PaymentRecord, tr: (String, String) -> String): String {
    val amount = tr("Rs ", "₹ ") + NativeCore.formatRupees(p.paise)
    return "${dateLabel(p.at, false)} · $amount · ${p.displayName()} · ${p.rail} · ${p.state}" +
        (if (p.utr.isNotBlank()) " · UTR ${p.utr}" else "") +
        (if (p.ifsc.isNotBlank()) " · IFSC ${p.ifsc}" else "") +
        (if (p.note.isNotBlank()) " · Note: ${p.note}" else "")
}

private fun myQrPayload(name: String, vpa: String, amount: String): String? {
    val cleanVpa = vpa.trim()
    if (!Regex("^[^\\s@]+@[^\\s@]+$").matches(cleanVpa)) return null
    val payload = StringBuilder("upi://pay?pa=").append(Uri.encode(cleanVpa))
    if (name.isNotBlank()) payload.append("&pn=").append(Uri.encode(name.trim()))
    if (NativeCore.validAmountText(amount)) payload.append("&am=").append(amount.trim())
    payload.append("&cu=INR&tn=").append(Uri.encode("OpenPay"))
    return payload.toString()
}

private fun myQrBitmap(name: String, vpa: String, amount: String): Bitmap? {
    val payload = myQrPayload(name, vpa, amount) ?: return null
    return try {
        val matrix = MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 512, 512)
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        for (x in 0 until 512) for (y in 0 until 512) {
            bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
        bmp
    } catch (e: Exception) { null }
}

private fun shareQrImage(context: Context, bitmap: Bitmap) {
    try {
        val dir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
        val file = File(dir, "openpay-qr.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "org.openpay.app.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        openIntent(context, Intent.createChooser(intent, "Share QR"))
    } catch (e: Exception) {
        Toast.makeText(context, "Could not share QR", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
                  keyboard: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(value = value, onValueChange = onChange, singleLine = true,
            keyboardOptions = keyboard, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

/** ZXing has no Bitmap source in the core artifact; this is the ~15-line version. */
private class BitmapLuminance(bitmap: Bitmap) : LuminanceSource(bitmap.width, bitmap.height) {
    private val pixels = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }
    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        val out = if (row != null && row.size >= width) row else ByteArray(width)
        for (x in 0 until width) out[x] = luminance(pixels[y * width + x])
        return out
    }
    override fun getMatrix(): ByteArray = ByteArray(width * height) { luminance(pixels[it]) }
    private fun luminance(p: Int): Byte {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return ((r * 299 + g * 587 + b * 114) / 1000).toByte()
    }
}

private data class PayDraft(
    val name: String, val vpa: String, val phone: String, val account: String,
    val ifsc: String, val amount: String, val note: String
)

@Composable
private fun PayScreen(
    tr: (String, String) -> String,
    online: Boolean, carrierJio: Boolean, onCarrierToggle: () -> Unit,
    name: String, onName: (String) -> Unit,
    vpa: String, onVpa: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    account: String, onAccount: (String) -> Unit,
    ifsc: String, onIfsc: (String) -> Unit,
    amount: String, onAmount: (String) -> Unit,
    note: String, onNote: (String) -> Unit,
    payees: List<PayeeRecord>, favourites: List<PayeeRecord>,
    onSaveFavourite: () -> Unit,
    onPickPayee: (PayeeRecord) -> Unit,
    onScan: () -> Unit, onImportImage: () -> Unit, onPickContact: () -> Unit,
    onPay: (PayDraft, NativeCore.Rail) -> Unit
) {
    val context = LocalContext.current
    val accountValid = NativeCore.validAccount(account) && NativeCore.validIfsc(ifsc)
    var rail = NativeCore.pickRail(online, carrierJio, vpa, phone, accountValid)
    val paise = NativeCore.amountPaise(amount)
    var capNote = ""
    if (rail == NativeCore.Rail.USSD && paise != null && paise > 500_000) {
        if (NativeCore.validMobile(phone)) rail = NativeCore.Rail.IVR
        else { rail = NativeCore.Rail.NONE; capNote = tr("*99# is capped at Rs 5,000 per payment. Add a valid phone for 123Pay, lower the amount, or wait for data.", "*99# की सीमा प्रति भुगतान ₹5,000 है। 123Pay के लिए मान्य फ़ोन जोड़ें, रक़म घटाएँ, या डेटा का इंतज़ार करें।") }
    }
    val railLabel = when (rail) {
        NativeCore.Rail.INTENT -> tr("UPI app · online", "UPI ऐप · ऑनलाइन")
        NativeCore.Rail.USSD -> tr("USSD *99# · needs signal · you finish in the carrier menu", "USSD *99# · सिग्नल चाहिए · बाकी कैरियर मेन्यू में करें")
        NativeCore.Rail.IVR -> tr("123Pay IVR · call 08045163666", "123Pay IVR · 08045163666 पर कॉल करें")
        NativeCore.Rail.NONE -> tr("Add a UPI ID, phone, or account + IFSC", "UPI ID, फ़ोन, या खाता + IFSC जोड़ें")
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onScan, modifier = Modifier.weight(1f)) { Text(tr("Scan QR", "QR स्कैन करें")) }
            OutlinedButton(onClick = onImportImage, modifier = Modifier.weight(1f)) { Text(tr("QR image", "QR तस्वीर")) }
            OutlinedButton(onClick = onPickContact, modifier = Modifier.weight(1f)) { Text(tr("Contact", "कॉन्टैक्ट")) }
        }
        Text(if (online) tr("Online", "ऑनलाइन") else tr("Offline", "ऑफ़लाइन") + " · " + railLabel, style = MaterialTheme.typography.bodyMedium)
        if (capNote.isNotBlank()) Text(capNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        if (accountValid && vpa.isBlank() && phone.isBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("Bank-linked SIM: *99# → Send Money → Account + IFSC → account number, IFSC and amount, then your UPI PIN in the carrier dialog.", "बैंक से जुड़ी SIM: *99# → Send Money → Account + IFSC → खाता नंबर, IFSC और रक़म, फिर कैरियर डायलॉग में UPI PIN।"))
                }
            }
        }
        Section(tr("Who are you paying?", "किसे भुगतान कर रहे हैं?")) {
            Field(tr("Name (optional)", "नाम (वैकल्पिक)"), name, onName)
            Field(tr("UPI ID / VPA", "UPI ID / VPA"), vpa, onVpa)
            Field(tr("Mobile number", "मोबाइल नंबर"), phone, onPhone, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Field(tr("Account number (for *99#)", "खाता नंबर (*99# के लिए)"), account, onAccount, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            Field(tr("IFSC", "IFSC"), ifsc, onIfsc)
            OutlinedButton(onClick = onSaveFavourite) { Text(tr("Save as favourite", "पसंदीदा सहेजें")) }
            if (favourites.isNotEmpty()) {
                Text(tr("Favourites", "पसंदीदा"), style = MaterialTheme.typography.labelLarge)
                favourites.forEach { f ->
                    TextButton(onClick = { onPickPayee(f) }) { Text(f.displayName()) }
                    Spacer(Modifier.height(2.dp))
                }
            }
            if (payees.isNotEmpty()) {
                Text(tr("Recently paid", "हाल में भुगतान किए"), style = MaterialTheme.typography.labelLarge)
                payees.forEach { f ->
                    TextButton(onClick = { onPickPayee(f) }) { Text(f.displayName()) }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
        Section(tr("Amount", "रक़म")) {
            Field(tr("Amount in rupees", "रुपयों में रक़म"), amount, onAmount, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Field(tr("Note (optional)", "नोट (वैकल्पिक)"), note, onNote)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = carrierJio, onCheckedChange = { onCarrierToggle() })
                Text(tr("My SIM is Jio (no USSD)", "मेरी SIM Jio है (USSD नहीं)"))
            }
            val canPay = rail != NativeCore.Rail.NONE && paise != null
            Button(
                onClick = {
                    val draft = PayDraft(name.trim(), vpa.trim(), NativeCore.mobileDigits(phone),
                        NativeCore.digits(account), ifsc.trim().uppercase(Locale.US), amount.trim(), note.trim())
                    onPay(draft, rail)
                    when (rail) {
                        NativeCore.Rail.INTENT -> openIntent(context, Intent(Intent.ACTION_VIEW,
                            Uri.parse(NativeCore.upiIntentUri(draft.vpa, draft.name, draft.amount, draft.note))))
                        NativeCore.Rail.USSD -> dialNumber(context, "*99#")
                        NativeCore.Rail.IVR -> {
                            val tel = NativeCore.ivrTel(draft.phone, draft.amount)
                            if (tel == null) Toast.makeText(context, tr("123Pay needs whole rupees. Remove paise and try again.", "123Pay को पूरे रुपये चाहिए। पैसे हटाकर फिर कोशिश करें।"), Toast.LENGTH_LONG).show()
                            else dialNumber(context, tel.removePrefix("tel:"))
                        }
                        NativeCore.Rail.NONE -> Unit
                    }
                },
                enabled = canPay,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text(tr("Pay", "भुगतान करें")) }
            Text(tr("OpenPay never asks for your PIN and never moves money. Your PIN stays in your bank/UPI app. Check the bank SMS after paying to confirm.", "OpenPay कभी PIN नहीं मांगता और पैसा नहीं हिलाता। PIN आपके बैंक/UPI ऐप में रहता है। पुष्टि के लिए भुगतान के बाद बैंक SMS देखें।"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RechargeScreen(
    tr: (String, String) -> String,
    onSms: (String, String) -> Unit,
    onDial: (String) -> Unit
) {
    var operator by remember { mutableStateOf(NativeCore.RechargeOperator.JIO) }
    var amount by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var regAccount by rememberSaveable { mutableStateOf("") }
    var otp by rememberSaveable { mutableStateOf("") }
    var axisLast6 by rememberSaveable { mutableStateOf("") }
    var axisOp by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    fun sms(h: NativeCore.Handoff.Sms?, ok: String) {
        if (h == null) { result = tr("Check the details and try again.", "विवरण जांचकर फिर कोशिश करें।"); return }
        result = ok + " " + tr("Step", "चरण") + " ${h.step}/${h.steps}"
        onSms(h.target, h.body)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(tr("Recharge is a handoff: OpenPay composes the SMS/call; your bank settles it.", "रिचार्ज हैंडऑफ़ है: OpenPay SMS/कॉल तैयार करता है; बैंक भुगतान करता है।"), style = MaterialTheme.typography.bodyMedium)
        if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodyMedium)
        Section(tr("Operator", "ऑपरेटर")) {
            Text(operator.label, style = MaterialTheme.typography.titleSmall)
            NativeCore.RechargeOperator.entries.forEach { op ->
                FilterChip(selected = operator == op, onClick = { operator = op }, label = { Text(op.label) })
                Spacer(Modifier.height(4.dp))
            }
        }
        Section(tr("SBI Quick (up to Rs 700)", "SBI Quick (₹700 तक)")) {
            Field(tr("Account number to register (once)", "पंजीकरण खाता नंबर (एक बार)"), regAccount, { regAccount = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = { sms(NativeCore.sbiRegister(regAccount), tr("Registration SMS ready:", "पंजीकरण SMS तैयार:")) }) {
                Text(tr("Register account by SMS", "SMS से खाता पंजीकृत करें"))
            }
            Field(tr("Amount in rupees", "रुपयों में रक़म"), amount, { amount = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = { sms(NativeCore.sbiStep1(operator, amount.toIntOrNull() ?: -1).also {
                if (it == null) result = tr("SBI Quick allows Rs 1-700 per recharge.", "SBI Quick प्रति रिचार्ज ₹1-700 देता है।")
            }, tr("Recharge SMS ready:", "रिचार्ज SMS तैयार:")) }) { Text(tr("Send recharge SMS", "रिचार्ज SMS भेजें")) }
            Field(tr("6-digit OTP from bank SMS", "बैंक SMS का 6-अंकीय OTP"), otp, { otp = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = { sms(NativeCore.sbiStep2(otp), tr("Confirmation SMS ready:", "पुष्टि SMS तैयार:")) }) {
                Text(tr("Confirm with OTP", "OTP से पुष्टि करें"))
            }
        }
        Section(tr("Axis Bank SMS (no app needed)", "Axis Bank SMS (ऐप की ज़रूरत नहीं)")) {
            Field(tr("Mobile number to recharge", "रिचार्ज नंबर"), phone, { phone = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Field(tr("Operator code (e.g. AIR, JIO, VI)", "ऑपरेटर कोड (जैसे AIR, JIO, VI)"), axisOp, { axisOp = it })
            Field(tr("Last 6 digits of Axis account", "Axis खाते के अंतिम 6 अंक"), axisLast6, { axisLast6 = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = {
                sms(NativeCore.axis(phone, axisOp, amount.toIntOrNull() ?: -1, axisLast6), tr("Axis SMS ready:", "Axis SMS तैयार:"))
            }) { Text(tr("Compose Axis SMS", "Axis SMS तैयार करें")) }
        }
        Section(tr("UPI 123Pay IVR & operator self-service", "UPI 123Pay IVR और ऑपरेटर self-service")) {
            Button(onClick = { onDial(NativeCore.UPI_123PAY_NUMBER) }) { Text(tr("Call 08045163666 (123Pay)", "08045163666 डायल करें (123Pay)")) }
            NativeCore.RechargeOperator.entries.forEach { op ->
                val code = NativeCore.selfService(op)
                if (code is NativeCore.Handoff.Dial) {
                    OutlinedButton(onClick = { onDial(code.number) }) { Text("${op.label}: ${code.number}") }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Text(tr("Jio has no USSD code. Use the MyJio app, or call the 1299 IVR and pick recharge.", "Jio का कोई USSD कोड नहीं है। MyJio ऐप इस्तेमाल करें, या 1299 IVR पर कॉल कर रिचार्ज चुनें।"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HistoryScreen(
    tr: (String, String) -> String,
    payments: List<PaymentRecord>,
    search: String, onSearch: (String) -> Unit,
    filter: String, onFilter: (String) -> Unit,
    smsText: String, onSmsText: (String) -> Unit,
    smsResult: String, onMatchSms: () -> Unit,
    recvName: String, onRecvName: (String) -> Unit,
    recvAmt: String, onRecvAmt: (String) -> Unit,
    recvUtr: String, onRecvUtr: (String) -> Unit,
    onAddReceived: () -> Unit,
    onTogglePaid: (PaymentRecord) -> Unit,
    onReuse: (PaymentRecord) -> Unit,
    onDelete: (PaymentRecord) -> Unit,
    onShare: (PaymentRecord) -> Unit,
    onExport: () -> Unit
) {
    val filtered = payments.filter { p ->
        val matchesFilter = when (filter) {
            "sent" -> p.effectiveDir() == "sent"
            "received" -> p.effectiveDir() == "received"
            "pending" -> p.state == "pending"
            "paid" -> p.state == "paid"
            else -> true
        }
        val q = search.trim().lowercase(Locale.US)
        val matchesSearch = q.isEmpty() || p.displayName().lowercase(Locale.US).contains(q) ||
            p.vpa.lowercase(Locale.US).contains(q) || p.phone.contains(q) ||
            p.utr.contains(q) || p.note.lowercase(Locale.US).contains(q)
        matchesFilter && matchesSearch
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Section(tr("Log a payment you received", "प्राप्त भुगतान दर्ज करें")) {
            Field(tr("From (optional)", "किससे (वैकल्पिक)"), recvName, onRecvName)
            Field(tr("Amount received", "प्राप्त रक़म"), recvAmt, onRecvAmt, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Field(tr("UTR (optional, 12 digits)", "UTR (वैकल्पिक, 12 अंक)"), recvUtr, onRecvUtr, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = onAddReceived) { Text(tr("Add received payment", "प्राप्त भुगतान जोड़ें")) }
        }
        Section(tr("Confirm from bank SMS", "बैंक SMS से पुष्टि करें")) {
            Text(tr("Paste the full bank SMS. Nothing leaves this phone.", "पूरा बैंक SMS पेस्ट करें। कुछ भी इस फ़ोन से बाहर नहीं जाता।"), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value = smsText, onValueChange = onSmsText, label = { Text(tr("Bank SMS", "बैंक SMS")) },
                modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(onClick = onMatchSms) { Text(tr("Match & mark paid", "मिलाकर भुगतान चिह्नित करें")) }
            if (smsResult.isNotBlank()) Text(smsResult, style = MaterialTheme.typography.bodyMedium)
        }
        Section(tr("Transactions", "लेन-देन")) {
            Field(tr("Search", "खोजें"), search, onSearch)
            ChoiceRow(listOf(
                "all" to tr("All", "सभी"), "sent" to tr("Sent", "भेजे"),
                "received" to tr("Received", "प्राप्त"), "pending" to tr("Pending", "लंबित"),
                "paid" to tr("Paid", "भुगतान")
            ), filter, onFilter)
            if (filtered.isEmpty()) Text(tr("No payments yet.", "अभी कोई भुगतान नहीं।"), style = MaterialTheme.typography.bodyMedium)
            filtered.forEach { p ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${p.displayName().ifBlank { tr("Payment", "भुगतान") }} · ₹${NativeCore.formatRupees(p.paise)}", style = MaterialTheme.typography.titleSmall)
                        Text("${dateLabel(p.at, false)} · ${p.rail} · ${p.state}" + if (p.utr.isNotBlank()) " · UTR ${p.utr}" else "", style = MaterialTheme.typography.bodySmall)
                        if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onTogglePaid(p) }) { Text(if (p.state == "paid") tr("Mark pending", "लंबित करें") else tr("Mark paid", "भुगतान चिह्नित करें")) }
                            TextButton(onClick = { onReuse(p) }) { Text(tr("Reuse", "फिर उपयोग")) }
                            TextButton(onClick = { onShare(p) }) { Text(tr("Share", "साझा करें")) }
                            TextButton(onClick = { onDelete(p) }) { Text(tr("Delete", "हटाएँ")) }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            OutlinedButton(onClick = onExport) { Text(tr("Export history (share)", "इतिहास निर्यात करें")) }
        }
    }
}

@Composable
private fun SettingsScreen(
    tr: (String, String) -> String,
    hindi: Boolean, onHindi: (Boolean) -> Unit,
    elder: Boolean, onElder: (Boolean) -> Unit,
    payerName: String, onPayerName: (String) -> Unit,
    voiceEnabled: Boolean, onVoiceEnabled: (Boolean) -> Unit,
    voiceLang: String, onVoiceLang: (String) -> Unit,
    onVoiceTest: () -> Unit,
    setup: SetupPrefs, onSetup: (SetupPrefs) -> Unit,
    myQrName: String, onMyQrName: (String) -> Unit,
    myQrVpa: String, onMyQrVpa: (String) -> Unit,
    myQrAmt: String, onMyQrAmt: (String) -> Unit,
    successSound: String, onSuccessSound: (String) -> Unit,
    tapSound: String, onTapSound: (String) -> Unit,
    reduceBlur: Boolean, onReduceBlur: (Boolean) -> Unit,
    reduceMotion: Boolean, onReduceMotion: (Boolean) -> Unit,
    onNotify: () -> Unit,
    onBackup: () -> Unit, onRestore: () -> Unit, onClear: () -> Unit
) {
    val context = LocalContext.current
    var bBank by remember { mutableStateOf(setup.bank) }
    var bPrimary by remember { mutableStateOf(setup.primary) }
    var bSecondary by remember { mutableStateOf(setup.secondary) }
    var bDual by remember { mutableStateOf(setup.dual) }
    var bUssd by remember { mutableStateOf(setup.ussdWorks) }
    var bIvr by remember { mutableStateOf(setup.ivrWorks) }
    val qrBitmap = remember(myQrName, myQrVpa, myQrAmt) { myQrBitmap(myQrName, myQrVpa, myQrAmt) }
    val qrSave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null && qrBitmap != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { qrBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                Toast.makeText(context, tr("QR code saved", "QR कोड सहेजा गया"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, tr("QR save failed", "QR सहेजना विफल"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    @Composable
    fun toggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Section(tr("Language & text size", "भाषा और अक्षर आकार")) {
            toggleRow(tr("Hindi", "हिंदी"), hindi, onHindi)
            toggleRow(tr("Elder text (larger)", "बड़े अक्षर (बुजुर्ग)"), elder, onElder)
            toggleRow(tr("Reduce transparency effects", "पारदर्शिता प्रभाव घटाएँ"), reduceBlur, onReduceBlur)
            toggleRow(tr("Reduce motion", "गति घटाएँ"), reduceMotion, onReduceMotion)
        }
        Section(tr("Your name (optional)", "आपका नाम (वैकल्पिक)")) {
            Field(tr("Payer name for UPI requests", "UPI अनुरोध के लिए नाम"), payerName, onPayerName)
        }
        Section(tr("Voice announcements", "आवाज़ घोषणाएँ")) {
            toggleRow(tr("Announce received amounts aloud", "प्राप्त रक़म बोलकर सुनाएँ"), voiceEnabled, onVoiceEnabled)
            ChoiceRow(listOf("auto" to tr("Auto", "स्वतः"), "en-IN" to "English", "hi-IN" to "हिंदी", "mr-IN" to "मराठी"), voiceLang, onVoiceLang)
            OutlinedButton(onClick = onVoiceTest) { Text(tr("Test voice", "आवाज़ परीक्षण")) }
        }
        Section(tr("Bank & SIM setup", "बैंक और SIM सेटअप")) {
            Field(tr("Bank (e.g. SBI)", "बैंक (जैसे SBI)"), bBank, { bBank = it })
            Field(tr("Primary SIM (jio or other)", "मुख्य SIM (jio या other)"), bPrimary, { bPrimary = it })
            Field(tr("Secondary SIM (optional)", "दूसरी SIM (वैकल्पिक)"), bSecondary, { bSecondary = it })
            toggleRow(tr("Dual SIM phone", "दो SIM वाला फ़ोन"), bDual, { bDual = it })
            toggleRow(tr("*99# works on this phone", "*99# इस फ़ोन पर चलता है"), bUssd, { bUssd = it })
            toggleRow(tr("123Pay IVR works", "123Pay IVR चलता है"), bIvr, { bIvr = it })
            Button(onClick = { onSetup(SetupPrefs(bBank.trim(), bPrimary.trim().lowercase(Locale.US), bSecondary.trim(), bDual, bUssd, bIvr)) }) {
                Text(tr("Save setup", "सेटअप सहेजें"))
            }
        }
        Section(tr("My QR code", "मेरा QR कोड")) {
            Field(tr("Name on QR (optional)", "QR पर नाम (वैकल्पिक)"), myQrName, onMyQrName)
            Field(tr("Your UPI ID", "आपका UPI ID"), myQrVpa, onMyQrVpa)
            Field(tr("Fixed amount (optional)", "निश्चित रक़म (वैकल्पिक)"), myQrAmt, onMyQrAmt, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (qrBitmap != null) {
                Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = tr("Your OpenPay QR code", "आपका OpenPay QR कोड"),
                    modifier = Modifier.size(220.dp).fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { shareQrImage(context, qrBitmap) }) { Text(tr("Share QR", "QR साझा करें")) }
                    OutlinedButton(onClick = { qrSave.launch("openpay-qr.png") }) { Text(tr("Save QR", "QR सहेजें")) }
                }
            } else {
                Text(tr("Enter a valid UPI ID to see your QR.", "अपना QR देखने के लिए मान्य UPI ID डालें।"), style = MaterialTheme.typography.bodySmall)
            }
        }
        Section(tr("Sounds", "आवाज़ें")) {
            Text(tr("On payment", "भुगतान पर"), style = MaterialTheme.typography.labelLarge)
            ChoiceRow(listOf("voice" to tr("Voice", "आवाज़"), "off" to tr("Off", "बंद"), "chime" to "Chime", "coins" to "Coins"), successSound, onSuccessSound)
            Text(tr("On tap", "टैप पर"), style = MaterialTheme.typography.labelLarge)
            ChoiceRow(listOf("off" to tr("Off", "बंद"), "click" to "Click", "pop" to "Pop", "coins" to "Coins", "chime" to "Chime"), tapSound, onTapSound)
            OutlinedButton(onClick = onNotify) { Text(tr("Notification permission", "नोटिफ़िकेशन अनुमति")) }
        }
        Section(tr("Backup & privacy", "बैकअप और निजता")) {
            Text(tr("Everything stays on this phone. Export a private backup to keep your history.", "सब कुछ इसी फ़ोन में रहता है। इतिहास रखने के लिए निजी बैकअप निर्यात करें।"), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onBackup) { Text(tr("Download backup (JSON)", "बैकअप डाउनलोड करें (JSON)")) }
            OutlinedButton(onClick = onRestore) { Text(tr("Restore backup", "बैकअप पुनर्स्थापित करें")) }
            Button(onClick = onClear) { Text(tr("Clear local data", "स्थानीय डेटा साफ़ करें")) }
        }
    }
}
