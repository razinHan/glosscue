// What all pages share: the newest state, and how to draw again.
import { kept } from "../core/keep.js";
import { EMPTY_PACK } from "../core/pack.js";
import { myKey, requestsToday } from "../core/gemini.js";
import { channels } from "../core/channels.js";
import { videos } from "../core/maker.js";
import { readStyle } from "../core/style.js";
import { targetLanguage } from "../languages/index.js";

export const app = {
  REPOSITORY: "https://github.com/razinHan/glosscue",
  GUIDE: "https://github.com/razinHan/glosscue/blob/main/docs/guide.md",
  state: null,
  /** A style that is being saved, so an older one that was just read can't bring itself back. */
  saving: null,
  /** Replaced by main.js. */
  draw() {}, work() {}, changed() {},

  async load() {
    // "myKey" only tells whether there is a key. The key itself never becomes part of the page.
    const [list, pack, key, requests, follows, style, titles, sort, target, spoken] = await Promise.all([videos(), kept.get("pack", EMPTY_PACK), myKey(), requestsToday(),
      channels(), kept.get("style"), kept.get("titles", true), kept.get("sort"), kept.get("target", "en"), kept.get("spoken", "ko")]);
    this.state = { videos: list, pack, hasKey: !!key, requests, channels: follows, style: this.saving ?? readStyle(style), titles, sort, target, spoken };
  },
  async refresh() {
    await app.load();
    app.draw();
  },
  style: () => app.state.style,
  target: () => targetLanguage(app.state.target),
};
