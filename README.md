# Armancarts UPI bridge

A small Android app that reads UPI credit notifications from PhonePe / PhonePe Business /
Paytm Business on the merchant's own phone and forwards them to the Armancarts payment service,
so an order is marked paid within seconds of the money arriving.

No root. No bank login. No accessibility abuse. It uses the standard
`NotificationListenerService` the user grants in Android settings, and nothing leaves the phone
except the notification title and text, the posting app's package name, the post time, the amount
parsed from the text, and the UTR when one is present — signed with a shared secret you paste in
the app.

This repository exists only to build the APK on GitHub's free runners. The server side is not
here.

## Build

Actions → `build-apk` → Run workflow, or just push. The debug APK is attached to the run as
`armancarts-upi-bridge-debug`.

Locally: `gradle assembleDebug` (JDK 17, Android SDK 34) → `app/build/outputs/apk/debug/app-debug.apk`.

## Set up on the phone

1. Install the APK.
2. Server endpoint: `https://<your-payment-service-host>/api/notify`.
3. Shared secret: the bridge secret from the admin panel.
4. Apps to watch (one package per line):
   * `com.phonepe.app.business` — PhonePe Business
   * `com.phonepe.app` — PhonePe
   * `com.paytm.business` — Paytm for Business
5. Grant notification access: Android Settings → Notifications → Device & app notifications →
   allow "Armancarts UPI bridge".
6. Tap "Send test ping". The admin panel's "Connect your phone" card then shows the last contact.

The service is rebound by the system after a reboot as long as notification access is granted.
To switch it off, revoke notification access or clear the watched apps list.

## Filters

Forwarded only when the package is watched, the text contains an amount
`(?i)(₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)`, and it reads like money coming in:
`(?i)\b(received|received from|credited|credit|deposited|payment received|money received|you have received)\b`
or a title matching `(?i)\b(payment received|received|credited|credit|money received|deposit)\b`.
Outflows (`debited|debit|sent|paid to|withdrawn|withdrawal|failed|declined|reversed|refund`) are
dropped unless a credit word is also present.

## Caveats

* Notification wording changes between app versions. If a credit stops matching, nothing is
  marked paid rather than something wrong — the admin panel keeps a manual "Money received".
* Android may delay notifications in deep doze, so a payment can take a few seconds longer.
* Failed posts are queued locally (last 50) and retried on the next notification, ping or app open.
