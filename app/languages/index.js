// All languages. A new one is one small file and one line here.
import general from "./general.js";
import japanese from "./japanese.js";
import korean from "./korean.js";
import malay from "./malay.js";
import spanish from "./spanish.js";

/** Languages that people speak in a live. In finished videos the AI finds the language itself. */
export const SPOKEN = [korean, japanese, malay, spanish, general];
export const spokenLanguage = code => SPOKEN.find(language => language.code === code) ?? general;

/** Languages of the subs. English is the only one for now. */
export const TARGETS = [{ code: "en", name: "English" }];
export const targetLanguage = code => TARGETS.find(language => language.code === code) ?? TARGETS[0];

export { isDense } from "./general.js";

/** Is this the end of a line? Either the sentence is finished, or there is enough for one line. */
export const isWhole = (text, language) => letters(text).length >= language.lineLength(text) || language.ends(text);

/** The text without spaces and signs. Speech recognition changes those all the time. */
export const letters = text => text.replace(/[\s.,?!~…·'"“”‘’。、！？«»-]/g, "");
