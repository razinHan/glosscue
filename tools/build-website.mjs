// Puts the website into dist/website: the same page as in the extension, without the parts that only an extension can use.
// _headers is read by the host. It is stricter than what a page can say about itself. Run: npm run website
import { cp, mkdir, rm, writeFile } from "node:fs/promises";

const POLICY = ["default-src 'none'", "script-src 'self'", "style-src 'self'", "img-src 'self' https://i.ytimg.com", "font-src 'self'",
  "connect-src 'self' https://generativelanguage.googleapis.com", "frame-src https://www.youtube-nocookie.com",
  "frame-ancestors 'none'", "form-action 'none'", "base-uri 'none'"].join("; ");
export const HEADERS = {
  "Content-Security-Policy": POLICY,
  "X-Frame-Options": "DENY",
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=(), payment=()",
  "Cross-Origin-Opener-Policy": "same-origin",
  "Strict-Transport-Security": "max-age=31536000",
};

const target = "dist/website";
await rm(target, { recursive: true, force: true });
await mkdir(target, { recursive: true });
for (const part of ["index.html", "core", "languages", "page", "fonts", "icons"]) await cp(`app/${part}`, `${target}/${part}`, { recursive: true });
await writeFile(`${target}/_headers`, `/*\n${Object.entries(HEADERS).map(([name, value]) => `  ${name}: ${value}`).join("\n")}\n`);
console.log(`The website is in ${target}`);
