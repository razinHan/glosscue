// Makes the icons of the extension from brand. Run it after the logo changes: npm run icons
import { copyFile, readFile } from "node:fs/promises";
import { chromium } from "playwright";

const icon = await readFile("brand/icon.svg", "utf8"); // on its own dark tile, because a toolbar can be light or dark
await copyFile("brand/logo.svg", "app/icons/logo.svg");
const browser = await chromium.launch();
for (const size of [16, 32, 48, 128]) {
  const page = await browser.newPage({ viewport: { width: size, height: size }, colorScheme: "light" });
  await page.setContent(`<style>body{margin:0}svg{display:block;width:${size}px;height:${size}px}</style>${icon}`);
  await page.screenshot({ path: `app/icons/icon${size}.png`, omitBackground: true });
  await page.close();
}
await browser.close();
