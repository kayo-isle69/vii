import { Hono } from "hono";
import { cors } from "hono/cors";
import { secureHeaders } from "hono/secure-headers";
import { handle } from "hono/vercel";

/**
 * vii-provider-sdk starter template (Protocol: vii-v1).
 * Deploy directly to Vercel and paste https://<your-app>.vercel.app/manifest.json
 * into vii Settings -> Providers & addons.
 */
const app = new Hono();

app.use("*", secureHeaders());
app.use("*", cors({ origin: "*", allowMethods: ["GET", "OPTIONS"] }));

app.get("/manifest.json", (c) =>
  c.json({
    id: "com.example.vii.open-provider",
    name: "Example Open Provider",
    version: "1.0.0",
    protocol: "vii-v1",
    description: "Starter template implementing the vii HTTP JSON Provider Spec.",
  }),
);

app.get("/resolve", (c) => {
  const title = c.req.query("title") ?? "";
  // Replace with your own licensed, self-hosted, or public-domain stream lookup.
  if (title.toLowerCase().includes("sintel")) {
    return c.json({
      streams: [
        {
          label: "Template · 1080p MP4 (CC-BY)",
          url: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
          qualityHeight: 1080,
          audioLanguage: "en",
          isDub: false,
          mimeType: "video/mp4",
        },
      ],
    });
  }
  return c.json({ streams: [] });
});

export const GET = handle(app);
export const OPTIONS = handle(app);
export default app;
