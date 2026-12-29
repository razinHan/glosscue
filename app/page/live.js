import { inExtension, kept, Problem } from "../core/keep.js";
import { videoId } from "../core/making.js";
import { SPOKEN } from "../languages/index.js";
import { button, choose, field, h, openDialog, section, youTube } from "./parts.js";
import { app } from "./app.js";

export function livePage() {
  const steps = h("ol.steps", h("li", "Open a live, or any video, on YouTube."), h("li", "Press the Glosscue button in the corner of the video."), h("li", "Choose the language that people speak, and press Start."));
  if (!inExtension) return [h("h1", "Live"),
    h("div.card.stack", h("b", "Live subs need the extension"), h("p.small", "A website can't hear a YouTube video. The free Chrome extension can, and it translates while you watch."),
      h("div", h("a", { href: app.REPOSITORY + "#try-it-in-3-minutes", target: "_blank", rel: "noopener" }, "How to add the extension")))];
  return [
    h("div.top", h("h1", "Live"), button("Open a link", () => openDialog("Open a live", field("YouTube link", "link", { type: "url" }), "Open", form => {
      const id = videoId(form.link.value);
      if (!id) throw new Problem("That is not a YouTube video link.");
      window.open(youTube(id));
    }), "strong")),
    section("How it works", "", h("div.card", steps)),
    section("Language", "You can also change it on the video.", h("div.card.row", h("span.grow", "People speak"),
      choose("Language of lives", SPOKEN.map(l => [l.code, l.tested ? l.name : `${l.name} (beta)`]), app.state.spoken, code => kept.set("spoken", code).then(app.refresh)))),
    h("p.small", "Beta means that nobody has tested this language well yet. The subs work, but a sentence can be cut in the wrong place. Nothing of a live is saved."),
  ];
}
