# TV Speed Limiter

This repository contains the original Android TV UI prototype and a traffic-shaping profile for a working VPN engine.

## Important: do not use the original prototype APK as a traffic limiter

The Kotlin `ThrottleVpnService` in this repository is not a complete packet-forwarding VPN. A TUN file descriptor must be connected to a real userspace TCP/UDP network stack. Simply reading packets from TUN and writing them back does not forward them to the internet. The original APK is therefore a **non-functional prototype** and must not be used to route the TV's live internet traffic.

## Working-engine route: sing-box-extended

The profile at `config/tv-2mbps-sing-box-extended.json` is designed for the SFA Android client built with [sing-box-extended](https://github.com/shtorm-7/sing-box-extended). That fork documents a bandwidth-limiter outbound supporting TCP and UDP, and publishes Android APK builds. The profile uses a direct outbound (no paid or remote proxy server), a TUN inbound, and a global bidirectional cap.

### 2 Mbps profile

- `speed: 250KB` = 250,000 bytes/second, approximately 2 megabits/second.
- `strategy: global` shares one limiter across all routed flows.
- `mode: bidirectional` shapes both upload and download.
- Private LAN ranges are excluded so local devices and router management remain reachable.

### How to test it

1. On the Google TV, install the universal SFA Extended APK from the [upstream release](https://github.com/shtorm-7/sing-box-extended/releases/tag/v1.14.10-extended-2.7.6). This is a third-party open-source client, not the custom TV Speed Limiter app.
2. In SFA Extended, create/import a local sing-box JSON profile and use the contents of `config/tv-2mbps-sing-box-extended.json`.
3. Start the VPN only after checking the profile is accepted. Android will show its VPN permission prompt.
4. Verify the TV can browse and stream, then measure throughput over a sustained download. Check both download and upload.

**Important:** The 2 Mbps limiter is an average rate limiter with a small burst allowance, not a strict per-packet ceiling. A brief speed-test spike can occur. Do not treat this profile as proven on your TV until the actual device test succeeds. If VPN startup breaks internet access, stop the VPN from SFA or Android VPN settings.

## Building the custom app

The GitHub Actions workflow currently builds the original UI prototype only. It does **not** embed sing-box-extended, so its APK is not yet a working speed limiter. Integrating the engine into our own branded D-pad UI is the remaining development step.

## Build status

GitHub Actions builds a debug APK for compile checks. A successful build proves only that the Android source compiles; it does not prove VPN forwarding or rate limiting.
