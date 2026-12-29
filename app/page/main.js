// The page of Glosscue. The website and the extension use the same files. The extension can do more: read YouTube's feed, hear lives.
import { inExtension } from "../core/keep.js";
import { look } from "../core/channels.js";
import { videos, work } from "../core/maker.js";
import { $, h } from "./parts.js";
import { app } from "./app.js";
import { contextPage } from "./context.js";
import { dressPage, stylePage } from "./looks.js";
import { livePage } from "./live.js";
import { settingsPage } from "./settings.js";
import { videosPage } from "./videos.js";
import { leaveWatch, watchPage } from "./watch.js";

if (window.top !== window) { // another website shows Glosscue inside itself, to make you press something here
  document.documentElement.remove();
  throw new Error("Glosscue does not work inside another website.");
}

const PAGES = { videos: videosPage, live: livePage, context: contextPage, settings: settingsPage, style: stylePage, watch: watchPage };
const PARENT = { style: "settings", watch: "videos" };
let page = "videos", detail = "", drawn = "";

app.draw = (always = false) => {
  dressPage();
  const now = JSON.stringify([page, detail, app.state]);
  if (!always && (now === drawn || document.querySelector(".menu > div:not([hidden])"))) return; // an open menu would close
  drawn = now;
  $("page").className = `page ${["videos", "watch"].includes(page) ? "" : "narrow"}`;
  const nodes = PAGES[page](detail).flat(2).filter(Boolean);
  if (nodes.length !== $("page").childNodes.length || nodes.some((node, i) => node !== $("page").childNodes[i])) { // a player that is moved would start again
    const focus = document.activeElement?.dataset?.key;
    $("page").replaceChildren(...nodes);
    if (focus) [...$("page").querySelectorAll("[data-key]")].find(one => one.dataset.key === focus)?.focus({ preventScroll: true });
  }
  document.querySelectorAll("nav button").forEach(one => one.dataset.page === (PARENT[page] ?? page) ? one.setAttribute("aria-current", "page") : one.removeAttribute("aria-current"));
};

/** The extension works in a hidden page, which goes on when this one is closed. The website works in this tab. */
app.work = () => inExtension ? chrome.runtime.sendMessage({ ask: "work" }) : work().then(app.refresh);
app.changed = () => { if (inExtension) chrome.runtime.sendMessage({ ask: "changed" }); };

function showPage() {
  const [name, more = ""] = location.hash.slice(1).split("/");
  page = Object.hasOwn(PAGES, name) ? name : "videos";
  detail = more;
  if (page !== "watch") leaveWatch();
  scrollTo(0, 0);
  return app.refresh();
}

document.querySelectorAll("nav button").forEach(one => { one.onclick = () => { location.hash = one.dataset.page; }; });
window.onhashchange = showPage;
document.onvisibilitychange = () => { if (!document.hidden) app.refresh(); };
setInterval(() => { if (!document.hidden) app.refresh(); }, 2000);

if (inExtension) {
  const lookNow = () => look().then(app.refresh, () => {}); // YouTube's feed is often away for a while. Refresh tells it, this does not
  lookNow();
  setInterval(lookNow, 60_000);
} else {
  let busy = false;
  setInterval(async () => { busy = (await videos()).some(v => ["working", "waiting"].includes(v.status)); }, 1000);
  addEventListener("beforeunload", event => { if (busy) event.preventDefault(); });
}
await showPage().catch(problem => {
  console.error(problem);
  $("page").replaceChildren(h("h1", "Glosscue can't start"), h("p", "Your browser does not let this page keep anything. Private windows of some browsers do that."));
});
app.work();
