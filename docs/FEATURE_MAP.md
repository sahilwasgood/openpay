# Feature map

OpenPay is an original, local-first PWA. This map records user-visible capabilities found in public product pages and open-source projects, and how OpenPay implements equivalent behaviour without copying code, branding, assets, or closed-source application internals.

## ZeroNetPay public features

| Capability | OpenPay status |
|---|---|
| Offline UPI over `*99#` USSD | Implemented: direct dial link plus guided carrier steps. A browser cannot drive the carrier dialog itself. |
| UPI 123Pay voice payments | Implemented: pre-keyed DTMF for valid whole-rupee amounts, with a bank-dependent menu caveat. |
| QR scan | Implemented: live camera where `BarcodeDetector` exists, pasted UPI text, and QR image import where supported. |
| Zero PIN storage | Implemented: PIN stays in the UPI app, carrier dialog, or voice call. |
| Manual SIM/carrier choice | Partial: the browser cannot enumerate SIMs or force a SIM. The carrier toggle and guidance tell the user to choose the bank-linked SIM when prompted. |
| Voice payment alerts | Implemented with Web Speech: English, Hindi and Marathi voice options, test button, alerts for logged received payments and confirmed rows. Availability depends on device voices. |
| Balance check | Implemented: `*99*3#` dial link. |
| Account + IFSC transfer | Implemented as a guided `*99#` flow with account and IFSC validation. |
| Bank SMS confirmation | Partial: browsers cannot read SMS. Users can paste a bank SMS and OpenPay matches amount/direction, stores a 12-digit UTR, and marks the pending row paid. |
| Digital passbook | Implemented locally: search, state/direction filters, text export, and print-to-PDF audit view. |
| Encrypted local storage | Partial: history stays in browser local storage. There is no Android SQLCipher database in a PWA. |
| Biometric lock, snapshot blur, root detection | Not implemented: these are Android platform controls and have no equivalent permission in a standard PWA. |
| Cloud backup/sync | Not implemented by design: OpenPay has no account or server. Local JSON backup and restore are provided. |
| Duplicate-payment protection | Implemented: identical pending payee/amount/account within 10 minutes is blocked with a warning, and pending reuse is guarded. |

## Comparable public projects

- **OffPay**: manual mode copies details and opens the dialer; the browser equivalent is the guided USSD link. Its Android accessibility automation is not reproduced in a PWA.
- **Flowpay**: QR-to-USSD and contact-to-123Pay flows, on-screen call guidance, and bank-message matching informed the guided steps and pasted-SMS matcher here. OpenPay does not use an accessibility service.
- **TurantPay, OfflinePay and wazpay**: public descriptions centre on QR parsing, `*99#` dialling, balance checks and guided menus; the feasible browser equivalents are included above.
- **PhonePe UPI 123Pay**: the voice route is represented as a bank-dependent handoff, not a guaranteed recharge menu.

| Bank and SIM setup wizard | Partial: bank, primary/secondary carrier, dual-SIM preference, manual rail-test status, and dialer test links are stored locally. A browser cannot detect SIM slots or silently run a USSD/IVR test. |
| My QR receive profile | Implemented: local name/UPI ID/fixed amount, generated QR, copy, download, and share. |
| Favourites | Implemented: manual favourite payees stored locally, separate from recent payees. |
| Payment notes and rail caps | Implemented: optional note is included in UPI intent links and history; USSD and IVR whole-rupee caps are enforced locally. |
| Success and tap sounds | Implemented with WebAudio tones; off by default except for the selected success feedback. |
| Reduce blur / reduce animation | Implemented as persisted display preferences. |
| Browser permission status and notifications | Implemented as capability/permission status plus optional browser notifications when granted. |
| Receipt share/delete | Implemented from each history row. |

## Explicit non-goals

OpenPay does not hold money, operate a server, read SMS, store PINs, choose a SIM, automate carrier dialogs, or settle transactions. Banks and NPCI rails remain authoritative.
