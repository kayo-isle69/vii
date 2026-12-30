import type { IncomingMessage, ServerResponse } from "node:http";

/**
 * Privacy-respecting, cookieless analytics beacon triggered only after
 * explicit user consent in the cookie banner. Stores zero PII.
 */
export default async function handler(req: IncomingMessage, res: ServerResponse): Promise<void> {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") {
    res.statusCode = 405;
    res.end(JSON.stringify({ ok: false }));
    return;
  }
  res.statusCode = 202;
  res.end(JSON.stringify({ ok: true }));
}
