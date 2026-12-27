# TV Speed Limiter

An Android TV app intended to apply a system-wide upload and download cap through Android's `VpnService`, using an embedded ARM64 build of sing-box-extended.

## Current integration status

The project now contains the first embedded runtime implementation:
- initializes the bundled `libbox` engine;
- requests Android VPN consent from the app screen;
- starts and stops a foreground `VpnService`;
- establishes the Android TUN interface and passes its file descriptor to libbox;
- loads bundled **2, 4 and 6 Mbps** bidirectional limiter profiles;
- remembers the selected profile and can reload it while the service is running.

**This integration is not yet verified on a physical Android TV. Do not assume that traffic is being limited until the APK builds and on-device tests pass.** A successful compile alone cannot prove that DNS, IPv4/IPv6 routing, streaming, upload/download shaping, and profile switching work correctly.

The Android platform adapter currently targets the simple direct-outbound use case and deliberately excludes the app's own package from the VPN so the embedded engine's own network connections do not loop back into its TUN.

## Limiter profiles

The app bundles the following configurations under `app/src/main/assets/`:

| Profile | Rate | Engine speed value |
|---|---:|---:|
| 2 Mbps | 2 Mbps | 250 KB/s |
| 4 Mbps | 4 Mbps | 500 KB/s |
| 6 Mbps | 6 Mbps | 750 KB/s |

The limiter uses the sing-box-extended `bandwidth-limiter` outbound with `strategy: global` and `mode: bidirectional`. It applies to traffic routed through the Android VPN; it is not a router-wide cap for other devices.

## What still needs testing

1. Confirm the app installs and launches from the stock Android TV launcher.
2. Confirm the first-time Android VPN permission prompt appears and the service starts.
3. Verify DNS, IPv4 and IPv6 connectivity while the VPN is active.
4. Measure both upload and download rates against each selected profile.
5. Verify changing profiles reloads the live service without losing connectivity.
6. Verify stop, revoke, app restart and TV reboot recovery.

Automatic boot startup is intentionally not enabled yet; it should only be added after the VPN path is proven reliable on the TV.

## Build and licensing

GitHub Actions builds the pinned `shtorm-7/sing-box-extended` ARM64 `libbox.aar`, validates the reference profiles and builds the Android APK. The engine is GPL-3.0-or-later; distribution must comply with its corresponding-source and notice requirements.
