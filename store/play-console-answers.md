# Play Console answers for SSHnell

Answers for the "App content" section (Policy and programs > App content) and related forms. Based on the app
as built: no analytics, no ads, no account, all user data stays on the device, purchases through Google Play.

## Privacy policy
https://gauravk-in.github.io/sshnell/privacy-policy.html (GitHub Pages from docs/ on main).

## App access
"All functionality is available without special access". SSHnell has no login of its own; the reviewer can add any
SSH server they control. If Google asks for test credentials, you can offer a throwaway test server, but it's not required.

## Ads
No, the app does not contain ads.

## Content rating (IARC questionnaire)
- Category: **All Other App Types** (utility / productivity / tools).
- Violence, sexuality, language, controlled substances, gambling: **No** to all.
- Does the app let users interact or exchange content with other users? **No**. (SSHnell connects only to servers the user
  owns or configures; it has no chat, social or sharing features.)
- Does the app share the user's current physical location with other users? **No**.
- Does the app allow users to purchase digital goods? **Yes** (one-time in-app purchase).
- Is the app a web browser or search engine? **No**.
Expected result: Everyone / PEGI 3 / USK 0, with an "In-app purchases" notice.

## Target audience and content
- Target age groups: **18 and over** (optionally also 16-17). Do not select under-13 groups: that brings in the Families policy.
- Could the app unintentionally appeal to children? **No**.

## News app
No.

## Data safety
- Does your app collect or share any of the required user data types? **No**.
  Rationale: Google's definition of "collect" is data transmitted off the device to you (the developer) or third parties.
  SSHnell stores hosts, keys and history only on the device and sends terminal traffic only to servers the user chose,
  which Google treats as user-initiated transfer, not collection. Google Play Billing handles purchases; Google's own
  processing is not declared by the developer.
- Is all user data encrypted in transit? Not applicable when nothing is collected (if the form asks: **Yes**, SSH is encrypted).
- Do you provide a way for users to request that their data is deleted? Not applicable (no data collected; uninstalling deletes everything).
- Result shown on the listing: "No data collected", "No data shared with third parties".

## Government apps / Financial features / Health
No / None / No.

## Foreground service permissions (Policy > App content > Foreground service permissions)
The app declares `FOREGROUND_SERVICE_SPECIAL_USE` for `SessionService`.
- Feature: keeps user-initiated interactive SSH terminal sessions connected while the app is in the background.
- Why it must start immediately and can't be paused: an SSH session is a live TCP connection; if the process is
  frozen the server drops it and the user loses running work (editors, long commands, tmux attach).
- User impact if deferred: disconnection of the user's open terminal sessions.
- Video: record a 20-30 s screen capture: connect to a host, switch to another app, show the "SSHnell: 1 session active"
  notification, return and show the session still connected. Upload it unlisted (e.g. YouTube) and paste the link.

## Advertising ID
The app does not use the advertising ID (no AD_ID permission). Answer **No**.

## In-app products
One-time product `sshnell_pro` (see listing.md). Activate it before testing purchases.
