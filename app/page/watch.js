// One video with its lines. On the website the player is above them. YouTube does not allow anything on top of
// its player inside other pages, so the subs are shown right under it.
import { clock } from "../core/making.js";
import { inExtension } from "../core/keep.js";
import { dress } from "../core/style.js";
import { fixLine, subsOf } from "../core/maker.js";
import { button, field, h, openDialog, youTube } from "./parts.js";
import { nameOf } from "./videos.js";
import { tube } from "./tube.js";
import { app } from "./app.js";

let shown = null; // the video on the page: { id, player, lines, rows, now }

export function leaveWatch() {
  shown?.player?.remove();
  shown = null;
}

const fix = line => openDialog("Fix this line", h("div.stack", line.from && h("p.small", line.from), h("label", app.target().name, h("textarea", { name: "text", required: true, rows: 3, maxLength: 500, value: line.text })),
  h("p.small", "It also waits on the Context page, in case it holds a name or a word worth keeping.")), "Save", async form => {
  await fixLine(shown.id, line, form.text.value);
  await fill();
});

/** Shows the lines of this moment, and marks them in the list. */
function atTime(now) {
  if (!shown) return;
  shown.now = now;
  for (const lane of ["top", "bottom"]) {
    const line = shown.lines.findLast(l => l.lane === lane && l.start <= now && now < l.end);
    if (shown[lane] && shown[lane].textContent !== (line?.text ?? "")) shown[lane].textContent = line?.text ?? "";
  }
  shown.rows.forEach((row, i) => row.classList.toggle("now", shown.lines[i].start <= now && now < shown.lines[i].end));
}

async function fill() {
  const { id } = shown, lines = await subsOf(id) ?? [];
  if (shown?.id !== id) return;
  shown.lines = lines;
  shown.rows = lines.map(line => h("div.line", button(clock(line.start), () => inExtension ? window.open(`${youTube(id)}&t=${Math.floor(line.start)}s`) : shown.player.seek(line.start), "plain"),
    h("div", line.lane === "top" && h("span.tag", "On screen"), h("p", line.text), h("p.small", line.from)), button("Fix", () => fix(line), "plain")));
  shown.list.replaceChildren(...lines.length ? shown.rows : [h("p.small", "No lines yet.")]);
  atTime(shown.now);
}

export function watchPage(id) {
  const video = app.state.videos.find(v => v.id === id);
  if (!video) return [h("h1", "I can't find that video"), h("p", "It may have been removed.")];
  if (shown?.id !== id) {
    leaveWatch();
    const list = h("div.card.lines"), top = h("span.sub"), bottom = h("span.sub");
    shown = { id, list, top, bottom, lines: [], rows: [], now: -1, done: video.done, player: inExtension ? null : tube(id, about => atTime(about.now)) };
    shown.nodes = [
      h("div.top", h("button.plain.back", { type: "button", onclick: () => { location.hash = "videos"; } }, "‹ Videos")),
      shown.player && h("div.stage", shown.player.frame, h("div.cues", h("div", top), h("div", bottom))),
      h("div.top", h("h2.title.grow", nameOf(video)), button("Open in YouTube", () => { window.open(youTube(id)); }, "plain")),
      list,
    ].filter(Boolean);
    fill();
  } else if (shown.done !== video.done) { // a new part is ready
    shown.done = video.done;
    fill();
  }
  dress(shown.top, app.style().printed);
  dress(shown.bottom, app.style().spoken);
  return shown.nodes;
}
