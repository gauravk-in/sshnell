# Third-party notices

## Terminal emulator core
`app/src/main/java/com/termux/terminal/*` and `app/src/main/java/com/termux/view/TerminalRenderer.java`
are vendored from the [Termux](https://github.com/termux/termux-app) `terminal-emulator` and
`terminal-view` libraries (tag v0.118.0), which derive from
[Android-Terminal-Emulator](https://github.com/jackpal/Android-Terminal-Emulator) and are licensed under the
[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
SSHnell modifications: `TerminalSessionClient` reduced to the callbacks the emulator uses; a public
`getFontLineSpacingAndAscent()` accessor added to `TerminalRenderer`. Termux's local-process `TerminalSession`
and JNI code are not included.

## Libraries
- [sshj](https://github.com/hierynomus/sshj) - Apache 2.0
- [Bouncy Castle](https://www.bouncycastle.org/) - MIT-style Bouncy Castle licence
- AndroidX / Jetpack Compose / Glance - Apache 2.0
