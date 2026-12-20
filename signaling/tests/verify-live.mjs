import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";

const server = "wss://congviec.huuthe87.workers.dev";
const token = randomBytes(16).toString("base64url");
const sockets = [];

function connect(role) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(`${server}/ws/${token}/${role}`);
    const state = { ws, messages: [], waiters: [] };
    sockets.push(ws);
    ws.addEventListener("message", (event) => {
      let value;
      try { value = JSON.parse(event.data); } catch { return; }
      state.messages.push(value);
      for (const wait of [...state.waiters]) {
        if (wait.type === value.type) {
          clearTimeout(wait.timer);
          state.waiters.splice(state.waiters.indexOf(wait), 1);
          wait.resolve(value);
        }
      }
    });
    ws.addEventListener("open", () => resolve(state), { once: true });
    ws.addEventListener("error", () => reject(new Error(`Could not connect WebSocket: ${role}`)), { once: true });
    setTimeout(() => { if (ws.readyState === WebSocket.CONNECTING) reject(new Error("Handshake timeout: " + role)); }, 12000).unref();
  });
}

function waitMessage(state, type) {
  const existing = state.messages.find(msg => msg.type === type);
  if (existing) return Promise.resolve(existing);
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error("Timed out waiting for " + type)), 12000);
    timer.unref();
    state.waiters.push({ type, resolve, timer });
  });
}

try {
  const station = await connect("station");
  await waitMessage(station, "ready");
  const viewer = await connect("viewer");
  await waitMessage(viewer, "ready");
  await waitMessage(station, "peer-joined");

  station.ws.send(JSON.stringify({ type: "offer", sdp: "v=0\\nGIAMSAT-signaling-smoke-test" }));
  const offer = await waitMessage(viewer, "offer");
  assert.match(offer.sdp, /GIAMSAT-signaling-smoke-test/);

  viewer.ws.send(JSON.stringify({ type: "answer", sdp: "v=0\\nGIAMSAT-answer-smoke-test" }));
  const answer = await waitMessage(station, "answer");
  assert.match(answer.sdp, /GIAMSAT-answer-smoke-test/);

  const candidate = { sdpMid: "0", sdpMLineIndex: 0, sdp: "candidate:1 1 udp 100 0.0.0.0 1 typ host" };
  station.ws.send(JSON.stringify({ type: "candidate", candidate }));
  const relayedCandidate = await waitMessage(viewer, "candidate");
  assert.equal(relayedCandidate.candidate.sdp, candidate.sdp);

  console.log("PASS: Station/viewer pairing and SDP/ICE relay via WebSocket");
} finally {
  sockets.forEach(ws => { try { ws.close(); } catch {} });
}
