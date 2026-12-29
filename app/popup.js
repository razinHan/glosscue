// The small window behind the icon of the extension.
import { videoId } from "./core/making.js";

const $ = id => document.getElementById(id);
async function ask(what, value) {
  const { result, problem } = await chrome.runtime.sendMessage({ ask: what, value });
  if (problem) throw new Error(problem);
  return result;
}

const [tab] = await chrome.tabs.query({ active: true, currentWindow: true }); // Chrome only tells the address of pages where this extension may work
const id = /^https:\/\/(?:www|m)\.youtube\.com\/watch/.test(tab?.url) ? videoId(tab.url) : null;
const now = await ask("status", id);

$("video").textContent = !id ? "Open a video on YouTube to see its subs."
  : now.busy ? `Subs are being made: ${now.busy.done} of ${now.busy.total} parts.${now.subs ? " You can start watching." : ""}`
  : now.subs ? "This video has your subs." : "This video has no Glosscue subs yet.";
$("make").hidden = !id || now.subs || !!now.busy || !now.hasKey;
$("key").hidden = now.hasKey;
$("show").checked = !now.hidden;
$("size").replaceChildren(...now.sizes.map((name, number) => new Option(name, number)));
$("size").value = now.size;

$("make").onclick = () => { chrome.tabs.sendMessage(tab.id, "open window"); window.close(); };
$("show").onchange = event => ask("hide", !event.target.checked);
$("size").onchange = event => ask("size", Number(event.target.value));
$("places").onclick = () => ask("usualPlaces");
for (const [button, page] of [["open", "videos"], ["key", "settings"], ["style", "style"]]) $(button).onclick = () => ask("open", page).then(() => window.close());
