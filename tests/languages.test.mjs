import assert from "node:assert/strict";
import { readdir } from "node:fs/promises";
import test from "node:test";
import { isWhole, SPOKEN, spokenLanguage } from "../app/languages/index.js";

const korean = spokenLanguage("ko"), spanish = spokenLanguage("es"), japanese = spokenLanguage("ja");

test("every language file is in the list, and says everything", async () => {
  const files = (await readdir(new URL("../app/languages", import.meta.url))).filter(name => name !== "index.js");
  assert.equal(files.length, SPOKEN.length);
  for (const language of SPOKEN) for (const name of ["code", "name", "speech", "tested", "hint", "lineLength", "ends"]) assert.ok(name in language, `${language.name}: ${name}`);
});

test("only Korean counts as tested", () => assert.deepEqual(SPOKEN.filter(l => l.tested).map(l => l.code), ["ko"]));

test("Korean: the last word decides, not the full stop", () => {
  for (const text of ["오늘은 김치찌개를 만들어요", "진짜 맛있다.", "이거 뭐예요?", "안녕하세요 여러분"]) assert.equal(isWhole(text, korean), true, text);
  for (const text of ["오늘은 제가.", "물을 넣고.", "불이 너무 세니까", "맛있는데"]) assert.equal(isWhole(text, korean), false, text);
});

test("other languages: the sign at the end decides", () => {
  assert.equal(isWhole("Hoy vamos a cocinar.", spanish), true);
  assert.equal(isWhole("Hoy vamos a", spanish), false);
  assert.equal(isWhole("今日は料理をします。", japanese), true);
  assert.equal(isWhole("今日は", japanese), false);
});

test("a very long part is a line without an ending, and Latin letters need more of them", () => {
  assert.equal(isWhole("가".repeat(45), korean), true);
  assert.equal(isWhole("a".repeat(45), spanish), false);
  assert.equal(isWhole("a".repeat(95), spanish), true);
});

test("an unknown language uses the general rules", () => assert.equal(spokenLanguage("xx").code, "auto"));
