# SSHnell launch checklist

Everything in the repo is ready for Google Play: target API 36, Play Billing 8, signed AAB workflow, listing text,
privacy policy, Play Console answers and store images (store/). These steps need you, because they involve your
Google account, money, identity or private keys.

## 0. Before making the repo public
- The old sideload signing key was committed in earlier history. It's removed from the tree now; treat it as public.
  For sideload APKs from CI, create a new key and add it as the `SSHNELL_KEYSTORE_*` secrets (see signing/README.md).
- LICENSE (GPL-3.0) is in place; THIRD_PARTY_NOTICES.md covers the Apache-2.0 Termux code.

## 1. Google Play developer account (one time)
1. Sign up at https://play.google.com/console/signup with the Google account you want to own the app.
   Pick **Personal** (or Organization if you publish as a company; that needs a D-U-N-S number).
2. Pay the one-time USD 25 registration fee.
3. Complete identity verification (government ID) and verify your contact email and phone number.
4. Personal accounts created after Nov 2023 must run a **closed test with at least 12 testers for 14 days in a row**
   before production access is granted. Plan for this (friends, colleagues; they need Google accounts and must opt in).

## 2. Payments profile (needed to sell SSHnell Pro)
Play Console > Settings > Payments profile: create/link a payments profile (merchant account) with your address,
bank account for payouts and tax info. Until this exists you can't create the paid in-app product.

## 3. Upload key (keep it secret, back it up)
On your own computer (needs a JDK, which includes keytool):

    keytool -genkeypair -v -keystore sshnell-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000

Back the file and passwords up somewhere safe (password manager). Then add 4 repository secrets in
GitHub > Settings > Secrets and variables > Actions:

| Secret | Value |
| --- | --- |
| `SSHNELL_UPLOAD_KEYSTORE_B64` | output of `base64 -w0 sshnell-upload.jks` (macOS: `base64 -i sshnell-upload.jks`) |
| `SSHNELL_UPLOAD_KEYSTORE_PASSWORD` | keystore password |
| `SSHNELL_UPLOAD_KEY_ALIAS` | `upload` |
| `SSHNELL_UPLOAD_KEY_PASSWORD` | key password |

Never sign Play uploads with the sideload key. The release workflow only accepts the upload-key secrets.

## 4. Build the bundle
GitHub > Actions > **Play release (AAB)** > Run workflow (or push a tag `v1.0.0`). Download the `SSHnell-play-bundle`
artifact (`SSHnell-1.0.0-<code>.aab`).

## 5. Create the app in Play Console
1. Create app: name "SSHnell: SSH Terminal", default language English, App, Free, accept the declarations.
2. Accept **Play App Signing** (Google keeps the app signing key; your upload key signs uploads).
3. Main store listing: paste from `store/listing.md`, upload `icon_512.png`, `feature_graphic_1024x500.png` and the
   `phone_*.png` screenshots.
4. App content: fill in from `store/play-console-answers.md`. Host the privacy policy first (see below).
5. Monetize > Products > One-time products: create `sshnell_pro` ("SSHnell Pro"), set the price, **activate** it.
   (The product can only be created after the first AAB that includes Billing has been uploaded to any track.)

## 6. Privacy policy hosting
Replace SUPPORT_EMAIL in `store/privacy-policy.html` with the support address you want public, then host it at a
public URL: your own website, GitHub Pages, or any static host. Put the URL in the store listing and App content.

## 7. Testing tracks
1. Internal testing: upload the AAB, add yourself as tester, install from the opt-in link, buy Pro with a
   **license tester** account (Settings > License testing) so you aren't charged.
2. Closed testing: invite 12+ testers, keep it running 14 days, collect feedback.
3. Apply for production access (Dashboard), answer the questions about your test, then roll out to production.

## 8. Optional: automatic uploads from CI
Create a Google Cloud service account with access to your Play developer account (Users and permissions > Invite >
service account e-mail, "Release to testing tracks"), download its JSON key and store it as the
`PLAY_SERVICE_ACCOUNT_JSON` secret. The release workflow then uploads every bundle to internal testing.
The very first bundle must be uploaded by hand.

## Notes
- The Play-installed app and the sideload APKs from CI have different signatures. Uninstall one before installing the other.
- versionCode = 100 + number of commits on the built branch, so it always increases. versionName is in gradle.properties.
