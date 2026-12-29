// Cutting live speech into sentences. Speech recognition sends a text that keeps changing while somebody talks.
import { isWhole, letters } from "../languages/index.js";

/** What comes after the first n letters. Spaces and signs don't count, because Google still changes those. */
export function after(text, n) {
  let i = 0;
  for (; i < text.length && n > 0; i++) if (letters(text[i])) n--;
  while (i < text.length && !letters(text[i])) i++;
  return text.slice(i);
}

/** Parts as one sentence, without the full stops between them. */
export const asOne = parts => parts.map((part, i) => i < parts.length - 1 ? part.replace(/[. 。]+$/, "") : part).join(" ");

/** Turns the changing text into phrases that are finished. People can talk for a minute without a pause, so a sentence
 *  that stays the same twice counts as finished, and a very long one is cut at a word. */
export class Phrases {
  constructor(finished, language) {
    Object.assign(this, { finished, language, last: "" });
    this.reset();
  }
  reset() { this.text = ""; this.used = 0; this.taken = ""; this.before = ""; }
  get rest() { return after(this.text, this.used).trim(); }

  /** The rules below were measured with Korean, where 45 letters fill a line. Other scripts need more letters for the same words. */
  size(text, korean) { return Math.round(korean * this.language.lineLength(text) / 45); }

  /** A new version of the text. Google rewrites words, so look for where the last finished phrase ended instead of only counting. */
  now(text) {
    this.text = text;
    const all = letters(text), used = this.used;
    for (let n = Math.min(this.size(text, 8), this.taken.length); n > this.size(text, 2); n--) {
      const end = this.taken.slice(-n), places = [];
      for (let i = all.indexOf(end); i >= 0; i = all.indexOf(end, i + 1)) if (Math.abs(i + n - used) < this.size(text, 20)) places.push(i + n);
      if (!places.length) continue;
      this.used = places.sort((a, b) => Math.abs(a - used) - Math.abs(b - used))[0];
      return;
    }
  }

  hear(text) {
    // A new text can begin with the last words of the one before
    for (let n = Math.min(this.size(text, 30), letters(text).length); n > this.size(text, 2); n--)
      if (this.last.endsWith(letters(text).slice(0, n))) { text = after(text, n); break; }
    this.now(text);
    const rest = this.rest, end = [...rest.matchAll(/[.?!…]+(?=\s|$)|[。？！]+/g)].at(-1);
    if (end) {
      const done = rest.slice(0, end.index + end[0].length);
      if (letters(done).length > this.size(rest, 3) && letters(this.before).startsWith(letters(done))) this.take(done);
    } else if (letters(rest).length > this.size(rest, 48)) {
      const words = rest.split(/\s+/);
      const keep = words.length > 1 ? words.slice(0, Math.max(1, Math.floor(words.length * .75))).join(" ") : rest.slice(0, this.size(rest, 36)); // Japanese has no spaces
      if (letters(this.before).startsWith(letters(keep))) this.take(keep);
    }
    this.before = this.rest;
  }
  take(part) {
    this.used += letters(part).length;
    this.taken += letters(part);
    this.finished(part.trim());
  }
  /** Google says that this text is final. */
  end(text) {
    if (text) this.now(text);
    const rest = this.rest;
    if (letters(rest).length > 1) this.finished(rest);
    this.last = letters(this.text).slice(-this.size(this.text, 30));
    this.reset();
  }
}

/** Puts phrases together until the sentence is whole. This is what stops lines like "We always." / "is the album." */
export class Sentence {
  constructor(language) { Object.assign(this, { language, parts: [] }); }
  get text() { return asOne(this.parts); }
  /** Is there no room for this phrase any more? Then what is there has to become a line first. */
  isFull(phrase) {
    const joined = asOne([...this.parts, phrase]);
    return this.parts.length > 0 && letters(joined).length > this.language.lineLength(joined) + 10;
  }
  add(phrase) { this.parts.push(phrase); }
  get whole() { return isWhole(this.parts.at(-1) ?? "", this.language) || isWhole(this.text, this.language); }
  /** One word alone means little. */
  get tiny() { return letters(this.text).length < this.language.lineLength(this.text) * .15; }
  clear() { this.parts = []; }
}
