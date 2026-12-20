// WebRTC SDP/ICE relay only. The server never records or receives camera media.
// A 128-bit random room token is a temporary bearer secret; do not log it.
const TOKEN_RE = /^[A-Za-z0-9_-]{22}$/;
const MAX_SIGNAL_BYTES = 160000;
const JOIN_WINDOW_MS = 10 * 60 * 1000;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/health") {
      return Response.json({ service: "giamsat-signaling", status: "ok", protocol: "0.3.0" });
    }
    const match = /^\/ws\/([A-Za-z0-9_-]{22})\/(station|viewer)$/.exec(url.pathname);
    if (!match || request.method !== "GET" ||
        request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("Use /health or a valid WebSocket room", { status: 400 });
    }
    const [, token, role] = match;
    if (!TOKEN_RE.test(token)) return new Response("Invalid room", { status: 400 });
    const id = env.ROOMS.idFromName(token);
    const room = env.ROOMS.get(id);
    return room.fetch(new Request("https://room.internal/connect?role=" + role, request));
  }
};

export class SignalingRoom {
  constructor(ctx, env) { this.ctx = ctx; this.env = env; }

  clients() {
    return this.ctx.getWebSockets().filter(ws => ws.readyState === WebSocket.OPEN);
  }

  find(role) {
    return this.clients().find(ws => ws.deserializeAttachment()?.role === role);
  }

  async fetch(request) {
    const role = new URL(request.url).searchParams.get("role");
    if (!["station", "viewer"].includes(role)) return new Response("Invalid role", { status: 400 });
    if (this.find(role)) return new Response("Role already connected", { status: 409 });
    const now = Date.now();
    if (role === "viewer") {
      if (!this.find("station")) return new Response("Station has not started sharing", { status: 409 });
      const expires = await this.ctx.storage.get("joinExpiresAt");
      if (!expires || now >= expires) return new Response("Pairing window expired", { status: 410 });
    } else {
      await this.ctx.storage.put("joinExpiresAt", now + JOIN_WINDOW_MS);
    }
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server);
    server.serializeAttachment({ role, rateSecond: 0, rateCount: 0 });
    server.send(JSON.stringify({ type: "ready", role }));
    if (role === "viewer") {
      this.find("station")?.send(JSON.stringify({ type: "peer-joined" }));
    }
    return new Response(null, { status: 101, webSocket: client });
  }

  webSocketMessage(ws, message) {
    if (typeof message !== "string" || message.length > MAX_SIGNAL_BYTES) {
      ws.close(1009, "Invalid payload");
      return;
    }
    const attachment = ws.deserializeAttachment();
    if (!attachment) { ws.close(1008, "Not authorized"); return; }
    const currentSecond = Math.floor(Date.now() / 1000);
    if (attachment.rateSecond !== currentSecond) {
      attachment.rateSecond = currentSecond;
      attachment.rateCount = 0;
    }
    attachment.rateCount += 1;
    ws.serializeAttachment(attachment);
    if (attachment.rateCount > 100) { ws.close(1008, "Rate limit"); return; }
    let body;
    try { body = JSON.parse(message); } catch { return; }
    if (!body || typeof body !== "object") return;
    const type = body.type;
    if (type === "leave") {
      // An explicit owner STOP must revoke the viewer immediately, even if a
      // network close event is delayed by WebSocket hibernation.
      if (attachment.role === "station") {
        const viewer = this.find("viewer");
        if (viewer) {
          try { viewer.send(JSON.stringify({ type: "session-ended" })); } catch {}
          try { viewer.close(1000, "Station ended the session"); } catch {}
        }
      } else {
        const station = this.find("station");
        if (station) {
          try { station.send(JSON.stringify({ type: "peer-left" })); } catch {}
        }
      }
      try { ws.close(1000, "Session left"); } catch {}
      return;
    }
    if (!["offer", "answer", "candidate"].includes(type)) return;
    if (type === "offer" && attachment.role !== "station") return;
    if (type === "answer" && attachment.role !== "viewer") return;
    if (type === "candidate" &&
        (!body.candidate || typeof body.candidate !== "object")) return;
    if (["offer", "answer"].includes(type) &&
        (typeof body.sdp !== "string" || body.sdp.length > 130000)) return;
    const target = this.find(attachment.role === "station" ? "viewer" : "station");
    if (target) target.send(JSON.stringify(body));
  }

  webSocketClose(ws, code, reason, wasClean) {
    const role = ws.deserializeAttachment()?.role;
    if (role === "station") {
      const viewer = this.find("viewer");
      if (viewer) {
        try { viewer.send(JSON.stringify({ type: "session-ended" })); } catch {}
        try { viewer.close(1000, "Station stopped sharing"); } catch {}
      }
    } else if (role === "viewer") {
      this.find("station")?.send(JSON.stringify({ type: "peer-left" }));
    }
    try {
      if (code >= 1000 && code <= 4999 && ![1004,1005,1006,1015].includes(code)) {
        ws.close(code, reason || "Closed");
      } else { ws.close(); }
    } catch {}
  }

  webSocketError(ws, error) {
    try { ws.close(1011, "WebSocket error"); } catch {}
  }
}
