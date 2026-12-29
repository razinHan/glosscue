// The list of your videos.
import { splitVideo, clock, videoId } from "../core/making.js";
import { inExtension, kept, Problem } from "../core/keep.js";
import * as maker from "../core/maker.js";
import { look } from "../core/channels.js";
import { button, choose, dialogNext, field, h, link, menu, note, openDialog, picture, saveFile, section, youTube } from "./parts.js";
import { addKey } from "./settings.js";
import { lookUp } from "./tube.js";
import { toSrt } from "../core/srt.js";
import { app } from "./app.js";

export const nameOf = video => app.state.titles && video.titleTo || video.title;

// ---------- sorting ----------
// Every way to sort, with the words for both directions. The first direction is the usual one.
const SORTS = {
  published: { name: "Upload date", value: v => v.published || null, ways: ["Newest first", "Oldest first"], down: true },
  made: { name: "Subs made", value: v => v.made || v.added || null, ways: ["Newest first", "Oldest first"], down: true },
  title: { name: "Title", value: v => nameOf(v), ways: ["A to Z", "Z to A"] },
  seconds: { name: "Length", value: v => v.seconds, ways: ["Longest first", "Shortest first"], down: true },
};
const sorting = () => SORTS[app.state.sort?.by] ? app.state.sort : { by: "made", turned: false };

export function sorted(videos, { by, turned } = sorting()) {
  const { value, down = false } = SORTS[by], turn = down !== turned ? -1 : 1;
  return [...videos].sort((a, b) => {
    const [x, y] = [value(a), value(b)];
    if (x === null || y === null) return (x === null) - (y === null); // unknown dates are always last
    return turn * (typeof x === "string" ? x.localeCompare(y, undefined, { numeric: true, sensitivity: "base" }) : x - y);
  });
}
function sortRow() {
  const { by, turned } = sorting(), set = sort => kept.set("sort", sort).then(app.refresh);
  return h("div.row", h("span.small", "Sort by"), choose("Sort by", Object.entries(SORTS).map(([id, { name }]) => [id, name]), by, id => set({ by: id, turned: false })),
    button(`${SORTS[by].ways[Number(turned)]} ⇅`, () => set({ by, turned: !turned })));
}
const day = seconds => new Date(seconds * 1000).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
const dateOf = video => sorting().by === "published" ? video.published ? `Uploaded ${day(video.published)}` : "" : video.made ? `Subs made ${day(video.made)}` : "";

// ---------- a new video ----------
const addLink = () => openDialog("Add a link", h("div.stack", field("YouTube link", "link", { type: "url", placeholder: "https://www.youtube.com/watch?v=…" }),
  inExtension && h("p.small", "The video opens on YouTube. Press the Hintmark button on it there.")), inExtension ? "Open" : "Check", async form => {
  const id = videoId(form.link.value);
  if (!id) throw new Problem("That is not a YouTube video link.");
  if (inExtension) window.open(youTube(id));
  else return check(id);
});

/** Says what a video costs before anything is spent. */
async function check(id) {
  const old = app.state.videos.find(v => v.id === id);
  if (["waiting", "working"].includes(old?.status)) throw new Problem("These subs are already on the way.");
  if (old?.status === "ready") throw new Problem("You already have these subs.");
  const place = h("div"), words = h("div.stack", h("p.small", "Asking YouTube how long it is. This spends nothing.")), body = h("div.stack", place, words);
  openDialog("One moment", body);
  const found = await lookUp(id, player => place.append(player));
  if (!body.isConnected) return false; // you closed the window
  const sorry = !found ? "YouTube does not show this video. It may be private, deleted, or only for some countries."
    : found.live ? "This video is live right now. Live subs need the extension." : "";
  if (sorry) return openDialog("I can't use this one", h("p.bad", { role: "alert" }, sorry)), false;
  const { used, free, sure } = app.state.requests, cost = splitVideo(found.seconds).length;
  // The words change around the player, because a player that moves starts again
  words.replaceChildren(
    h("p.small", `Gemini needs about ${cost} ${cost === 1 ? "request" : "requests"}. Used today: ${used} of ${sure ? "" : "about "}${free}.`),
    h("p.small", "Keep this tab open while the subs are being made."));
  dialogNext("Make English subs?", "Make subs", async () => {
    await maker.orderSubs({ id, title: found.title, seconds: found.seconds });
    app.work();
    await app.refresh();
  });
  return false; // the window stays open for the question
}

const remove = video => openDialog("Remove this video?", h("div.stack", h("p", h("b", nameOf(video))), h("p", "Its subs and your fixes are deleted.")),
  "Remove", () => maker.removeVideo(video.id).then(app.refresh), "danger");
const saveSubs = async video => saveFile(nameOf(video), ".srt", "text/plain", toSrt(await maker.subsOf(video.id) ?? []));
const again = video => maker.tryAgain(video.id).then(() => { app.work(); return app.refresh(); });

// ---------- cards ----------
const dots = video => menu(nameOf(video), [
  ["ready", "incomplete"].includes(video.status) && ["Read and fix the lines", () => { location.hash = `watch/${video.id}`; }],
  ["ready", "incomplete"].includes(video.status) && ["Save as a file (.srt)", () => saveSubs(video)],
  ["Open in YouTube", () => window.open(youTube(video.id))],
  video.status !== "working" && ["Remove video", () => remove(video), true]]);

const STATES = { working: "Making subs", waiting: "Waiting", paused: "Paused", failed: "Did not work" };
const busyCard = video => h("div.card.stack",
  h("div.row", h(`span.state.grow${video.status === "failed" ? ".bad" : ""}`, STATES[video.status]),
    h("span.small", video.total ? `${video.done} of ${video.total} parts` : clock(video.seconds))),
  h("div.beside", h("p.title.grow", nameOf(video)), dots(video)),
  video.total > 0 && h("div.parts", Array.from({ length: video.total }, (_, i) => h(`i${i < video.done ? ".done" : ""}`))),
  video.message && h("p.small", video.message),
  h("div.row.end", video.readyUntil > 0 && h("span.small.grow", `Ready up to ${clock(video.readyUntil)}`),
    ["paused", "failed"].includes(video.status) && button("Try now", () => again(video)),
    video.readyUntil > 0 && button("Start watching", () => watch(video.id))));

/** The website shows the video itself. With the extension, you watch on YouTube. */
const watch = id => inExtension ? window.open(youTube(id)) : void (location.hash = `watch/${id}`);
const readyCard = video => h("div.stack", picture(video, inExtension ? youTube(video.id) : `#watch/${video.id}`, `Watch ${nameOf(video)}`),
  h("div.beside", h("div.grow", h("p.title", nameOf(video)), h("p.small", [dateOf(video), video.status === "incomplete" ? "Some parts are missing" : video.message].filter(Boolean).join(" · ") || "Ready")), dots(video)),
  video.status === "incomplete" && button("Try missing parts", () => again(video)));

const newCard = video => h("div.card.stack", h("div.beside", picture(video), h("div.grow", h("p.title", nameOf(video)), h("p.small", video.channel)), dots(video)),
  h("div.row.end", button("Skip", () => maker.skipVideo(video.id).then(app.refresh), "plain"), button("Open and make subs", () => { window.open(youTube(video.id)); })));

const begin = () => h("div.card.stack", h("b", "Three steps to your first subs"),
  h("ol.steps",
    h("li", "Get a free Gemini key from Google. It takes a minute, and you pay nothing."),
    h("li", "Add it here. It stays in this browser."),
    h("li", inExtension ? "Open a video on YouTube and press the Hintmark button on it." : "Press Add a link and paste a YouTube link.")),
  h("div.row.end", link("Guide with pictures", app.GUIDE, "button plain"), button("Add your key", addKey, "strong")));

export function videosPage() {
  const { videos, hasKey, channels } = app.state;
  const by = (...states) => sorted(videos.filter(v => states.includes(v.status)));
  const fresh = by("new"), ready = by("ready", "incomplete"), skipped = by("skipped");
  return [
    h("div.top", h("h1", "Videos"),
      inExtension && channels.length > 0 && button("Refresh", async () => {
        const count = await look(true);
        await app.refresh();
        note(count ? `${count} new ${count === 1 ? "video" : "videos"}.` : "No new videos.");
      }, "plain"),
      button("Add a link", addLink, hasKey ? "strong" : "")),
    !hasKey && begin(),
    by("working", "waiting", "paused", "failed").map(busyCard),
    videos.length > 1 && sortRow(),
    fresh.length > 0 && section("New on your channels", "", fresh.map(newCard)),
    (hasKey || ready.length > 0) && section("Ready", "", ready.length ? h("div.grid", ready.map(readyCard)) : h("p.small", "No subs yet. Press Add a link to begin.")),
    skipped.length > 0 && section("Skipped", "", h("div.card.list", skipped.map(video => h("div", h("p.title", nameOf(video)), h("span.own", dots(video)))))),
    !inExtension && h("div.card.stack", h("b", "Subs on top of YouTube, and live subs"), h("p.small", "The free Chrome extension puts the subs on the video itself, and translates lives while you watch."),
      h("div.row", h("a", { href: app.GUIDE, target: "_blank", rel: "noopener" }, "How to add the extension"))),
  ];
}
