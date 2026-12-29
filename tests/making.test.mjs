import assert from "node:assert/strict";
import test from "node:test";
import * as making from "../app/core/making.js";
import { TARGETS } from "../app/languages/index.js";

const english = TARGETS[0];
const line = (start, end, text, source = "speech", from = text) => ({ start, end, text, source, from });

test("times go both ways", () => {
  assert.equal(making.parseTime("4:05"), 245);
  assert.equal(making.parseTime("04:20.5"), 260.5);
  assert.equal(making.parseTime("1:02:05"), 3725);
  assert.equal(making.clock(3725), "1:02:05");
  assert.equal(making.clock(65), "1:05");
  assert.throws(() => making.parseTime("soon"));
});

test("links to videos", () => {
  for (const link of ["https://youtu.be/aqz-KE-bpKQ?si=abc", "https://www.youtube.com/watch?v=aqz-KE-bpKQ&t=5s", "https://www.youtube.com/watch?list=x&v=aqz-KE-bpKQ",
    "https://www.youtube.com/live/aqz-KE-bpKQ", "https://youtube.com/shorts/aqz-KE-bpKQ"]) assert.equal(making.videoId(link), "aqz-KE-bpKQ");
  for (const link of ["https://example.com", "https://youtu.be/short", "https://youtu.be/aqz-KE-bpKQlonger", "../../secret"]) assert.equal(making.videoId(link), null);
});

test("pieces cover the whole video, and a short last piece is joined", () => {
  const pieces = making.splitVideo(1604, 180);
  assert.deepEqual([pieces[0][0], pieces.at(-1)[1]], [0, 1604]);
  assert.ok(pieces.slice(1).every((piece, i) => piece[0] === pieces[i][1]));
  assert.deepEqual(making.splitVideo(370, 180), [[0, 180], [180, 370]]);
  assert.deepEqual(making.splitVideo(20, 180), [[0, 20]]);
});

test("the instructions name the target language and nothing else about the video", () => {
  const prompt = making.promptFor(0, 360, english, "");
  assert.match(prompt, /Subtitle this video in English, from 0:00 to 6:00/);
  assert.doesNotMatch(prompt, /\{|\}|undefined|Korean/);
  const other = making.promptFor(0, 360, { name: "Malay" }, "");
  assert.doesNotMatch(other, /English/);
});

test("speech that is already in the target language gets a line too", () =>
  assert.match(making.promptFor(0, 360, english, ""), /If somebody says something in English, even one word, write it down/));

test("a context that looks like one of our own marks is not filled in", () =>
  assert.match(making.promptFor(0, 60, english, " {target} {start}"), / \{target\} \{start\}$/));

test("times that were counted from the piece are moved, right ones are not", () => {
  const wrong = [line(1, 3, "a"), line(100, 104, "b")], right = [line(241, 243, "a"), line(300, 304, "b")];
  making.toVideoTime(wrong, 240);
  making.toVideoTime(right, 240);
  assert.equal(wrong[0].start, 241);
  assert.equal(right[0].start, 241);
});

test("an answer with most times outside its piece is refused", () => {
  const row = (start, end) => ({ start, end, source: "speech", original: "hola", translation: "hi" });
  assert.throws(() => making.readPiece(JSON.stringify([row("20:00", "20:02"), row("21:00", "21:02")]), [360, 720], 1200), /outside/);
  assert.equal(making.readPiece(JSON.stringify([row("06:10", "06:12")]), [360, 720], 1200).length, 1);
});

test("the sentence at the join of two pieces is shown once, a real repeat stays", () => {
  const joined = making.joinPieces([[0, [line(357, 361, "I have a cold", "speech", "estoy resfriado")]],
    [360, [line(360.1, 362, "I have a cold", "speech", "Estoy resfriado."), line(400, 402, "I have a cold", "speech", "estoy resfriado")]]]);
  assert.deepEqual(joined.map(l => l.start), [357, 400]);
});

test("words that are printed and spoken are shown once, and a heading is kept", () => {
  const lines = making.joinPieces([[0, [line(10, 12, "It burned again", "speech", "또 탔어요"), line(9.7, 12, "[Later] It burned again", "screen", "[잠시 후] 또 탔어요"), line(10, 12, "Sulking", "screen", "삐짐")]]]);
  assert.deepEqual(lines.map(l => [l.text, l.lane]).sort(), [["It burned again", "bottom"], ["[Later]\nSulking", "top"]].sort());
});

test("lines of one lane never overlap, and stay for a second", () => {
  const lines = making.joinPieces([[0, [line(3, 6, "b"), line(0, 5, "a"), line(1, 9, "c", "screen"), line(20, 20.2, "d")]]]);
  assert.deepEqual(lines.map(l => [l.text, l.start, l.end]), [["a", 0, 3], ["c", 1, 9], ["b", 3, 6], ["d", 20, 21]]);
});

test("short words inside longer ones are not the same words", () => {
  assert.equal(making.sameWords("no", "I know"), false);
  assert.equal(making.sameWords("No!", "no"), true);
  assert.equal(making.sameWords("맛있다", "정말 맛있다"), true);
  assert.equal(making.sameWords("¿Dónde está la sal?", "donde esta la sal"), true);
  assert.equal(making.sameWords("", "anything"), false);
});

test("your fixes stay when the missing parts are made", () => {
  const lines = making.joinPieces([[0, [line(1, 2, "Helo")]]]), fixes = { [making.lineKey(lines[0])]: "Hello" };
  const later = making.joinPieces([[0, [line(1, 2, "Helo")]], [360, [line(400, 402, "Bye")]]]);
  assert.deepEqual(making.withFixes(later, fixes).map(l => l.text), ["Hello", "Bye"]);
});

test("names of speakers are taken away, but not from printed text", () => {
  assert.equal(making.noSpeaker("Anna | Hello", "speech"), "Hello");
  assert.equal(making.noSpeaker("Menu | Prices", "screen"), "Menu | Prices");
});

test("an unfinished answer is an error, and thoughts are left out", () => {
  assert.throws(() => making.answerText([{ candidates: [{ finishReason: "MAX_TOKENS" }] }]), /MAX_TOKENS/);
  assert.equal(making.answerText([{ candidates: [{ content: { parts: [{ text: "hm", thought: true }, { text: "[" }] } }] }, { candidates: [{ content: { parts: [{ text: "]" }] }, finishReason: "STOP" }] }]), "[]");
});

test("Google's daily limit is read from its error", () => {
  const error = id => JSON.stringify({ error: { details: [{ violations: [{ quotaId: id, quotaValue: "20" }] }] } });
  assert.equal(making.dailyLimit(error("GenerateRequestsPerDayPerProjectPerModel-FreeTier")), 20);
  assert.equal(making.dailyLimit(error("GenerateRequestsPerMinutePerProjectPerModel-FreeTier")), null);
  assert.equal(making.dailyLimit("<html>"), null);
});
