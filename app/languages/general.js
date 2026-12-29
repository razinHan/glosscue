// Rules that fit every language. A file for one language only has to say what is different.

/** Scripts where one letter is a whole syllable or word. A subtitle line needs fewer of them. */
const DENSE = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7a3]/;
export const isDense = text => DENSE.test(text);

export default {
  code: "auto",
  name: "Any language",
  speech: "",      // the code for Google's live speech recognition. Empty: it finds the language itself
  tested: false,   // live subs say "beta" until somebody has really tested this language
  hint: "",        // one more sentence for the AI, if a language needs it
  /** Letters that fill one subtitle line. */
  lineLength: text => isDense(text) ? 45 : 95,
  /** Is this the end of a sentence? A full stop, a question mark or an exclamation mark, also in other scripts. */
  ends: text => /[.!?…。！？؟।]["'”’»)」』]*\s*$/.test(text),
};
