import assert from "node:assert/strict";
import test from "node:test";
import { toSrt } from "../app/core/srt.js";

test("lines become an .srt file, with printed text at the top", () =>
  assert.equal(toSrt([{ start: 1.5, end: 3, text: "Hello", lane: "bottom" }, { start: 3725.25, end: 3726.9996, text: "Later\nthat day", lane: "top" }]),
    "1\n00:00:01,500 --> 00:00:03,000\nHello\n\n2\n01:02:05,250 --> 01:02:07,000\n{\\an8}Later\nthat day\n"));
