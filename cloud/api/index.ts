import { handle } from "hono/vercel";
import { createViiCloudApp } from "../src/app.ts";

const app = createViiCloudApp();

export const GET = handle(app);
export const POST = handle(app);
export const PUT = handle(app);
export const OPTIONS = handle(app);
