"use strict";

const crypto = require("node:crypto");
const fs = require("node:fs/promises");
const http = require("node:http");
const path = require("node:path");

const MAX_BODY_BYTES = 10 * 1024 * 1024;
const UUID = /^[a-f0-9-]{36}$/i;
const LINE_ITEM_CODES = new Set([
  "WTR-MAP", "WTR-DRY", "WTR-CON", "WTR-REM", "WTR-DMO", "DRY-CUT",
  "DRY-RPL", "INS-RPL", "FLR-RMV", "FLR-RPL", "CAB-DET", "CLN-ANT",
]);

function sendJson(response, status, value) {
  const body = JSON.stringify(value);
  response.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "content-length": Buffer.byteLength(body),
    "cache-control": "no-store",
  });
  response.end(body);
}

function readBody(request) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let bytes = 0;
    let oversized = false;
    request.on("data", (chunk) => {
      bytes += chunk.length;
      if (bytes > MAX_BODY_BYTES) {
        oversized = true;
        chunks.length = 0;
        return;
      }
      if (!oversized) chunks.push(chunk);
    });
    request.on("end", () => {
      if (oversized) {
        reject(Object.assign(new Error("Request body exceeds 10 MiB."), { status: 413 }));
        return;
      }
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(Object.assign(new Error("Request body must be valid JSON."), { status: 400 }));
      }
    });
    request.on("error", reject);
  });
}

function validatePayload(payload, idempotencyKey) {
  const job = payload?.job;
  if (!job || typeof job !== "object" || Array.isArray(job)) throw clientError(400, "Missing job object.");
  if (job.schemaVersion !== 1) throw clientError(422, "Unsupported job schemaVersion.");
  if (typeof job.jobId !== "string" || !UUID.test(job.jobId)) throw clientError(422, "Invalid jobId.");
  if (idempotencyKey && idempotencyKey !== job.jobId) throw clientError(422, "Idempotency-Key must equal jobId.");
  if (!Array.isArray(job.observations) || !Array.isArray(job.evidence) || !Array.isArray(job.draftLineItems)) {
    throw clientError(422, "observations, evidence, and draftLineItems must be arrays.");
  }
  if (job.evidence.length > 100 || job.observations.length > 500 || job.draftLineItems.length > 100) {
    throw clientError(422, "Job exceeds record count limits.");
  }
  for (const item of job.draftLineItems) {
    if (!LINE_ITEM_CODES.has(item?.code)) throw clientError(422, `Unknown line item code: ${item?.code}.`);
    if (!Number.isFinite(item.quantity) || item.quantity <= 0) throw clientError(422, "Line item quantity must be positive.");
    if (!Number.isFinite(item.confidence) || item.confidence < 0 || item.confidence > 1) {
      throw clientError(422, "Line item confidence must be between 0 and 1.");
    }
  }
  for (const observation of job.observations) {
    if (!observation || !UUID.test(observation.id) || !["nameplate", "damage", "note"].includes(observation.kind)) {
      throw clientError(422, "Observation has an invalid id or kind.");
    }
  }
  const evidence = payload.evidence;
  if (!Array.isArray(evidence)) throw clientError(422, "evidence attachments must be an array.");
  const ids = new Set(job.evidence.map((item) => item?.id));
  for (const attachment of evidence) {
    if (!attachment || !UUID.test(attachment.id) || !ids.has(attachment.id)) {
      throw clientError(422, "Attachment does not match job evidence.");
    }
    if (!/^[a-f0-9-]{36}\.jpg$/i.test(attachment.fileName)) throw clientError(422, "Invalid evidence file name.");
    if (typeof attachment.base64 !== "string" || attachment.base64.length > 8 * 1024 * 1024) {
      throw clientError(422, "Invalid or oversized evidence image.");
    }
    const bytes = Buffer.from(attachment.base64, "base64");
    const digest = crypto.createHash("sha256").update(bytes).digest("hex");
    if (digest !== attachment.sha256 || digest !== job.evidence.find((item) => item.id === attachment.id)?.sha256) {
      throw clientError(422, "Evidence SHA-256 does not match.");
    }
  }
}

function clientError(status, message) {
  return Object.assign(new Error(message), { status });
}

function tokenMatches(request, expected) {
  if (!expected) return true;
  const authorization = request.headers.authorization || "";
  const received = Buffer.from(authorization.replace(/^Bearer\s+/i, ""));
  const wanted = Buffer.from(expected);
  return received.length === wanted.length && crypto.timingSafeEqual(received, wanted);
}

async function atomicWrite(filePath, data) {
  const temporary = `${filePath}.${process.pid}.${crypto.randomUUID()}.tmp`;
  try {
    await fs.writeFile(temporary, data, { flag: "wx" });
    await fs.rename(temporary, filePath);
  } finally {
    await fs.rm(temporary, { force: true });
  }
}

function createServer({ dataDir = path.resolve(__dirname, "..", "data"), token = "" } = {}) {
  const jobsDir = path.join(dataDir, "jobs");
  const evidenceDir = path.join(dataDir, "evidence");

  return http.createServer(async (request, response) => {
    try {
      await Promise.all([fs.mkdir(jobsDir, { recursive: true }), fs.mkdir(evidenceDir, { recursive: true })]);
      const url = new URL(request.url || "/", "http://localhost");
      if (request.method === "GET" && url.pathname === "/health") {
        sendJson(response, 200, { ok: true, service: "fieldcapture-sync" });
        return;
      }
      if (!tokenMatches(request, token)) {
        sendJson(response, 401, { error: "Unauthorized." });
        return;
      }
      if (request.method === "GET" && url.pathname === "/api/jobs") {
        const files = (await fs.readdir(jobsDir)).filter((name) => name.endsWith(".json")).sort();
        const records = await Promise.all(files.map(async (name) =>
          JSON.parse(await fs.readFile(path.join(jobsDir, name), "utf8"))));
        sendJson(response, 200, { jobs: records });
        return;
      }
      if (request.method === "GET" && url.pathname.startsWith("/api/evidence/")) {
        const [, , , jobId, fileName] = url.pathname.split("/");
        if (!UUID.test(jobId || "") || !/^[a-f0-9-]{36}\.jpg$/i.test(fileName || "")) {
          sendJson(response, 400, { error: "Invalid evidence path." });
          return;
        }
        const record = JSON.parse(await fs.readFile(path.join(jobsDir, `${jobId}.json`), "utf8"));
        if (!record.evidence.some((item) => item.fileName === fileName)) {
          sendJson(response, 404, { error: "Evidence not found." });
          return;
        }
        const image = await fs.readFile(path.join(evidenceDir, `${jobId}_${fileName}`));
        response.writeHead(200, { "content-type": "image/jpeg", "content-length": image.length });
        response.end(image);
        return;
      }
      if (request.method === "POST" && url.pathname === "/api/jobs") {
        if (!String(request.headers["content-type"] || "").startsWith("application/json")) {
          sendJson(response, 415, { error: "Content-Type must be application/json." });
          return;
        }
        const payload = await readBody(request);
        validatePayload(payload, request.headers["idempotency-key"]);
        const jobPath = path.join(jobsDir, `${payload.job.jobId}.json`);
        try {
          await fs.access(jobPath);
          sendJson(response, 200, { jobId: payload.job.jobId, alreadyStored: true });
          return;
        } catch (error) {
          if (error.code !== "ENOENT") throw error;
        }
        for (const attachment of payload.evidence) {
          const bytes = Buffer.from(attachment.base64, "base64");
          await atomicWrite(path.join(evidenceDir, `${payload.job.jobId}_${attachment.fileName}`), bytes);
        }
        await atomicWrite(jobPath, JSON.stringify({
          ...payload.job,
          receivedAt: new Date().toISOString(),
        }, null, 2));
        sendJson(response, 201, { jobId: payload.job.jobId, alreadyStored: false });
        return;
      }
      sendJson(response, 404, { error: "Route not found." });
    } catch (error) {
      if (!response.headersSent && !response.destroyed) {
        sendJson(response, error.status || 500, {
          error: error.status ? error.message : "Request failed; see server log.",
        });
      }
      if (!error.status) console.error("FieldCapture request failed:", error);
    }
  });
}

if (require.main === module) {
  const envFile = path.resolve(process.cwd(), ".env");
  try {
    const contents = require("node:fs").readFileSync(envFile, "utf8");
    for (const line of contents.split(/\r?\n/)) {
      const match = /^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/.exec(line);
      if (!match || match[1] in process.env) continue;
      process.env[match[1]] = match[2].replace(/^(['"])(.*)\1$/, "$2");
    }
  } catch (error) {
    if (error.code !== "ENOENT") throw error;
  }
  const host = process.env.HOST || "127.0.0.1";
  const token = process.env.SYNC_TOKEN || "";
  if (host !== "127.0.0.1" && host !== "::1" && !token) {
    console.error("Refusing non-loopback bind without SYNC_TOKEN.");
    process.exitCode = 1;
  } else {
    const port = Number(process.env.PORT || 3000);
    if (!Number.isInteger(port) || port < 1 || port > 65535) {
      console.error("PORT must be an integer between 1 and 65535.");
      process.exitCode = 1;
    } else {
      createServer({ token }).listen(port, host, () => {
        console.log(`FieldCapture sync listening on http://${host}:${port}`);
      });
    }
  }
}

module.exports = { createServer, validatePayload };
