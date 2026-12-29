// The background of the extension. It answers the YouTube page and the small window, and runs the live subs.
import { change, kept, Problem } from "./core/keep.js";
import { myKey, requestsToday } from "./core/gemini.js";
import { isVideoId, splitVideo } from "./core/making.js";
import { follow, channels, isChannelId, unfollow } from "./core/channels.js";
import * as maker from "./core/maker.js";
import { listen } from "./core/live.js";
import { FONTS, lineCss, readStyle, SIZES, THEMES, usualPlaces } from "./core/style.js";
import { SPOKEN } from "./languages/index.js";

const UNFINISHED = ["waiting", "working"];

/** Open YouTube pages ask again at once. */
async function tellPages() {
  for (const tab of await chrome.tabs.query({})) chrome.tabs.sendMessage(tab.id, "ask again").catch(() => {}); // other pages don't listen
}

let opening = null;
/** A hidden page makes the subs, because Chrome stops this file after a few minutes. It closes itself when everything is done. */
function startMaker() {
  return opening ??= (async () => {
    if ((await maker.videos()).some(v => UNFINISHED.includes(v.status)) && !await chrome.offscreen.hasDocument())
      await chrome.offscreen.createDocument({ url: "maker.html", reasons: ["WORKERS"], justification: "Making subs takes minutes" });
  })().catch(console.error).finally(() => { opening = null; });
}
chrome.runtime.onStartup.addListener(startMaker); // goes on after Chrome was closed
chrome.runtime.onInstalled.addListener(startMaker);

const openPage = name => chrome.tabs.create({ url: chrome.runtime.getURL(`index.html#${name}`) }).then(() => null);

// ---------- what the YouTube page may ask ----------
const forYouTube = {
  /** The lines of a video, and how they look. The size and the places belong to this browser. */
  async subs(id) {
    if (!isVideoId(id)) return null;
    const style = readStyle(await kept.get("style"));
    return { lines: await kept.get("hidden", false) ? [] : await maker.subsOf(id) ?? [],
      css: { top: lineCss(style.printed), bottom: lineCss(style.spoken) }, fonts: [style.printed.font, style.spoken.font].filter(font => font !== "clean"),
      size: SIZES[await kept.get("size", 2)].scale, places: await kept.get("places", {}), usual: usualPlaces(style.spoken) };
  },
  /** Everything that the window on the video shows. */
  async video({ id, seconds, channelId }) {
    if (!isVideoId(id)) return null;
    startMaker();
    const { theme, mode } = readStyle(await kept.get("style")), { day, night } = THEMES.find(t => t.id === theme);
    const making = (await maker.videos()).find(v => v.id === id && !["new", "skipped"].includes(v.status));
    return { subs: !!await kept.get(`subs ${id}`), hidden: await kept.get("hidden", false), hasKey: !!await myKey(), cost: splitVideo(Math.max(1, Math.floor(seconds) || 1)).length,
      requests: await requestsToday(), colors: { day, night, mode }, follows: (await channels()).some(c => c.id === channelId),
      spoken: await kept.get("spoken", "ko"), languages: SPOKEN.map(l => [l.code, l.tested ? l.name : `${l.name} (beta)`]),
      making: making ? { status: making.status, message: making.message, done: making.done, total: making.total } : null };
  },
  async make({ id, title, seconds, published, channel }) {
    await maker.orderSubs({ id, title, seconds: Number(seconds), published: Number(published) || 0, channel });
    await startMaker();
  },
  follow: ({ id, title, on }) => !isChannelId(id) ? Promise.reject(new Problem("I can't find the channel of this video.")) : on ? follow({ id, title }) : unfollow(id),
  /** A font as text, because messages can't carry files. */
  async font(id) {
    if (id === "clean" || !FONTS.some(font => font.id === id)) return null;
    const bytes = new Uint8Array(await (await fetch(chrome.runtime.getURL(`fonts/${id}.woff2`))).arrayBuffer());
    return btoa(Array.from(bytes, byte => String.fromCharCode(byte)).join(""));
  },
  /** You dragged a line. The place is a part of the height of the video. */
  place: ({ lane, at }) => change("places", {}, places => ["top", "bottom"].includes(lane) && at >= 0 && at <= 1 ? { ...places, [lane]: at } : places),
  spoken: async code => { if (SPOKEN.some(l => l.code === code)) await kept.set("spoken", code); },
  async hide(hidden) {
    await kept.set("hidden", !!hidden);
    await tellPages();
  },
  settings: () => openPage("settings"),
};

// ---------- what only our own pages may ask ----------
const forUs = {
  work: startMaker,
  changed: tellPages,
  open: name => openPage(["videos", "live", "context", "settings", "style"].includes(name) ? name : "videos"),
  async status(id) {
    const making = id && (await maker.videos()).find(v => v.id === id);
    return { hasKey: !!await myKey(), subs: !!id && !!await kept.get(`subs ${id}`), hidden: await kept.get("hidden", false), size: await kept.get("size", 2), sizes: SIZES.map(size => size.name),
      busy: making && UNFINISHED.includes(making.status) ? { done: making.done, total: making.total } : null };
  },
  async size(number) {
    if (SIZES[number]) await kept.set("size", number);
    await tellPages();
  },
  async usualPlaces() {
    await kept.delete("places");
    await tellPages();
  },
};

chrome.runtime.onMessage.addListener(({ ask, value }, sender, answer) => {
  if (sender.id !== chrome.runtime.id) return;
  const ours = sender.url?.startsWith(chrome.runtime.getURL(""));
  const run = Object.hasOwn(forYouTube, ask) ? forYouTube[ask] : ours && Object.hasOwn(forUs, ask) ? forUs[ask] : null;
  if (!run) return;
  Promise.resolve().then(() => run(value)).then(result => answer({ result: result ?? null }), problem => {
    if (!(problem instanceof Problem)) console.error(problem);
    answer({ problem: problem instanceof Problem ? problem.message : "Something went wrong. Please try again." });
  });
  return true; // the answer comes later
});

chrome.runtime.onConnect.addListener(port => {
  if (port.name === "live" && port.sender?.id === chrome.runtime.id) listen(port);
});
