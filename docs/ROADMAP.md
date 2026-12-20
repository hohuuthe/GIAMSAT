# HomeGuard AI - Roadmap and QA

## 0.3.0 - Foreground monitoring MVP (source/CI testing, physical QA pending)
- [x] Cloudflare signaling active: https://congviec.huuthe87.workers.dev
- [x] WebSocket pair handshake and SDP/ICE relay tested from GitHub Actions
- [x] Session QR and temporary random pairing code
- [x] Camera Station owner-initiated persistent Foreground Service, prominent notification and STOP action
- [x] Explicit optional microphone permission
- [x] WebRTC DataChannel for two-way chat and camera battery/status
- [x] Station allows/disallows remote front/back camera switching per session; default OFF
- [x] Controller live view, speaker on/off and remote camera switch request
- [x] Station remains active only while owner-started FGS runs; no automatic restart after process death
- [ ] Confirm 0.3.0 build on GitHub Actions
- [ ] Test camera video/audio on two physical phones, same Wi-Fi and cellular
- [ ] Test Android 8/10/12/14/15, permission denial, screen off, loss/reconnect
- [ ] Provision secured TURN for difficult NATs, no static secrets in APK

## Needs for a production security app
- [ ] Persistent signed account/device pairing and server-side authorization (QR is currently a bearer token).
- [ ] TURN credentials minted per-session; robust network retry and connection lifecycle.
- [ ] Session revocation, access logs, device audit, thermal management and alarms.
- [ ] Opt-in video recording/snapshots with private storage and export controls.
- [ ] Consent-based MediaProjection with mandatory Android per-session approval.
- [ ] Signed release APK/AAB with reproducible release pipeline and checksum verification.
- [ ] End-to-end device testing, security review, privacy policy, Android 14+ compliance audit.

No hidden capture, silent remote microphone activation, covert screen sharing, or silent APK installation.
