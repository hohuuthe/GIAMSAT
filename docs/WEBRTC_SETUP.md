# Setup GIAMSAT WebRTC MVP (0.2.1)

1. A deployed signaling service was confirmed healthy on 2026-12-20: `https://congviec.huuthe87.workers.dev/health` responds `{"service":"giamsat-signaling","status":"ok"}`.
2. The Android app defaults to `https://congviec.huuthe87.workers.dev` on both devices. For a new Cloudflare account/Worker follow [signaling/README.md](../signaling/README.md).
3. Build and install the same Android APK on two **owned** devices (Android 8+).
4. On the old phone choose Camera Station, paste server URL, allow camera, and click "Bắt đầu chia sẻ camera".
5. While the Camera Station app remains visible, scan its QR from Controller using the new phone.
6. On the new phone paste the same server URL, click "Xem camera trực tiếp".
7. Monitor status; the video is carried peer to peer over WebRTC if ICE succeeds. Stop on either phone to end the session.
8. This prototype intentionally stops the camera on lifecycle ON_STOP; it is **not** hidden/background surveillance.

The pairing token is cryptographically random and expires for new joins 10 minutes after station registration. It is **not** a permanent account/device credential. One viewer is allowed per session. Do not share the QR publicly.

Limitations: no TURN configured, so some NAT/mobile combinations cannot connect. No sign-in or persistent device enrollment; a bearer QR token authorizes a single short session. For production, add authenticated pairing, TURN relay, access logs, session expiration, and a user-visible foreground service.

GitHub repository source and CI artifacts do not deploy the Cloudflare signaling service; Cloudflare authorization is a separate step.
