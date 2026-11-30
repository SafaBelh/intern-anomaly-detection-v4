// Standalone "external ERP" demo harness for AnomalyIQ widgets.
//
// It plays the role of a customer ERP (e.g. AskGo / GroundTruth-INAMI): it OWNS an RSA private
// key, signs a short-lived widget JWT, and serves a page that embeds the AnomalyIQ web components.

import http from "node:http";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));

// ── Config (override with env vars) ─────────────────────────────────────────
const BACKEND = new URL(process.env.ANOMALY_API_BASE || "http://localhost:8080"); // AnomalyIQ backend origin
const WIDGETS_BASE = "/api/widgets";        // widget API base (same-origin via the proxy below)
const ISSUER = process.env.WIDGET_ISSUER || "inamigt";          // must equal the connector's authentication.issuer
const AUDIENCE = "anomalyiq-widgets";       // fixed by WidgetTokenService.WIDGET_AUDIENCE
const EXTERNAL_ID = process.env.WIDGET_EXTERNAL_ID || "inamigt"; // the tenant's external id linked to the connector
const SCOPES = ["alerts:read", "alerts:feedback", "anomalies:read", "score:read"];
const TTL_MINUTES = 9;                       // must stay under the backend's WIDGET_TOKEN_MAX_LIFETIME_MINUTES (10)
const PORT = Number(process.env.PORT || 5500);
const KEY_DIR = path.join(HERE, "keys");

// ── Keypair ──────────────────────────────────────────────────────────────────
// FIXED demo keypair, committed in keys/. Its public key is already baked into the
// askgo + GroundTruth-INAMI connectors, so you NEVER re-paste a key: the demo signs
// with this same private key on every clone / in Docker. (A real ERP would generate
// and guard its own private key; this one is a demo fixture on purpose.)
// If keys/ is somehow missing, we regenerate — but then you'd have to update the
// connectors' publicKey once, which is exactly the churn committing the keys avoids.
function loadOrCreateKeys() {
  const priv = path.join(KEY_DIR, "private.pem");
  const pub = path.join(KEY_DIR, "public.pem");
  if (fs.existsSync(priv) && fs.existsSync(pub)) {
    return { privateKey: fs.readFileSync(priv, "utf8"), publicKey: fs.readFileSync(pub, "utf8") };
  }
  console.warn("WARN: keys/ missing — generating a NEW keypair. Paste the printed public key\n" +
               "into the connector once, or restore the committed keys/ to avoid this.");
  const { publicKey, privateKey } = crypto.generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  });
  fs.mkdirSync(KEY_DIR, { recursive: true });
  fs.writeFileSync(priv, privateKey);
  fs.writeFileSync(pub, publicKey);
  console.log("New public key (paste into the connector's authentication.publicKey once):\n" + publicKey);
  return { publicKey, privateKey };
}

// ── JWT (RS256) ──────────────────────────────────────────────────────────────
const b64url = (input) => Buffer.from(input).toString("base64url");

function signWidgetJwt(privateKey) {
  const now = Math.floor(Date.now() / 1000);
  const header = { alg: "RS256", typ: "JWT" };
  const payload = {
    iss: ISSUER,
    aud: AUDIENCE,
    externalId: EXTERNAL_ID,
    scope: SCOPES.join(" "),
    iat: now,
    exp: now + TTL_MINUTES * 60,
  };
  const signingInput = `${b64url(JSON.stringify(header))}.${b64url(JSON.stringify(payload))}`;
  const signature = crypto.sign("RSA-SHA256", Buffer.from(signingInput), privateKey);
  return `${signingInput}.${b64url(signature)}`;
}

// ── Reverse proxy: browser → this harness → AnomalyIQ backend (same origin) ──
function proxyToBackend(req, res) {
  const upstream = http.request(
    {
      protocol: BACKEND.protocol,
      hostname: BACKEND.hostname,
      port: BACKEND.port || (BACKEND.protocol === "https:" ? 443 : 80),
      path: req.url,
      method: req.method,
      headers: { ...req.headers, host: BACKEND.host },
    },
    (upstreamRes) => {
      res.writeHead(upstreamRes.statusCode || 502, upstreamRes.headers);
      upstreamRes.pipe(res);
    },
  );
  upstream.on("error", (err) => {
    res.writeHead(502, { "Content-Type": "text/plain" });
    res.end(`Backend unreachable at ${BACKEND.origin}: ${err.message}\nStart the AnomalyIQ backend first.`);
  });
  req.pipe(upstream);
}

const { privateKey } = loadOrCreateKeys();
const demoHtml = fs.readFileSync(path.join(HERE, "demo.html"), "utf8");

const server = http.createServer((req, res) => {
  const url = (req.url || "/").split("?")[0];
  if (url === "/" || url === "/index.html") {
    res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
    res.end(demoHtml);
  } else if (url === "/token") {
    // A fresh, short-lived JWT on every load — like the ERP minting one per page render.
    res.writeHead(200, { "Content-Type": "text/plain" });
    res.end(signWidgetJwt(privateKey));
  } else if (url.startsWith("/api/")) {
    proxyToBackend(req, res);
  } else {
    res.writeHead(404, { "Content-Type": "text/plain" });
    res.end("Not found");
  }
});

server.listen(PORT, () => {
  console.log("\n=== AnomalyIQ widget demo — external ERP harness ===\n");
  console.log(`Demo page : http://localhost:${PORT}`);
  console.log(`Proxying  : /api/*  ->  ${BACKEND.origin}/api/*`);
  console.log(`JWT       : iss="${ISSUER}"  aud="${AUDIENCE}"  externalId="${EXTERNAL_ID}"  scope="${SCOPES.join(" ")}"  ttl=${TTL_MINUTES}m\n`);
  console.log("This demo signs with the FIXED committed key (keys/). Its public key is already in the");
  console.log("askgo + GroundTruth-INAMI connectors — no pasting needed. Just deploy the tenant + pipeline.");
  console.log("Test askgo instead of INAMI with:  WIDGET_ISSUER=askgo WIDGET_EXTERNAL_ID=inami node sign-and-serve.mjs\n");
});
