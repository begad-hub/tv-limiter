# TV Speed Limiter

This repository contains the original Android TV UI prototype and traffic-shaping profiles for a working VPN engine.

## Important: do not use the original prototype APK as a traffic limiter

The Kotlin `ThrottleVpnService` in this repository is not a complete packet-forwarding VPN. A TUN file descriptor must be connected to a real userspace TCP/UDP network stack. Simply reading packets from TUN and writing them back does not forward them to the internet. The original APK is therefore a **non-functional prototype** and must not be used to route the TV's live internet traffic.

## Android TV home-screen shortcut

The app includes a separate **NetLimiter** launcher tile that opens the installed `com.elbhoty.netlimiter` app. It does not modify NetLimiter or add automatic VPN connection.

## Working-engine route: sing-box-extended

The profiles in `config/` are designed for the SFA Android client built with [sing-box-extended](https://github.com/shtorm-7/sing-box-extended). That fork documents a bandwidth-limiter outbound supporting TCP and UDP, and publishes Android APK builds. Each profile uses a direct outbound (no paid or remote proxy server), a TUN inbound, and a global bidirectional cap.

### Available speed profiles

| Profile file | Configured rate |
|---|---:|
| `tv-2mbps-sing-box-extended.json` | `250KB/s` ≈ 2 Mbps |
| `tv-4mbps-sing-box-extended.json` | `500KB/s` ≈ 4 Mbps |
| `tv-6mbps-sing-box-extended.json` | `750KB/s` ≈ 6 Mbps |

- `strategy: global` shares one limiter across all routed flows.
- `mode: bidirectional` shapes both upload and download.
- Private LAN ranges are excluded so local devices and router management remain reachable.
- Rates use decimal units: 1 KB = 1,000 bytes and 1 Mbps = 1,000,000 bits/second.

### How to use a profile

1. On the Google TV, open SFA Extended.
2. Add/import the desired JSON profile from its raw GitHub URL. For example:
   - 2 Mbps: `https://raw.githubusercontent.com/begad-hub/tv-limiter/main/config/tv-2mbps-sing-box-extended.json`
   - 4 Mbps: `https://raw.githubusercontent.com/begad-hub/tv-limiter/main/config/tv-4mbps-sing-box-extended.json`
   - 6 Mbps: `https://raw.githubusercontent.com/begad-hub/tv-limiter/main/config/tv-6mbps-sing-box-extended.json`
3. Select the profile you want and start the VPN. Android will show its VPN permission prompt if needed.
4. Verify the TV can browse and stream, then measure throughput over a sustained download. Check both download and upload.

**Important:** These are average rate limiters with a small burst allowance, not strict per-packet ceilings. Brief speed-test spikes can occur. The 2 Mbps profile has been reported working on the user's TV; the 4 and 6 Mbps profiles still need device testing. If VPN startup breaks internet access, stop the VPN from SFA or Android VPN settings.

## Building the custom app

The GitHub Actions workflow currently builds the original UI prototype only. It does **not** embed sing-box-extended, so its APK is not yet a working speed limiter. Integrating the engine into our own branded D-pad UI is the remaining development step.

## Build status

GitHub Actions builds a debug APK for compile checks. A successful build proves only that the Android source compiles; it does not prove VPN forwarding or rate limiting.
