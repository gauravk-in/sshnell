# Signing

No keys live in this repository (it's public). Three cases:

| Build | Key | Where it comes from |
| --- | --- | --- |
| Google Play (`release.yml`) | **Upload key** | Secrets `SSHNELL_UPLOAD_KEYSTORE_B64`, `SSHNELL_UPLOAD_KEYSTORE_PASSWORD`, `SSHNELL_UPLOAD_KEY_ALIAS`, `SSHNELL_UPLOAD_KEY_PASSWORD`. Google re-signs with the app signing key (Play App Signing). The build refuses to run without it. |
| Sideload APKs (`build.yml`) | Your personal sideload key | Secrets `SSHNELL_KEYSTORE_B64`, `SSHNELL_KEYSTORE_PASSWORD`, `SSHNELL_KEY_ALIAS`, `SSHNELL_KEY_PASSWORD`. Without them CI signs with a throwaway debug key, so each APK can't update the previous one. |
| Local builds / forks | `signing/sshnell-sideload.jks` if present (git-ignored), else the debug key | |

Create a key with `keytool -genkeypair -v -keystore NAME.jks -alias ALIAS -keyalg RSA -keysize 4096 -validity 10000`,
and store `base64 -w0 NAME.jks` (macOS: `base64 -i NAME.jks`) as the `_B64` secret.

The old sideload key that used to be committed here is in the git history, so treat it as public and don't reuse it.
