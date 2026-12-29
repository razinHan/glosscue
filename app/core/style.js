// How the subs and the app look. This is the only list of colors, fonts and ready-made looks.

export const COLORS = [["white", "White", "#ffffff"], ["yellow", "Yellow", "#ffe169"], ["orange", "Orange", "#ffb266"], ["coral", "Coral", "#ff9d94"],
  ["pink", "Pink", "#ffb3d6"], ["lavender", "Lavender", "#d0bcff"], ["sky", "Sky", "#93d7ff"], ["mint", "Mint", "#9af0c0"], ["black", "Black", "#14141c"]]
  .map(([id, name, hex]) => ({ id, name, hex }));
export const BACKS = [["black", "Black", "#000000"], ["white", "White", "#ffffff"], ["navy", "Navy", "#17204d"], ["plum", "Plum", "#43184f"],
  ["wine", "Wine", "#541024"], ["forest", "Forest", "#0e3a29"]].map(([id, name, hex]) => ({ id, name, hex }));
/** scale makes the fonts look equally big. */
export const FONTS = [["clean", "Clean", 700, 1], ["rounded", "Rounded", 800, 1], ["modern", "Modern", 600, .95], ["book", "Book", 600, 1],
  ["narrow", "Narrow", 500, 1.08], ["hand", "Handwriting", 400, 1.16], ["typewriter", "Typewriter", 700, 1]].map(([id, name, weight, scale]) => ({ id, name, weight, scale }));
export const OUTLINES = [["none", "None", 0], ["thin", "Thin", .12], ["thick", "Thick", .24]].map(([id, name, width]) => ({ id, name, width }));
export const OPACITIES = [0, 25, 50, 75, 100];
export const SIZES = [["Tiny", .72], ["Small", .86], ["Medium", 1], ["Large", 1.18], ["Huge", 1.4]].map(([name, scale]) => ({ name, scale }));

const line = (color, font, outline, back, opacity) => ({ color, font, outline, back, opacity });
const same = (color, printed, ...rest) => ({ spoken: line(color, ...rest), printed: line(printed, ...rest) });
/** Ready-made looks for both kinds of text. */
export const LOOKS = [
  { name: "Classic", ...same("white", "yellow", "clean", "none", "black", 75) },
  { name: "Clear", ...same("white", "yellow", "clean", "thick", "black", 0) },
  { name: "Playful", ...same("white", "pink", "rounded", "thick", "black", 0) },
  { name: "Cinema", ...same("white", "yellow", "book", "thin", "black", 0) },
  { name: "Strong", ...same("white", "yellow", "modern", "none", "black", 100) },
  { name: "Note", ...same("black", "black", "hand", "none", "white", 75) },
  { name: "Night sky", ...same("sky", "lavender", "rounded", "none", "navy", 75) },
  { name: "Berry", ...same("pink", "white", "modern", "none", "wine", 75) },
  { name: "Script", ...same("white", "mint", "typewriter", "none", "black", 50) },
];
export const MODES = [["auto", "Same as device"], ["day", "Day"], ["night", "Night"]].map(([id, name]) => ({ id, name }));

/** App colors. Every one was checked to be readable. */
export const THEMES = [
  { id: "hintmark", name: "Hintmark",
    day: { bg: "#f6f3ec", card: "#fffefb", nav: "#fffefb", track: "#e3ddd0", text: "#1d2433", soft: "#5c6070", line: "#e6e0d4", edge: "#868592", main: "#2b3a67", onMain: "#ffffff" },
    night: { bg: "#13161e", card: "#20242f", nav: "#191d27", track: "#2f3442", text: "#f3efe6", soft: "#b9b7bd", line: "#2f3442", edge: "#6a6e80", main: "#f3dfc8", onMain: "#1d2433" } },
  { id: "pink", name: "Pink",
    day: { bg: "#faf0f3", card: "#ffffff", nav: "#ffffff", track: "#e9d4db", text: "#24161b", soft: "#69545c", line: "#eadbe0", edge: "#987e87", main: "#9d1e60", onMain: "#ffffff" },
    night: { bg: "#1d1316", card: "#302327", nav: "#271b1f", track: "#413036", text: "#f7f1f3", soft: "#c4b4b9", line: "#403036", edge: "#836972", main: "#ffb0ce", onMain: "#240e17" } },
  { id: "cherry", name: "Cherry",
    day: { bg: "#fcf0ef", card: "#ffffff", nav: "#ffffff", track: "#edd4d3", text: "#261515", soft: "#6c5452", line: "#eddbda", edge: "#9c7d7c", main: "#ab0525", onMain: "#ffffff" },
    night: { bg: "#1e1212", card: "#322222", nav: "#281b1a", track: "#43302f", text: "#f8f0f0", soft: "#c7b4b3", line: "#42302f", edge: "#876967", main: "#feb5b1", onMain: "#270d0d" } },
  { id: "peach", name: "Peach",
    day: { bg: "#faf1eb", card: "#ffffff", nav: "#ffffff", track: "#e9d7cc", text: "#24180f", soft: "#69574b", line: "#eaddd5", edge: "#978172", main: "#8b4501", onMain: "#ffffff" },
    night: { bg: "#1d140e", card: "#30241d", nav: "#261c16", track: "#403229", text: "#f6f1ee", soft: "#c4b6ad", line: "#3f322a", edge: "#826d5e", main: "#feb98a", onMain: "#241104" } },
  { id: "mint", name: "Mint",
    day: { bg: "#edf5ef", card: "#ffffff", nav: "#ffffff", track: "#cfe0d4", text: "#111e15", soft: "#4e6053", line: "#d7e3da", edge: "#768d7d", main: "#016d3c", onMain: "#ffffff" },
    night: { bg: "#101912", card: "#1e2a22", nav: "#17221b", track: "#2b3930", text: "#eff4f0", soft: "#afbdb3", line: "#2c3930", edge: "#627869", main: "#8ae1aa", onMain: "#051b0e" } },
  { id: "sky", name: "Sky",
    day: { bg: "#edf4fb", card: "#ffffff", nav: "#ffffff", track: "#cfdceb", text: "#121c26", soft: "#4e5c6b", line: "#d7e1eb", edge: "#77889b", main: "#025da1", onMain: "#ffffff" },
    night: { bg: "#10171e", card: "#1f2831", nav: "#182028", track: "#2b3742", text: "#eff3f7", soft: "#b0bac6", line: "#2c3741", edge: "#627486", main: "#a3cffe", onMain: "#071727" } },
  { id: "lavender", name: "Lavender",
    day: { bg: "#f4f1fa", card: "#ffffff", nav: "#ffffff", track: "#ddd7e9", text: "#1c1825", soft: "#5d576a", line: "#e1ddea", edge: "#898299", main: "#6b3baa", onMain: "#ffffff" },
    night: { bg: "#17141d", card: "#282530", nav: "#201d27", track: "#373241", text: "#f3f1f7", soft: "#bbb6c4", line: "#373340", edge: "#746d83", main: "#d4bdff", onMain: "#191125" } },
  { id: "mono", name: "Mono",
    day: { bg: "#f3f3f3", card: "#ffffff", nav: "#ffffff", track: "#dbdbdb", text: "#1b1b1b", soft: "#5b5b5b", line: "#dfdfdf", edge: "#868686", main: "#2e2e2e", onMain: "#ffffff" },
    night: { bg: "#161616", card: "#272727", nav: "#1f1f1f", track: "#353535", text: "#f2f2f2", soft: "#b9b9b9", line: "#353535", edge: "#717171", main: "#ffffff", onMain: "#161616" } }
];

export const DEFAULT = { theme: "hintmark", mode: "auto", spoken: LOOKS[0].spoken, printed: LOOKS[0].printed };

const pick = (list, id, otherwise) => list.some(one => one.id === id) ? id : otherwise;
function readLine(data, otherwise) {
  return line(pick(COLORS, data?.color, otherwise.color), pick(FONTS, data?.font, otherwise.font), pick(OUTLINES, data?.outline, otherwise.outline),
    pick(BACKS, data?.back, otherwise.back), OPACITIES.includes(data?.opacity) ? data.opacity : otherwise.opacity);
}
/** Checks a kept style. What this version does not know becomes the usual. */
export const readStyle = data => ({ theme: pick(THEMES, data?.theme, DEFAULT.theme), mode: pick(MODES, data?.mode, DEFAULT.mode),
  spoken: readLine(data?.spoken, DEFAULT.spoken), printed: readLine(data?.printed, DEFAULT.printed) });
export const sameStyle = (a, b) => JSON.stringify(readStyle(a)) === JSON.stringify(readStyle(b));

/** The CSS of one line. The size of the letters is up to the place that shows it. */
export function lineCss(look) {
  const find = (list, id) => list.find(one => one.id === id);
  const font = find(FONTS, look.font), outline = find(OUTLINES, look.outline).width;
  const strength = Math.round(look.opacity * 2.55).toString(16).padStart(2, "0");
  return {
    color: find(COLORS, look.color).hex,
    "background-color": find(BACKS, look.back).hex + strength,
    "font-family": `${font.id === "clean" ? "" : `"Hintmark ${font.id}", `}"Segoe UI", Roboto, system-ui, sans-serif`,
    "font-weight": font.weight,
    "font-size": `${font.scale}em`,
    "-webkit-text-stroke": outline ? `${outline}em ${look.color === "black" ? "#ffffff" : "#000000"}` : "0",
    "paint-order": "stroke fill",
  };
}
/** Where the lines usually are, as a part of the height of the video. Captions are often printed at the bottom. A spoken
 *  line with a strong background sits right on them. With less, both would be hard to read, so it goes just above. */
export const usualPlaces = spoken => ({ top: .05, bottom: spoken.opacity >= 75 ? .09 : .165 });
export const dress = (element, look) => { for (const [name, value] of Object.entries(lineCss(look))) element.style.setProperty(name, value); };
