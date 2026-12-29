import assert from "node:assert/strict";
import test from "node:test";
import { after, asOne, Phrases, Sentence } from "../app/core/phrases.js";
import { liveOrders, readAnswer, vocabularyOf } from "../app/core/translator.js";
import { SPOKEN, spokenLanguage, TARGETS } from "../app/languages/index.js";
import { EMPTY_PACK } from "../app/core/pack.js";

const korean = spokenLanguage("ko"), spanish = spokenLanguage("es"), japanese = spokenLanguage("ja");
function hear(language, texts, final) {
  const found = [], phrases = new Phrases(text => found.push(text), language);
  for (const text of texts) phrases.hear(text);
  phrases.end(final ?? "");
  return found;
}

test("what comes after the first letters, without counting spaces", () => assert.equal(after("a b, c d", 2), "c d"));

test("a sentence that stays the same twice is finished, the rest waits", () =>
  assert.deepEqual(hear(spanish, ["Hoy hace mucho calor. Y", "Hoy hace mucho calor. Y mañana"], "Hoy hace mucho calor. Y mañana también."), ["Hoy hace mucho calor.", "Y mañana también."]));

test("nothing is lost and nothing comes twice when Google rewrites words", () => {
  const all = hear(korean, ["오늘은 날씨가 좋아요. 그래서", "오늘은 날씨가 좋아요. 그래서 밖에"], "오늘은 날씨가 참 좋아요. 그래서 밖에 나갔어요.");
  assert.equal(all.length, 2);
  assert.match(all[1], /그래서 밖에 나갔어요/);
});

test("somebody who talks for long without a pause is cut", () => {
  const long = Array.from({ length: 40 }, (_, i) => `palabra${i}`).join(" ");
  assert.ok(hear(spanish, [long, long]).length >= 2);
  assert.ok(hear(japanese, ["あ".repeat(60), "あ".repeat(60)]).length >= 2); // no spaces to cut at
});

test("parts of a sentence are put together until it is whole", () => {
  const sentence = new Sentence(korean);
  sentence.add("저는 항상.");
  assert.equal(sentence.whole, false);
  sentence.add("소금을 먼저 넣어요.");
  assert.equal(sentence.whole, true);
  assert.equal(sentence.text, "저는 항상 소금을 먼저 넣어요.");
});

test("a sentence that is too long to read is full", () => {
  const sentence = new Sentence(korean);
  sentence.add("가".repeat(40));
  assert.equal(sentence.isFull("나".repeat(20)), true);
  assert.equal(sentence.isFull("나".repeat(5)), false);
});

test("parts lose the full stops between them", () => assert.equal(asOne(["We always.", "salt it first."]), "We always salt it first."));

test("the orders name the language, and hold no other one", () => {
  assert.match(liveOrders(EMPTY_PACK, spanish, TARGETS[0]), /live stream in Spanish/);
  for (const language of SPOKEN.filter(l => l.code !== "ko")) assert.doesNotMatch(liveOrders(EMPTY_PACK, language, TARGETS[0]), /Korean/);
});

test("Google gets at most 100 words to listen for, and none when the context is off", () => {
  const pack = { ...EMPTY_PACK, names: Array.from({ length: 300 }, (_, i) => [`n${i}`, "x"]) };
  assert.equal(vocabularyOf(pack).length, 100);
  assert.deepEqual(vocabularyOf({ ...pack, on: false }), []);
});

test("strange answers are refused", () => {
  assert.equal(readAnswer("\"Add the salt first.\"", "소금 먼저 넣어요"), "Add the salt first.");
  assert.equal(readAnswer("-", "음"), "");
  assert.equal(readAnswer("* The user wants a translation", "소금"), null);
  assert.equal(readAnswer("word ".repeat(60), "소금"), null);
});
