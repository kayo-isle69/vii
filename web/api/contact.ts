import type { IncomingMessage, ServerResponse } from "node:http";

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const buckets = new Map<string, { count: number; resetAt: number }>();

function allowRateLimit(ip: string, max = 5, windowMs = 60_000): boolean {
  const now = Date.now();
  const entry = buckets.get(ip);
  if (!entry || now >= entry.resetAt) {
    buckets.set(ip, { count: 1, resetAt: now + windowMs });
    return true;
  }
  if (entry.count >= max) return false;
  entry.count += 1;
  return true;
}

async function readBody(req: IncomingMessage): Promise<string> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > 16_384) throw new Error("PAYLOAD_TOO_LARGE");
    chunks.push(buf);
  }
  return Buffer.concat(chunks).toString("utf8");
}

export default async function handler(req: IncomingMessage, res: ServerResponse): Promise<void> {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("X-Content-Type-Options", "nosniff");

  if (req.method !== "POST") {
    res.statusCode = 405;
    res.end(JSON.stringify({ ok: false, error: "Method not allowed. Use POST." }));
    return;
  }

  const forwarded = req.headers["x-forwarded-for"];
  const ip = (Array.isArray(forwarded) ? forwarded[0] : forwarded)?.split(",")[0]?.trim() || "local";
  if (!allowRateLimit(ip)) {
    res.statusCode = 429;
    res.end(JSON.stringify({ ok: false, error: "Too many submissions. Please wait one minute and try again." }));
    return;
  }

  let parsed: Record<string, unknown>;
  try {
    const raw = await readBody(req);
    parsed = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    res.statusCode = 400;
    res.end(JSON.stringify({ ok: false, error: "Invalid request payload. Please check your form and retry." }));
    return;
  }

  // Honeypot spam trap: silently pretend success to bots without processing.
  if (typeof parsed.website === "string" && parsed.website.trim().length > 0) {
    res.statusCode = 200;
    res.end(JSON.stringify({ ok: true, message: "Thank you. Your message has been received." }));
    return;
  }

  // Timing spam trap: reject automated instant posts under 1.5 seconds.
  const startedAt = typeof parsed.startedAt === "number" ? parsed.startedAt : 0;
  if (startedAt > 0 && Date.now() - startedAt < 1500) {
    res.statusCode = 400;
    res.end(JSON.stringify({ ok: false, error: "Submission was sent too quickly. Please review your message and try again." }));
    return;
  }

  const name = typeof parsed.name === "string" ? parsed.name.trim() : "";
  const email = typeof parsed.email === "string" ? parsed.email.trim() : "";
  const topic = typeof parsed.topic === "string" ? parsed.topic.trim() : "General";
  const message = typeof parsed.message === "string" ? parsed.message.trim() : "";

  if (name.length < 2 || name.length > 80) {
    res.statusCode = 400;
    res.end(JSON.stringify({ ok: false, error: "Enter your name (between 2 and 80 characters)." }));
    return;
  }
  if (!EMAIL_RE.test(email) || email.length > 120) {
    res.statusCode = 400;
    res.end(JSON.stringify({ ok: false, error: "Enter a valid email address so we can reply." }));
    return;
  }
  if (message.length < 10 || message.length > 2000) {
    res.statusCode = 400;
    res.end(JSON.stringify({ ok: false, error: "Write a message between 10 and 2,000 characters." }));
    return;
  }

  res.statusCode = 200;
  res.end(
    JSON.stringify({
      ok: true,
      topic,
      message: `Received your ${topic.toLowerCase()} note, ${name}. We review messages at dev@vii.app and GitHub Issues.`,
    }),
  );
}
