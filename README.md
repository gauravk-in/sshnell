# SSHnell ⚡

**SSH, schnell.** A fast, clean SSH client for Android, built with Kotlin and Jetpack Compose.

## Features (milestone 1)

- **Hosts**: save servers (password or key auth, port, colour, "run on connect" command). Tap to connect.
  Paste `user@host:port` into the host field and it fills in the rest.
- **Jump hosts**: set "Connect via" on a host to reach it through another saved host (like `ssh -J`). Chains work too,
  and widgets and "install key" use the same route.
- **SSH keys**: generate Ed25519, ECDSA P-256 or RSA 4096 keys, or import OpenSSH/PEM/PuTTY keys (with passphrase).
  Copy or share the public key, or **install it on a host** (`authorized_keys`) in one tap.
- **Encrypted at rest**: hosts, passwords, keys and history live in one AES-256-GCM vault whose key stays in the Android Keystore.
- **Trust on first use**: you confirm each new server's host key fingerprint; a changed key gets a clear warning.
- **Tabs**: as many simultaneous sessions as you like (even several to the same host). Sessions stay connected in the
  background with a notification ("Disconnect all" included).
- **A real terminal**: xterm-256color emulation (vim, htop, tmux, less, mouse wheel), scrollback, pinch-to-zoom.
- **Shortcut keys bar** (one scrollable line): composer toggle, ESC, TAB, sticky CTRL/ALT (tap = once, tap twice = lock),
  auto-repeating arrows, `^C ^D ^Z ^L ^R`, HOME/END/PGUP/PGDN/DEL, `^A ^E ^U ^W` and F1-F12. Symbols come from your phone keyboard.
- **Command bar**: your pinned commands (tap to insert, long-press to run or remove, **+** to add); while typing it switches to
  autocomplete. Both bars can be hidden in Settings or from the terminal menu.
- **Tabs and split screen**: a tab per connection; on foldables, tablets and landscape (600 dp+) split the terminal into two panes.
- **Gestures**: double tap = Tab, two-finger tap = Esc, two-finger swipe left/right = switch tab, two-finger swipe up/down = Up/Down arrows (shell history), vertical drag = scrollback
  (arrow keys/mouse wheel inside vim, less, htop), horizontal drag = move cursor, long press = paste/copy/select.
- **Autocomplete & history**: suggestion chips in the command bar ranked from this host's history, global history, your snippets
  and a dictionary of common commands (git, docker, systemctl, kubectl…). Tap to insert, long-press to run.
  The **✎ composer** gives you a normal text field for long commands, then sends them in one go.
- **Snippets**: saved commands; run them on any host from the Snippets tab.
- **Launcher shortcuts**: long-press the app icon for your recent hosts.

## Widgets

| Widget | What it does |
| --- | --- |
| **Server monitor** | htop-style snapshot: CPU %, load, memory, disk, uptime and the top processes. Refreshes every 15 min, on ⟳, or tap **LIVE** for updates every 3 s for a minute. Tap it to open a terminal on that host. |
| **Quick commands** | Up to six commands for a host. Tap one: it runs over SSH in the background and the output appears in the widget. **>_ open** jumps straight into a live session. |

**Why not a live terminal inside the widget?** Android widgets are drawn by the launcher from static
`RemoteViews` snapshots. They can't receive keyboard input, host a custom view, or redraw many times per second,
and the system throttles background work that tries. So SSHnell does the closest practical things: a monitor that can
go "live" for short bursts, one-tap commands with their output on the home screen, and one-tap entry into a real
session (widget, launcher shortcut or notification).

## Building

CI builds every push to `main` and publishes a pre-release with the APK (see *Releases*). To build locally you need
the Android SDK (API 36) and JDK 17+:

```
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest
```

Stack: Kotlin 2.0, Compose Material 3, [sshj](https://github.com/hierynomus/sshj) + Bouncy Castle, Glance app widgets,
WorkManager. The terminal emulator core is vendored from Termux (Apache 2.0), see `THIRD_PARTY_NOTICES.md`.

## Free and Pro

SSHnell has a very generous free tier: every feature, unlimited sessions, split screen and widgets, with no ads
and no account. **SSHnell Pro** is a small one-time purchase on Google Play that supports development, gets you
priority support and feature requests, and unlocks every future Pro feature (SFTP and other advanced features are
coming); see `app/src/main/java/app/sshnell/billing/Pro.kt`.

## License

SSHnell is free software under the [GNU General Public License v3.0](LICENSE). The vendored Termux terminal code is
Apache 2.0 (see `THIRD_PARTY_NOTICES.md`), which is compatible with GPL-3.0.
