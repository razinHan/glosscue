// Small building blocks of the page. Text always goes in as text, never as HTML, so nothing from outside can become code.
import { clock } from "../core/making.js";

export const $ = id => document.getElementById(id);

/** h("p.small", { onclick }, child, "text") makes one element. */
export function h(what, ...rest) {
  const [tag, ...classes] = what.split(".");
  const made = document.createElement(tag);
  made.className = classes.join(" ");
  const settings = rest[0]?.constructor === Object ? rest.shift() : {};
  for (const [name, value] of Object.entries(settings)) name in made ? made[name] = value : made.setAttribute(name, value);
  made.append(...rest.flat().filter(child => child || child === 0));
  return made;
}

let noteTimer;
/** A short message at the bottom. */
export function note(text) {
  $("note").textContent = text;
  clearTimeout(noteTimer);
  if (text) noteTimer = setTimeout(() => note(""), 8000);
}

/** A button. It is off while it works, and a problem becomes a message. */
export function button(text, run, look = "") {
  const made = h(`button${look && "." + look}`, { type: "button" }, text);
  made.onclick = async () => {
    made.disabled = true;
    note("");
    try { await run(); } catch (problem) { note(problem.message); } finally { made.disabled = false; }
  };
  return made;
}
export const link = (text, href, look = "") => h(`a${look && "." + look}`, { href, target: "_blank", rel: "noopener" }, text);

/** Shows a window. run gets the form, and the window closes unless it answers false. */
export function openDialog(title, body, action, run, look = "strong") {
  $("dialog").replaceChildren(h("form.stack", h("h2", title), body, h("p.bad", { role: "alert" })));
  dialogNext(title, action, run, look);
  $("dialog").onclose = () => { if (!$("dialog").open) $("dialog").replaceChildren(); }; // a video in it stops too
  if (!$("dialog").open) $("dialog").showModal();
}
/** Changes the title and the buttons of the open window, and leaves what is in it alone. */
export function dialogNext(title, action, run, look = "strong") {
  const form = $("dialog").querySelector("form"), wrong = form.querySelector(":scope > .bad");
  form.querySelector("h2").textContent = title;
  form.querySelector(":scope > .end")?.remove();
  form.append(h("div.row.end",
    h("button.plain", { type: "button", onclick: closeDialog }, run ? "Cancel" : "Close"),
    run && h(`button.${look}`, { type: "submit" }, action)));
  form.onsubmit = async event => {
    event.preventDefault();
    const press = form.querySelector("[type=submit]");
    if (!press) return;
    press.disabled = true;
    wrong.textContent = "";
    try {
      if (await run(form.elements) !== false && form.isConnected) closeDialog();
    } catch (problem) {
      wrong.textContent = problem.message;
    } finally {
      press.disabled = false;
    }
  };
}
export const closeDialog = () => $("dialog").close();

export const field = (label, name, more = {}) => h("label", label, h("input", { name, required: true, autocomplete: "off", ...more }));
export const section = (title, about, ...inside) => h("section.section", h("div", h("h2", title), about && h("p.small", about)), ...inside);
export const choose = (label, options, value, run) => {
  const made = h("select", { ariaLabel: label, onchange: event => run(event.target.value) }, options.map(([id, name]) => h("option", { value: id }, name)));
  made.value = value;
  made.dataset.key = label;
  return made;
};
export const toggle = (label, on, run) => h("input.switch", { type: "checkbox", role: "switch", ariaLabel: label, checked: on, onchange: event => run(event.target.checked) });

/** The three dots behind something. */
export function menu(label, choices) {
  const box = h("div", { hidden: true }, choices.filter(Boolean).map(([text, run, danger]) =>
    h(`button${danger ? ".danger" : ""}`, { type: "button", onclick: () => { box.hidden = true; run(); } }, text)));
  const dots = h("button", { type: "button", ariaLabel: `More for ${label}`, onclick: event => {
    event.stopPropagation();
    const was = box.hidden;
    closeMenus();
    box.hidden = !was;
  } }, "⋮");
  return h("div.menu", dots, box);
}
const closeMenus = () => document.querySelectorAll(".menu > div").forEach(box => { box.hidden = true; });
document.addEventListener("click", closeMenus);

/** Gives the person a file. */
export function saveFile(name, ending, type, text) {
  const file = URL.createObjectURL(new Blob([text], { type }));
  h("a", { href: file, download: (name.replace(/[^\p{L}\p{N}]+/gu, "-").replace(/^-|-$/g, "").slice(0, 80) || "hintmark") + ending }).click();
  setTimeout(() => URL.revokeObjectURL(file), 10_000);
}

export const youTube = id => `https://www.youtube.com/watch?v=${id}`;
/** The picture of a video. With a link, it is something to press. */
export function picture(video, href = "", label = "") {
  const inside = [h("img", { src: `https://i.ytimg.com/vi/${video.id}/mqdefault.jpg`, alt: "", loading: "lazy" }), video.seconds > 0 && h("b", clock(video.seconds))].filter(Boolean);
  return !href ? h("div.picture", inside) : h("a.picture", { href, ariaLabel: label, ...(href.startsWith("#") ? {} : { target: "_blank", rel: "noopener" }) }, inside);
}
