// Makes the icons of the extension from brand/logo.svg. Run it after the logo changes: npm run icons
import { copyFile, readFile } from "node:fs/promises";
import { chromium } from "playwright";

const logo = await readFile("brand/logo.svg", "utf8");
await copyFile("brand/logo.svg", "app/icons/logo.svg");
const browser = await chromium.launch();
for (const size of [16, 32, 48, 128]) {
  const page = await browser.newPage({ viewport: { width: size, height: size }, colorScheme: "light" });
  await page.setContent(`<style>body{margin:0}svg{display:block;width:${size}px;height:${size}px}</style>${logo}`);
  await page.screenshot({ path: `app/icons/icon${size}.png`, omitBackground: true });
  await page.close();
}
await browser.close();
