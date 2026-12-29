// How the page and the subs look, and the page where you change it.
import { kept } from "../core/keep.js";
import * as styles from "../core/style.js";
import { h } from "./parts.js";
import { app } from "./app.js";

export async function setStyle(changes) {
  const mine = app.saving = app.state.style = styles.readStyle({ ...app.style(), ...changes });
  await kept.set("style", mine); // first saved, then shown, so what you see is what is kept
  if (app.saving === mine) app.saving = null;
  app.draw(true);
  app.changed(); // open YouTube pages change at once
}

const darkDevice = matchMedia("(prefers-color-scheme: dark)");
darkDevice.onchange = () => app.state && dressPage();
export function dressPage() {
  const { mode, theme } = app.style(), root = document.documentElement;
  const night = mode === "night" || mode === "auto" && darkDevice.matches;
  const paint = styles.THEMES.find(one => one.id === theme)[night ? "night" : "day"];
  for (const [name, color] of Object.entries(paint)) root.style.setProperty(`--${name.replace("onMain", "on-main")}`, color);
  root.style.setProperty("--bad", night ? "#ff9a91" : "#b3261e");
  root.style.colorScheme = night ? "dark" : "light";
}

export const choices = (label, buttons, look = "chips") => h("div.stack", h("h3", label), h(`div.${look}`, { role: "group", ariaLabel: label }, buttons));
export function chip(name, chosen, run, ...inside) {
  const made = h("button.chip", { type: "button", onclick: run }, ...(inside.length ? inside : [name]));
  made.setAttribute("aria-pressed", chosen);
  made.dataset.key = name;
  return made;
}
export function swatch(name, chosen, color, run) {
  const made = h("button.swatch", { type: "button", title: name, ariaLabel: name, onclick: run });
  made.style.background = color;
  made.setAttribute("aria-pressed", chosen);
  made.dataset.key = `color ${name}`;
  return made;
}
function sample(look, text) {
  const made = h("span.sub", text);
  styles.dress(made, look);
  return made;
}

let kind = "spoken"; // which of the two kinds of text you are changing
export function stylePage() {
  const now = app.style(), look = now[kind];
  const set = changes => setStyle({ [kind]: { ...look, ...changes } });
  const speech = h("div.lane.lane-bottom", sample(now.spoken, "That was the last clean pan."));
  speech.style.bottom = `${styles.usualPlaces(now.spoken).bottom * 100}%`;
  return [
    h("div.top", h("button.plain.back", { type: "button", onclick: () => { location.hash = "settings"; } }, "‹ Settings")),
    h("h1", "Subtitle style"),
    h("div.preview", { ariaLabel: "Example" }, h("div.printed", "¡Era la última sartén limpia!"),
      h("div.lane.lane-top", sample(now.printed, "Ten minutes earlier")), speech),
    choices("Ready-made", styles.LOOKS.map(ready => chip(ready.name, styles.sameStyle({ ...now, spoken: ready.spoken, printed: ready.printed }, now),
      () => setStyle({ spoken: ready.spoken, printed: ready.printed })))),
    h("div.tabs", { role: "group", ariaLabel: "What to change" }, [["spoken", "Spoken words"], ["printed", "Text in the video"]].map(([id, name]) =>
      chip(name, kind === id, () => { kind = id; app.draw(true); }))),
    h("div.card.stack.wide",
      choices("Color", styles.COLORS.map(c => swatch(c.name, look.color === c.id, c.hex, () => set({ color: c.id }))), "swatches"),
      choices("Font", styles.FONTS.map(font => {
        const name = h("span", font.name);
        name.style.fontFamily = styles.lineCss({ ...look, font: font.id })["font-family"];
        name.style.fontWeight = font.weight;
        return chip(font.name, look.font === font.id, () => set({ font: font.id }), name);
      })),
      choices("Outline", styles.OUTLINES.map(o => chip(o.name, look.outline === o.id, () => set({ outline: o.id })))),
      choices("Background", styles.BACKS.map(b => swatch(`${b.name} background`, look.back === b.id, b.hex, () => set({ back: b.id, opacity: look.opacity || 75 }))), "swatches"),
      choices("Background strength", styles.OPACITIES.map(o => chip(o ? `${o}%` : "Off", look.opacity === o, () => set({ opacity: o }))))),
    h("p.small", "For the size and the place on YouTube, click the Hintmark icon at the top right of your browser. You can also drag the lines on the video."),
  ];
}
