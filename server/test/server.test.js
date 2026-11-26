"use strict";

const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const fs = require("node:fs/promises");
const os = require("node:os");
const path = require("node:path");
const { afterEach, test } = require("node:test");
const { createServer } = require("../src/server");

const servers = [];
const tempDirs = [];

async function startServer(token = "") {
  const dataDir = await fs.mkdtemp(path.join(os.tmpdir(), "fieldcapture-"));
  tempDirs.push(dataDir);
  const server = createServer({ dataDir, token });
  servers.push(server);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  return `http://127.0.0.1:${address.port}`;
}

function validPayload() {
  const image = Buffer.from("valid test image bytes");
  const hash = crypto.createHash("sha256").update(image).digest("hex");
  const jobId = crypto.randomUUID();
  const evidenceId = crypto.randomUUID();
  return {
    job: {
      schemaVersion: 1,
      jobId,
      createdAt: new Date().toISOString(),
      status: "draft",
      observations: [{
        id: crypto.randomUUID(),
        kind: "damage",
        createdAt: new Date().toISOString(),
        evidenceId,
      }],
      evidence: [{
        id: evidenceId,
        fileName: `${evidenceId}.jpg`,
        mimeType: "image/jpeg",
        sha256: hash,
        capturedAt: new Date().toISOString(),
        quality: { accepted: true, brightnessMean: 100, laplacianVariance: 200, edgeCoverage: 0.1, centerEdgeShare: 0.5, flags: [] },
      }],
      draftLineItems: [{
        code: "WTR-MAP",
        description: "Moisture mapping and source investigation",
        quantity: 1,
        unit: "EA",
        confidence: 0.5,
        evidenceIds: [evidenceId],
        requiresReview: true,
      }],
    },
    evidence: [{
      id: evidenceId,
      fileName: `${evidenceId}.jpg`,
      mimeType: "image/jpeg",
      sha256: hash,
      base64: image.toString("base64"),
    }],
  };
}

afterEach(async () => {
  await Promise.all(servers.splice(0).map((server) => new Promise((resolve) => server.close(resolve))));
  await Promise.all(tempDirs.splice(0).map((directory) => fs.rm(directory, { recursive: true, force: true })));
});

test("health endpoint reports readiness", async () => {
  const base = await startServer();
  const response = await fetch(`${base}/health`);
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { ok: true, service: "fieldcapture-sync" });
});

test("stores a validated job and evidence idempotently", async () => {
  const base = await startServer();
  const payload = validPayload();
  const options = {
    method: "POST",
    headers: {
      "content-type": "application/json",
      "idempotency-key": payload.job.jobId,
    },
    body: JSON.stringify(payload),
  };
  const first = await fetch(`${base}/api/jobs`, options);
  assert.equal(first.status, 201);
  assert.equal((await first.json()).alreadyStored, false);

  const duplicate = await fetch(`${base}/api/jobs`, options);
  assert.equal(duplicate.status, 200);
  assert.equal((await duplicate.json()).alreadyStored, true);

  const jobs = await fetch(`${base}/api/jobs`);
  assert.equal((await jobs.json()).jobs.length, 1);
  const image = await fetch(
    `${base}/api/evidence/${payload.job.jobId}/${payload.evidence[0].fileName}`,
  );
  assert.equal(image.status, 200);
  assert.equal(image.headers.get("content-type"), "image/jpeg");
});

test("requires bearer token when configured", async () => {
  const base = await startServer("local-secret");
  const unauthorized = await fetch(`${base}/api/jobs`);
  assert.equal(unauthorized.status, 401);
  const authorized = await fetch(`${base}/api/jobs`, {
    headers: { authorization: "Bearer local-secret" },
  });
  assert.equal(authorized.status, 200);
});

test("rejects unknown line item codes and mismatched evidence hashes", async () => {
  const base = await startServer();
  const badCode = validPayload();
  badCode.job.draftLineItems[0].code = "UNAPPROVED";
  const first = await fetch(`${base}/api/jobs`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(badCode),
  });
  assert.equal(first.status, 422);

  const badHash = validPayload();
  badHash.evidence[0].sha256 = "0".repeat(64);
  const second = await fetch(`${base}/api/jobs`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(badHash),
  });
  assert.equal(second.status, 422);
});
