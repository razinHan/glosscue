// Your context: names, nicknames and jokes. It can be shared as a small file.
import { change, Problem } from "../core/keep.js";
import { addPack, clean, EMPTY_PACK, LIMITS, readPackFile, setWord, writePackFile } from "../core/pack.js";
import { button, closeDialog, field, h, note, openDialog, section, toggle } from "./parts.js";
import { app } from "./app.js";

const changePack = how => change("pack", EMPTY_PACK, how).then(app.refresh);
const checked = id => changePack(pack => ({ ...pack, waiting: pack.waiting.filter(fix => fix.id !== id) }));
const GROUPS = [["names", "Names", "People, places and brands. How they are said or written, and how you want to read them."],
  ["words", "Nicknames, jokes and words", "Everything else that a stranger would not understand."]];

function editWord(group, [from, to] = ["", ""], fix = null) {
  const old = !!from && !fix;
  const pick = ([id, name]) => h("label.choice", h("input", { type: "radio", name: "group", value: id, checked: group === id }), name);
  openDialog(old ? "Change a word" : "Add a word", h("div.stack",
    !old && h("div.row", GROUPS.map(pick)),
    field("As it is said or written", "from", { value: from, maxLength: LIMITS.word }),
    field(`In ${app.target().name}, as you want it`, "to", { value: to, maxLength: LIMITS.word }),
    old ? h("div", button("Remove this word", async () => { await changePack(pack => setWord(pack, { group, from, to: "" })); closeDialog(); }, "plain.danger"))
      : h("p.small", "Keep only the word itself, not the whole sentence. New videos use it.")),
  "Save", async form => {
    const to = clean(form.to.value, LIMITS.word);
    if (!to) throw new Problem("Write how you want to see it.");
    await changePack(pack => setWord(pack, { group: old ? group : form.group.value, from: form.from.value, to, before: old ? from : "" }));
    if (fix) await checked(fix.id);
  });
}

const editAbout = pack => openDialog("What is this about?", h("div.stack",
  field("Name", "name", { value: pack.name, maxLength: LIMITS.name }),
  h("label", "One or two sentences for the AI", h("textarea", { name: "about", rows: 3, maxLength: LIMITS.about, value: pack.about, placeholder: "Cooking videos of two brothers who tease each other a lot." }))),
"Save", form => changePack(old => ({ ...old, name: clean(form.name.value, LIMITS.name) || old.name, about: clean(form.about.value, LIMITS.about) })));

// ---------- packs as files ----------
function savePack(pack) {
  const file = URL.createObjectURL(new Blob([writePackFile(pack)], { type: "application/json" }));
  const name = pack.name.replace(/[^\p{L}\p{N}]+/gu, "-").replace(/^-|-$/g, "").toLowerCase() || "context";
  h("a", { href: file, download: `${name}.glosscue.json` }).click();
  setTimeout(() => URL.revokeObjectURL(file), 10_000);
}

/** Shows what is in a file before anything of it is used. */
function openPack() {
  const input = h("input", { type: "file", accept: ".json,application/json" });
  input.onchange = async () => {
    const [file] = input.files;
    if (!file) return;
    try {
      if (file.size > LIMITS.file) throw new Problem("This file is too big for a context pack.");
      showPack(readPackFile(await file.text()));
    } catch (problem) { note(problem.message); }
  };
  input.click();
}
function showPack(theirs) {
  const rows = [...theirs.names, ...theirs.words];
  openDialog("Add this pack?", h("div.stack", h("p", h("b", theirs.name)), theirs.about && h("p.small", theirs.about),
    h("p.small", `${theirs.names.length} names and ${theirs.words.length} words. Look through them first. A pack from somebody else can hold wrong or rude words, and they will show up in your subs.`),
    h("div.card.list.scroll", rows.map(([from, to]) => h("div", h("span", from), h("b", to)))),
    h("p.small", "When you both have a word, yours stays.")),
  "Add to my words", () => changePack(mine => addPack(mine, theirs)));
}

let all = {}; // which groups are shown in full
export function contextPage() {
  const { pack } = app.state;
  const table = group => {
    const rows = pack[group], some = all[group] ? rows : rows.slice(0, 8);
    return [rows.length ? h("div.card.list", some.map(row => h("button", { type: "button", onclick: () => editWord(group, row) }, h("span", row[0]), h("b", row[1])))) : h("p.small", "Nothing here yet."),
      rows.length > 8 && h("div", button(all[group] ? "Show fewer" : `See all ${rows.length}`, () => { all = { ...all, [group]: !all[group] }; app.draw(true); }, "plain"))];
  };
  return [
    h("div.top", h("h1", "Context"), button("Add a word", () => editWord("names"), "strong")),
    h("p.small", "Tell the AI what a fan of these videos knows. It uses this for new videos and lives."),
    h("div.card.stack",
      h("div.row", h("div.grow", h("b", pack.name), h("p.small", pack.on ? pack.about || "Used for all new subs" : "Off. New subs don't know these words")),
        toggle("Use my context", pack.on, on => changePack(old => ({ ...old, on })))),
      h("div.row.end", button("Open a pack", openPack, "plain"), (pack.names.length > 0 || pack.words.length > 0) && button("Save as a file", () => savePack(pack), "plain"),
        button("Describe it", () => editAbout(pack), "plain"))),
    pack.waiting.length > 0 && section("Lines you fixed", "Is there a name or a word in them that the AI should know next time?", [...pack.waiting].reverse().map(fix => h("div.card.stack",
      fix.from && h("p.small", fix.from), h("p", fix.old), h("p", h("b", `→ ${fix.new}`)),
      h("div.row.end", button("Nothing to keep", () => checked(fix.id), "plain"), button("Keep a word", () => editWord("words", [fix.from.slice(0, LIMITS.word), fix.new.slice(0, LIMITS.word)], fix)))))),
    ...GROUPS.map(([id, name, about]) => section(name, about, table(id))),
  ];
}
