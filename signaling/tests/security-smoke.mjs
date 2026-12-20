import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";

const base = "wss://congviec.huuthe87.workers.dev";
const token = randomBytes(16).toString("base64url");
const sockets = [];

function open(role) {
  return new Promise((resolve, reject) => {
    const socket = new WebSocket(base + "/ws/" + token + "/" + role);
    sockets.push(socket);
    const timer = setTimeout(() => reject(new Error("Handshake timed out for " + role)), 12000);
    socket.addEventListener("open", () => { clearTimeout(timer); resolve(socket); }, { once: true });
    socket.addEventListener("error", () => {
      clearTimeout(timer); reject(new Error("Handshake rejected for " + role));
    }, { once: true });
  });
}

async function rejected(role) {
  try {
    await open(role);
    throw new Error("Unexpected extra " + role + " connected");
  } catch (error) {
    assert.match(error.message, /Handshake rejected/);
  }
}

function waitForClose(socket) {
  if (socket.readyState === WebSocket.CLOSED) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error("Viewer not closed when Station stopped")), 8000);
    socket.addEventListener("close", () => { clearTimeout(timer); resolve(); }, { once: true });
  });
}

try {
  await rejected("viewer"); // No Station: reject.
  const station = await open("station");
  await rejected("station"); // Only one Station per token.
  const viewer = await open("viewer");
  await rejected("viewer"); // Only one Viewer per token.
  const closeViewer = waitForClose(viewer);
  station.close(1000, "Station owner stopped sharing");
  await closeViewer;
  console.log("PASS: Viewer-before-station, duplicate role and Station-stop revocation protections");
} finally {
  for (const ws of sockets) { try { ws.close(); } catch {} }
}
