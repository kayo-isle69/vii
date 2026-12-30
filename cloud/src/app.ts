import { Hono } from "hono";
import { cors } from "hono/cors";
import { secureHeaders } from "hono/secure-headers";
import { constantTimeTokenEquals, isSafePublicUrl, RateLimiter } from "./security.ts";

export interface SyncVaultEntry {
  updatedAt: number;
  payload: unknown;
}

export interface CreateAppOptions {
  syncSecret?: string;
  rateLimitMax?: number;
  fetchImpl?: typeof fetch;
}

const VAULT_ID_REGEX = /^[a-zA-Z0-9_-]{8,64}$/;
const MAX_PAYLOAD_BYTES = 256 * 1024; // 256 KB per sync vault

/**
 * Optional 1-click Vercel Hono companion for vii.
 * Provides addon manifest health probing (SSRF-guarded) and optional
 * token-authenticated cross-network profile/addon bundle sync.
 */
export function createViiCloudApp(options: CreateAppOptions = {}): Hono {
  const app = new Hono();
  const vaults = new Map<string, SyncVaultEntry>();
  const limiter = new RateLimiter(options.rateLimitMax ?? 60, 60_000);
  const fetchFn = options.fetchImpl ?? fetch;

  app.use("*", secureHeaders());
  app.use(
    "/api/*",
    cors({
      origin: "*",
      allowMethods: ["GET", "PUT", "POST", "OPTIONS"],
      allowHeaders: ["Content-Type", "Authorization", "X-Vii-Sync-Token"],
      maxAge: 600,
    }),
  );

  // Per-IP rate limit middleware on API endpoints.
  app.use("/api/*", async (c, next) => {
    const ip = c.req.header("x-forwarded-for")?.split(",")[0]?.trim() || "local";
    if (!limiter.allow(ip)) {
      return c.json({ error: "Rate limit exceeded. Wait a minute and retry." }, 429);
    }
    await next();
  });

  app.get("/api/health", (c) =>
    c.json({
      service: "vii-cloud",
      status: "ok",
      timestamp: new Date().toISOString(),
    }),
  );

  /**
   * Checks whether an external Stremio v3 or vii-v1 addon manifest is reachable
   * and measures latency without leaking private-network targets.
   */
  app.post("/api/probe", async (c) => {
    const body = await c.req.json<{ manifestUrl?: string }>().catch(() => null);
    const manifestUrl = body?.manifestUrl?.trim();
    if (!manifestUrl || !isSafePublicUrl(manifestUrl, true)) {
      return c.json({ error: "Provide a valid public HTTPS manifest URL." }, 400);
    }

    const started = Date.now();
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 5_000);
      const res = await fetchFn(manifestUrl, {
        method: "GET",
        headers: { Accept: "application/json" },
        redirect: "error",
        signal: controller.signal,
      }).finally(() => clearTimeout(timer));

      const latencyMs = Date.now() - started;
      return c.json({
        reachable: res.ok,
        status: res.status,
        latencyMs,
      });
    } catch {
      return c.json({
        reachable: false,
        status: 0,
        latencyMs: Date.now() - started,
      });
    }
  });

  // Optional cross-network sync vault protected by a user-supplied secret token.
  // shortcut: in-memory map for stateless/zero-config Vercel demo; attach Turso/Upstash KV via env for persistence across cold starts.
  app.put("/api/sync/:vaultId", async (c) => {
    const configuredSecret = options.syncSecret ?? process.env.VII_SYNC_SECRET;
    if (!configuredSecret) {
      return c.json({ error: "Cloud sync is disabled. Set VII_SYNC_SECRET to enable it." }, 503);
    }
    const provided = c.req.header("x-vii-sync-token");
    if (!constantTimeTokenEquals(provided, configuredSecret)) {
      return c.json({ error: "Unauthorized sync token." }, 401);
    }

    const vaultId = c.req.param("vaultId");
    if (!VAULT_ID_REGEX.test(vaultId)) {
      return c.json({ error: "Invalid vaultId format." }, 400);
    }

    const rawText = await c.req.text();
    if (Buffer.byteLength(rawText, "utf8") > MAX_PAYLOAD_BYTES) {
      return c.json({ error: "Sync bundle exceeds 256 KB limit." }, 413);
    }

    let parsed: unknown;
    try {
      parsed = JSON.parse(rawText);
    } catch {
      return c.json({ error: "Body must be valid JSON." }, 400);
    }

    const entry: SyncVaultEntry = { updatedAt: Date.now(), payload: parsed };
    vaults.set(vaultId, entry);
    return c.json({ status: "saved", updatedAt: entry.updatedAt });
  });

  app.get("/api/sync/:vaultId", (c) => {
    const configuredSecret = options.syncSecret ?? process.env.VII_SYNC_SECRET;
    if (!configuredSecret) {
      return c.json({ error: "Cloud sync is disabled. Set VII_SYNC_SECRET to enable it." }, 503);
    }
    const provided = c.req.header("x-vii-sync-token");
    if (!constantTimeTokenEquals(provided, configuredSecret)) {
      return c.json({ error: "Unauthorized sync token." }, 401);
    }

    const vaultId = c.req.param("vaultId");
    if (!VAULT_ID_REGEX.test(vaultId)) {
      return c.json({ error: "Invalid vaultId format." }, 400);
    }

    const entry = vaults.get(vaultId);
    if (!entry) {
      return c.json({ error: "Sync vault not found." }, 404);
    }
    return c.json(entry);
  });

  return app;
}
