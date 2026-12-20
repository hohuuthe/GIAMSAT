# GIAMSAT Signaling — Cloudflare Worker + Durable Object

The signaling service relays **WebRTC offer/answer/ICE only**; it does not ingest or store video. WebRTC DTLS-SRTP protects the media stream.

## Deploy once
1. Run `cd signaling && npm install && npx wrangler login`.
2. Run `npm run deploy`, select or create the Cloudflare Workers account.
3. Copy the generated **https://...workers.dev** URL.
4. On both Android phones, paste the same address (the app converts it to wss).

Deploy is **not** automatic with GitHub by default: Cloudflare account authorization is required, and no Cloudflare secret should ever be added to the public repository.

## Pairing MVP
- Station taps "Start sharing" **while the app is visible**; this generates a cryptographically random 128-bit room token.
- Station displays the token and QR code; viewer enters/scans the token on another phone.
- Viewer can join the room for up to 10 minutes after the station connects.
- Only one station and one viewer per token. Station disconnect revokes that session.
- No permanent device enrollment or background capture in this MVP.

## Network limitations
The Android client uses a public STUN server for network discovery. Cellular/CGNAT and symmetric NAT may fail without a TURN relay. Configure authenticated TURN credentials in a future secure backend **before** production release. Do not hardcode permanent TURN secrets in APK.

## Security limitations
The token is a bearer secret shared by QR or a trusted channel; keep it private. For production, add authenticated accounts, signed short-lived join grants, device approval/deny, stronger rate limits, access logs, and server-side key rotation.
