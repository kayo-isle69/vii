import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { createViiCloudApp } from "./app.ts";
import { isSafePublicUrl } from "./security.ts";

describe("vii-cloud security & endpoints", () => {
  it("returns ok and security headers on /api/health", async () => {
    const app = createViiCloudApp();
    const res = await app.request("/api/health");
    assert.equal(res.status, 200);
    assert.equal(res.headers.get("x-content-type-options"), "nosniff");
    const json = (await res.json()) as { status: string; service: string };
    assert.equal(json.service, "vii-cloud");
    assert.equal(json.status, "ok");
  });

  it("blocks SSRF private/loopback/metadata/non-https URLs", () => {
    assert.equal(isSafePublicUrl("https://127.0.0.1/manifest.json"), false);
    assert.equal(isSafePublicUrl("https://169.254.169.254/latest/meta-data"), false);
    assert.equal(isSafePublicUrl("https://10.0.0.1/manifest.json"), false);
    assert.equal(isSafePublicUrl("https://192.168.1.5/manifest.json"), false);
    assert.equal(isSafePublicUrl("https://localhost/manifest.json"), false);
    assert.equal(isSafePublicUrl("http://example.com/manifest.json", true), false);
    assert.equal(isSafePublicUrl("file:///etc/passwd"), false);
    assert.equal(isSafePublicUrl("https://v3-cinemeta.strem.io/manifest.json"), true);
  });

  it("probes valid public addon URLs and rejects SSRF targets", async () => {
    const mockFetch: typeof fetch = async () =>
      new Response(JSON.stringify({ id: "demo" }), { status: 200 });
    const app = createViiCloudApp({ fetchImpl: mockFetch });

    const blocked = await app.request("/api/probe", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ manifestUrl: "https://169.254.169.254/latest/meta-data" }),
    });
    assert.equal(blocked.status, 400);

    const ok = await app.request("/api/probe", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ manifestUrl: "https://v3-cinemeta.strem.io/manifest.json" }),
    });
    assert.equal(ok.status, 200);
    const body = (await ok.json()) as { reachable: boolean; status: number };
    assert.equal(body.reachable, true);
    assert.equal(body.status, 200);
  });

  it("enforces sync token auth and round-trips vault payload", async () => {
    const app = createViiCloudApp({ syncSecret: "super-secret-token-123" });

    const unauth = await app.request("/api/sync/my_vault_01", {
      method: "PUT",
      headers: { "Content-Type": "application/json", "X-Vii-Sync-Token": "wrong" },
      body: JSON.stringify({ addons: [] }),
    });
    assert.equal(unauth.status, 401);

    const saved = await app.request("/api/sync/my_vault_01", {
      method: "PUT",
      headers: { "Content-Type": "application/json", "X-Vii-Sync-Token": "super-secret-token-123" },
      body: JSON.stringify({ addons: [{ id: "open" }] }),
    });
    assert.equal(saved.status, 200);

    const fetched = await app.request("/api/sync/my_vault_01", {
      headers: { "X-Vii-Sync-Token": "super-secret-token-123" },
    });
    assert.equal(fetched.status, 200);
    const data = (await fetched.json()) as { payload: { addons: Array<{ id: string }> } };
    assert.equal(data.payload.addons[0]?.id, "open");
  });

  it("enforces rate limiting per IP", async () => {
    const app = createViiCloudApp({ rateLimitMax: 2 });
    const req = () => app.request("/api/health", { headers: { "x-forwarded-for": "203.0.113.5" } });
    assert.equal((await req()).status, 200);
    assert.equal((await req()).status, 200);
    assert.equal((await req()).status, 429);
  });
});
