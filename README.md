# TV Speed Limiter (Google TV prototype)

Android TV prototype using Android `VpnService` and a token-bucket rate limiter.

## Build an APK

1. Open the repository's **Actions** tab.
2. Select **Build Android APK**.
3. Choose **Run workflow** (or push a commit to `main`).
4. When the run succeeds, open it and download the `TvSpeedLimiter-debug-apk` artifact. The ZIP contains `app-debug.apk`.

## Important safety limitation

This project is a buildable prototype, **not a working internet traffic shaper**. It does not include a TCP/UDP userspace forwarding engine (such as a properly integrated tun2socks/lwIP relay). A VPN service that captures all traffic without forwarding it correctly can interrupt the TV's internet connection. Do not enable the limiter on a TV expecting it to pass traffic until a relay is implemented and tested.

The APK build only verifies that the Android project compiles; it does not prove that traffic limiting works.