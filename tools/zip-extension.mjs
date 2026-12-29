// Packs the extension as one file for a release or the Chrome store. Run: npm run zip
import { execFileSync } from "node:child_process";
import { mkdir, readFile, rm } from "node:fs/promises";

const { version } = JSON.parse(await readFile("app/manifest.json", "utf8"));
const file = `hintmark-extension-${version}.zip`;
await mkdir("dist", { recursive: true });
await rm(`dist/${file}`, { force: true });
execFileSync("zip", ["-qrX", `../dist/${file}`, "."], { cwd: "app" });
console.log(`The extension is in dist/${file}`);
