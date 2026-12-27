# TV Speed Limiter

An Android TV app project intended to apply a system-wide internet bandwidth cap through Android's `VpnService`.

## Current state — prototype only

The app currently provides a TV-friendly profile selector for **2, 4 and 6 Mbps** and remembers the selected profile. It opens its own screen from the stock Android TV launcher.

**The selected profile is not yet enforcing traffic. Do not use this APK as a live VPN limiter.** The current Kotlin `ThrottleVpnService` is only a placeholder. A working VPN must pass packets through a real TCP/UDP userspace network stack; reading packets from the TUN descriptor and writing them back is not internet forwarding.

## Limiter profiles

The `config/` directory contains reference configurations for the [sing-box-extended](https://github.com/shtorm-7/sing-box-extended) engine:

| Profile | Rate |
|---|---:|
| `tv-2mbps-sing-box-extended.json` | 250 KB/s ≈ 2 Mbps |
| `tv-4mbps-sing-box-extended.json` | 500 KB/s ≈ 4 Mbps |
| `tv-6mbps-sing-box-extended.json` | 750 KB/s ≈ 6 Mbps |

The fork documents a bandwidth-limiter outbound supporting TCP and UDP, with global, upload-only, download-only and bidirectional strategies. The reference profiles use a direct outbound, so they do not require a remote proxy server.

These JSON files are currently usable as profiles in a compatible SFA Extended client; they are **not yet connected to this app's UI or VPN service**.

## Embedded-engine integration plan

1. Build the fork's Android `libbox.aar` for the TV's supported CPU ABI(s).
2. Add the Android platform bridge and lifecycle code needed to host libbox from this app's own `VpnService`.
3. Generate the TUN configuration from the selected 2 / 4 / 6 Mbps profile and pass it to libbox.
4. Handle VPN consent, foreground notification, stop/revoke, network changes and boot startup.
5. Verify real traffic on the TV: internet/DNS/IPv4/IPv6, streaming, upload and download caps, profile switching and recovery after reboot.

The embedded engine is based on sing-box-extended. Before distributing an APK containing it, comply with its GPL-3.0-or-later licensing requirements, including providing the corresponding source and notices.

## Build and validation

GitHub Actions currently:
- validates all three reference JSON profiles with the matching sing-box-extended command-line validator;
- compiles the Android UI prototype and uploads an artifact clearly marked **DO NOT USE AS VPN**.

A successful Android build proves only that the UI source compiles. It does not prove VPN forwarding or rate limiting.


## Embedded Android engine build

CI now builds the pinned `sing-box-extended` ARM64 `libbox.aar` and packages it into the Android APK build. This is the native engine dependency only: the app's Android `VpnService` platform bridge and profile-start/stop integration are still in development, so the APK is not yet a functioning traffic limiter.
