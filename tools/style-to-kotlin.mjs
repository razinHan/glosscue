// The Android app has the same colors, fonts and looks as the browser. This writes them as Kotlin.
import { writeFileSync } from "node:fs";
import * as style from "../app/core/style.js";

export const FILE = new URL("../android/app/src/main/java/io/github/razinhan/glosscue/StyleList.kt", import.meta.url);
const text = value => JSON.stringify(value).replaceAll("$", "\\$");
const argb = hex => `0xFF${hex.slice(1).toUpperCase()}`;
const list = (name, rows) => `val ${name} = listOf(\n    ${rows.join(",\n    ")})\n`;
const look = l => `LineLook(${[l.color, l.font, l.outline, l.back].map(text).join(", ")}, ${l.opacity})`;
const paint = p => `Paint(${["bg", "nav", "card", "track", "text", "soft", "line", "edge", "main", "onMain"].map(name => argb(p[name])).join(", ")})`;

export const kotlin = () => ["package io.github.razinhan.glosscue\n",
  "// Made by tools/style-to-kotlin.mjs from app/core/style.js. Change it there, not here.\n",
  list("COLORS", style.COLORS.map(c => `Tone(${text(c.id)}, ${text(c.name)}, ${argb(c.hex)})`)),
  list("BACKS", style.BACKS.map(c => `Tone(${text(c.id)}, ${text(c.name)}, ${argb(c.hex)})`)),
  list("FONTS", style.FONTS.map(f => `Letters(${text(f.id)}, ${text(f.name)}, ${f.scale}f)`)),
  list("OUTLINES", style.OUTLINES.map(o => `Outline(${text(o.id)}, ${text(o.name)}, ${o.width}f)`)),
  `val OPACITIES = listOf(${style.OPACITIES.join(", ")})\n`,
  list("SIZES", style.SIZES.map(s => `Size(${text(s.name)}, ${s.scale}f)`)),
  list("LOOKS", style.LOOKS.map(l => `Ready(${text(l.name)}, ${look(l.spoken)}, ${look(l.printed)})`)),
  list("MODES", style.MODES.map(m => `${text(m.id)} to ${text(m.name)}`)),
  list("THEMES", style.THEMES.map(t => `Theme(${text(t.id)}, ${text(t.name)},\n        day = ${paint(t.day)},\n        night = ${paint(t.night)})`)),
].join("\n");

if (process.argv[1]?.endsWith("style-to-kotlin.mjs")) writeFileSync(FILE, kotlin());
