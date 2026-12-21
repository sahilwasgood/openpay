# Supplied APK static security review

Scope: the user-supplied `Zeronet UPI v1.0.13.apks` bundle from Google Drive (15,386,721 bytes; SHA-256 `a9a2f1ae80923ab959f14fd378bc6e25d607f40aa350f878f8bf60b3acfd8394`). This was a static, clean-room review only. The APK was not installed or run, and no code, branding, assets, or proprietary implementation from it were copied into OpenPay.

## Identity mismatch

- Bundle package: `com.zeronet.mojahidx.in`, version `1.0.13` (code 18), min SDK 29, target SDK 36.
- The public website advertises package `com.offlinepay.app` and version 2.1.0, so this supplied v1.0.13 bundle is not necessarily the current website build.
- Most app classes remain under `com.flowpay.app`, consistent with a Flowpay-derived/rebranded build rather than an independently named codebase.
- Signing certificate is Google's Android signing identity. That is consistent with Play app signing, but it does not by itself prove publisher identity.

## Sensitive permissions

The manifest requests:

- `CALL_PHONE`, `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`
- `RECEIVE_SMS`
- `READ_CONTACTS`
- `CAMERA`
- `SYSTEM_ALERT_WINDOW`
- `USE_BIOMETRIC`
- `MODIFY_AUDIO_SETTINGS`, `VIBRATE`, `POST_NOTIFICATIONS`
- Play licence checking

Most align with the advertised offline-payment design, but SMS, contacts, phone state, and especially overlay permission are high-impact. A malicious or compromised build with those permissions could phish or observe activity, so the permission set should be treated as sensitive even though no malicious behaviour was established statically.

## Components

- Launcher: `com.flowpay.app.MainActivity`
- Other activities: setup, test configuration, QR scanner, payment result, transaction history, settings, bank selection, pay-contact
- Service: `com.flowpay.app.services.CallOverlayService` (not exported)
- Receiver: `com.flowpay.app.receivers.SimpleSMSReceiver` for `SMS_RECEIVED`, exported but guarded by `BROADCAST_SMS`
- Providers are not exported
- PairIP licence-check activity/classes are present

No accessibility-service component was found in the manifest. Accessibility strings largely come from AndroidX libraries. The overlay permission and call-overlay service are still the main impersonation/phishing surface to scrutinize in any runtime review.

## Data and network indicators

Static strings/classes show:

- `*99*1*3#`, `*99*3#`, and UPI 123Pay number `08045163666`
- SMS transaction parsing/matching while a payment is being confirmed
- Room/SQLCipher (`libsqlcipher.so`), AndroidKeyStore, AES/GCM and biometric APIs
- CameraX/ML Kit-style QR scanning and ZXing classes
- Backup rules exclude the encrypted database, DB key, payment-operation prefs, and general prefs from cloud backup and device transfer

**No `INTERNET` permission is declared.** That materially limits direct exfiltration by the app process. URL strings were limited to the developer domain, NPCI/PNB help pages, Play Store details links, and library/schema URLs. No obvious Firebase, AdMob, Supabase, Mixpanel, Amplitude, AppsFlyer, or similar analytics/advertising SDK namespace was found in the searched strings/classes. This is not proof of absence after obfuscation or dynamic loading.

## Assessment

No smoking-gun malware indicator was established from this static pass: no SMS-sending permission, no device-admin component, no accessibility service, no declared internet permission, and no obvious tracker endpoint. The principal risks are the broad sensitive permission set, overlay capability, SMS interception surface, and the mismatch between the supplied v1.0.13 bundle and the advertised v2.1.0/package. A definitive safety judgement would require dynamic analysis in an isolated emulator with a test account/SIM and network capture, which was not done.

## Clean-room use

User-visible concepts were mapped in `docs/FEATURE_MAP.md` and reimplemented independently where feasible in the PWA. Android-only mechanisms—accessibility automation, overlay windows, SMS broadcast reception, SQLCipher storage, biometric app lock, and SIM-slot enumeration—were not copied.
