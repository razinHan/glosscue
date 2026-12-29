import { inExtension, kept } from "../core/keep.js";
import { saveKey } from "../core/gemini.js";
import { unfollow } from "../core/channels.js";
import * as styles from "../core/style.js";
import { button, field, h, link, openDialog, section, toggle, closeDialog } from "./parts.js";
import { chip, choices, setStyle, swatch } from "./looks.js";
import { app } from "./app.js";

export function addKey() {
  const { hasKey } = app.state;
  openDialog("Your Gemini key", h("div.stack",
    h("ul.steps", h("li", "It stays in this browser and is only sent to Google. Hintmark has no server that could see it."),
      h("li", "With a free key, Google may use what is sent to improve its products, and people may read it. For lives, that includes the sound of the video."),
      h("li", "For people of 18 and over. Not yet for the EU, the UK and Switzerland, because Google asks for a paid key there.")),
    h("p", link("Get a free key from Google", "https://aistudio.google.com/apikey")),
    field("Key", "key", { type: "password" }),
    h("label.choice", h("input", { type: "checkbox", required: true }), "I am 18 or older"),
    hasKey && h("div", button("Remove my key", async () => { await saveKey(""); await app.refresh(); closeDialog(); }, "plain.danger"))),
  "Save", async form => { await saveKey(form.key.value); await app.refresh(); });
}

const deleteAll = () => openDialog("Delete everything?", h("p", "Your key, subs, fixes, words and style are deleted from this browser. This can't be undone."), "Delete everything",
  async () => { await kept.clear(); location.reload(); }, "danger");

export function settingsPage() {
  const { hasKey, requests: { used, free, sure }, channels, titles } = app.state, now = app.style();
  return [
    h("div.top", h("h1", "Settings")),
    section("Making subs", "", h("div.card.list",
      h("div", h("div", "Gemini key", h("p.small", hasKey ? "Saved in this browser" : "Not added")), h("span.own", button(hasKey ? "Change" : "Add", addKey, hasKey ? "plain" : "strong"))),
      h("div", h("div", "Requests today", h("p.small", "New free ones come at midnight in California")), h("span.own.small", `${used} of ${sure ? "" : "about "}${free}`)))),
    inExtension && section("Channels", "New uploads of these channels appear on the Videos page. To follow one, open a video of it on YouTube and press the Hintmark button.",
      channels.length > 0 && h("div.card.list", channels.map(channel => h("div", h("span", channel.title), h("span.own", button("Remove", () => unfollow(channel.id).then(app.refresh), "plain")))))),
    section("Look", "", h("div.card.list",
      h("div", h("div", "Subtitle style", h("p.small", "Colors, fonts and backgrounds")), h("span.own", button("Change", () => { location.hash = "style"; }, "plain"))),
      h("div", h("div.stack",
        choices("App color", styles.THEMES.map(t => swatch(t.name, now.theme === t.id, `linear-gradient(135deg, ${t.day.main} 50%, ${t.night.main} 50%)`, () => setStyle({ theme: t.id }))), "swatches"),
        choices("Day or night", styles.MODES.map(m => chip(m.name, now.mode === m.id, () => setStyle({ mode: m.id })))))),
      h("div", h("div", "Translated titles", h("p.small", "Off: titles stay as the uploader wrote them")), toggle("Translated titles", titles, on => kept.set("titles", on).then(app.refresh))))),
    section("About", "", h("div.card.list",
      h("div", h("div", "Everything stays in this browser", h("p.small", "Hintmark has no account, no server and no counting of visitors.")), h("span.own", button("Delete all", deleteAll, "plain.danger"))),
      h("div", h("span", "Help"), h("span.own", link("Guide with pictures", app.GUIDE))),
      h("div", h("span", "Open source, AGPL-3.0"), h("span.own", link("See the code", app.REPOSITORY))))),
  ];
}
