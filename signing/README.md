# Signing

`sshnell-sideload.jks` signs the APKs that CI publishes, so each new build installs over the previous one
without uninstalling. It is only suitable for personal sideloading from this private repository.

Before publishing anywhere public (e.g. Play Store or F-Droid), create a new keystore, store it as the
`SSHNELL_KEYSTORE_B64` (base64), `SSHNELL_KEYSTORE_PASSWORD`, `SSHNELL_KEY_ALIAS` and `SSHNELL_KEY_PASSWORD`
repository secrets, and delete this file. The workflow picks the secret keystore up automatically.
