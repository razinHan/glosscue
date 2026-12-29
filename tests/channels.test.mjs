import assert from "node:assert/strict";
import test from "node:test";
import { isChannelId, readFeed } from "../app/core/channels.js";

const entry = (id, title, link) => `<entry><id>yt:video:${id}</id><yt:videoId>${id}</yt:videoId><title>${title}</title><link rel="alternate" href="${link}"/>
  <author><name>Kitchen</name></author><published>2026-11-24T17:49:58+00:00</published></entry>`;

test("uploads are read from the feed, without Shorts", () => {
  const found = readFeed(`<feed><title>Kitchen</title>${entry("aaaaaaaaaaa", "Salt &amp; pepper &lt;3", "https://www.youtube.com/watch?v=aaaaaaaaaaa")}${entry("bbbbbbbbbbb", "Short", "https://www.youtube.com/shorts/bbbbbbbbbbb")}</feed>`);
  assert.deepEqual(found, [{ id: "aaaaaaaaaaa", title: "Salt & pepper <3", channel: "Kitchen", published: Date.parse("2026-11-24T17:49:58Z") / 1000 }]);
});

test("odd feeds give nothing", () => {
  assert.deepEqual(readFeed("<html>503</html>"), []);
  assert.deepEqual(readFeed(entry("../../../etc", "x", "")), []);
});

test("only real channel ids are used", () => {
  assert.equal(isChannelId("UCSMOQeBJ2RAnuFungnQOxLg"), true);
  assert.equal(isChannelId("UC/../../x"), false);
});
