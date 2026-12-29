import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { FILE as CASES, shared } from "../tools/make-shared-cases.mjs";
import { FILE as STYLES, kotlin } from "../tools/style-to-kotlin.mjs";

test("the Android app is tested against today's answers of the browser", () =>
  assert.equal(readFileSync(CASES, "utf8"), JSON.stringify(shared()) + "\n", "Run: npm run android-files"));
test("the Android app has today's colors, fonts and looks", () => assert.equal(readFileSync(STYLES, "utf8"), kotlin(), "Run: npm run android-files"));
