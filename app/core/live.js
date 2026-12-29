// Live subs, in the background of the extension. The sound of the player goes to Google in small pieces, the words come
// back, and every whole sentence is translated with your context. Nothing is saved.
import { kept } from "./keep.js";
import { EMPTY_PACK } from "./pack.js";
import { myKey } from "./gemini.js";
import { spokenLanguage, targetLanguage, letters } from "../languages/index.js";
import { asOne, Phrases, Sentence } from "./phrases.js";
import { liveOrders, Translator, vocabularyOf } from "./translator.js";

const SOCKET = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
/** The newest first. The older one helps when Google does not offer it. */
const HEARS = ["gemini-transcribe-live-1", "gemini-3.5-transcribe-live"];
/** Hears and translates in one go. Simpler and less exact with names, so it is only the reserve. */
const RESERVE = ["gemini-4-live-translate", "gemini-3.5-live-translate-preview"];
const TURN = 8.5 * 60_000;   // Google ends a connection after 10 minutes, so a new one takes over before that
const HOLD = 2200;           // how long an unfinished sentence waits for its other half
const DRAFT_EVERY = 2500;
const sleep = time => new Promise(done => setTimeout(done, time));

export class Live {
  constructor(port, { key, pack, language, target }) {
    Object.assign(this, { port, key, pack, language, target, reserve: false, model: 0, tries: 0, over: false, heard: Date.now(),
      waiting: [], queue: [], sentenceAt: 0, shown: null, working: false, round: 0, drafting: false, drafted: 0, lastDraft: "", fast: "" });
    this.translator = new Translator(key, pack, language, target);
    this.sentence = new Sentence(language);
    this.phrases = new Phrases(text => this.finish(text), language);
    this.connect();
    // Google ends a connection that is quiet for two minutes, for example while you paused
    this.awake = setInterval(() => { if (Date.now() - this.heard > 50_000) this.send(btoa("\0".repeat(3200))); }, 10_000);
  }
  tell(message) { try { this.port.postMessage(message); } catch { this.stop(); } }

  // ---------- the connection ----------
  setup() {
    if (this.reserve) return { model: `models/${RESERVE[this.model]}`, systemInstruction: { parts: [{ text: liveOrders(this.pack, this.language, this.target) }] },
      inputAudioTranscription: {}, outputAudioTranscription: {},
      generationConfig: { responseModalities: ["AUDIO"], translationConfig: { targetLanguageCode: this.target.code } } };
    const customVocabulary = vocabularyOf(this.pack);
    return { model: `models/${HEARS[this.model]}`, generationConfig: { responseModalities: ["TEXT"] },
      inputAudioTranscription: { languageCodes: this.language.speech ? [this.language.speech] : [], mode: "VERBATIM", ...(customVocabulary.length && { customVocabulary }) } };
  }

  /** Opens a connection. The old one goes on until the new one is ready, so nothing is lost. */
  connect() {
    if (this.over) return;
    const socket = new WebSocket(`${SOCKET}?key=${encodeURIComponent(this.key)}`); // the only way that Google offers for browsers
    socket.binaryType = "arraybuffer";
    let ready = false;
    const begin = () => {
      if (ready || this.over || socket.readyState !== WebSocket.OPEN) return;
      ready = true;
      const old = this.socket;
      this.socket = socket;
      if (old) setTimeout(() => old.close(), 2500); // its last words may still come
      for (const sound of this.waiting.splice(0)) this.send(sound);
      this.tell({ state: "on" });
      clearTimeout(this.next);
      this.next = setTimeout(() => this.connect(), TURN);
    };
    socket.onopen = () => {
      socket.send(JSON.stringify({ setup: this.setup() }));
      setTimeout(begin, 2000); // in case Google does not say that it is ready
    };
    socket.onmessage = event => {
      let message;
      try { message = JSON.parse(typeof event.data === "string" ? event.data : new TextDecoder().decode(event.data)); } catch { return; }
      if (message.setupComplete) begin();
      if (message.goAway && this.socket === socket) this.connect();
      if (message.serverContent) {
        this.tries = 0;
        this.hear(message.serverContent);
      }
      // Sometimes a phrase ends without a final text
      const activity = (message.voiceActivity ?? message.serverContent?.voiceActivity)?.voiceActivityType ?? JSON.stringify(message.voiceActivity ?? "");
      if (!this.reserve && activity.includes("ACTIVITY_END")) {
        clearTimeout(this.missing);
        if (this.phrases.text) this.missing = setTimeout(() => this.phrases.end(""), 1500);
      }
    };
    socket.onclose = event => this.closed(socket, event);
  }

  closed(socket, { reason }) {
    if (this.over || this.socket && this.socket !== socket) return; // an old one
    this.socket = null;
    clearTimeout(this.next);
    if (/not found|not supported/i.test(reason) && this.model === 0) {
      this.model = 1;
      return this.connect();
    }
    const why = /api.?key|permission|not valid|unauth/i.test(reason) ? "Google did not accept your Gemini key. Add it again in Settings."
      : /not found|not supported|invalid argument|unknown name/i.test(reason) ? "Google does not offer this live model any more. Look for a new version of Hintmark." : "";
    if (why || ++this.tries > 6) {
      this.tell({ state: "off", problem: why || (/quota|exhaust|rate/i.test(reason) ? "Google's free limit for live subs is reached. Try again later." : "I can't reach Google's live service. Try again in a few minutes.") });
      return this.stop();
    }
    this.tell({ state: "again" });
    setTimeout(() => this.connect(), Math.min(10_000, 600 * 2 ** this.tries));
  }

  // ---------- sound out ----------
  send(sound) {
    this.heard = Date.now();
    if (this.socket?.readyState === WebSocket.OPEN) this.socket.send(JSON.stringify({ realtimeInput: { audio: { data: sound, mimeType: "audio/pcm;rate=16000" } } }));
    else if (this.waiting.push(sound) > 60) this.waiting.shift(); // the last 8 seconds
  }
  /** A short silence, or you paused the video. Google then sends the final text at once. */
  pause() {
    if (this.socket?.readyState === WebSocket.OPEN) this.socket.send(JSON.stringify({ realtimeInput: { audioStreamEnd: true } }));
  }

  // ---------- words in ----------
  hear(content) {
    if (this.reserve) return this.hearBoth(content);
    const soon = content.interimInputTranscription?.text, sure = content.inputTranscription?.text;
    if (soon) {
      clearTimeout(this.missing); // the next phrase has begun, or this one goes on
      this.phrases.hear(soon);
      this.draft();
    }
    if (sure) {
      clearTimeout(this.missing);
      this.phrases.end(sure);
    } else if (content.generationComplete) this.phrases.end("");
  }

  /** The reserve: the translation comes ready, in small bits. */
  hearBoth(content) {
    const show = text => this.tell({ line: text });
    this.fast += content.outputTranscription?.text ?? "";
    for (let end; (end = /^(.*?[.?!…]+)(\s+|$)/s.exec(this.fast)) && (end[2] || content.turnComplete || content.generationComplete);) {
      if (end[1].trim().length > 1) show(end[1].trim());
      this.fast = this.fast.slice(end[0].length);
    }
    if (this.fast.length > 110) { show(this.fast.trim()); this.fast = ""; }
    clearTimeout(this.quiet);
    if (this.fast.trim()) this.quiet = setTimeout(() => { if (this.fast.trim()) show(this.fast.trim()); this.fast = ""; }, 1800);
    if (content.outputTranscription) this.tell({ draft: this.fast.trim(), steady: true });
  }

  // ---------- whole sentences ----------
  /** A finished phrase. What comes in while Google still translates waits in a row, so nothing is lost. */
  finish(phrase) {
    this.round++;
    this.queue.push({ phrase, at: performance.now() });
    this.work();
  }

  async work() {
    if (this.working) return;
    this.working = true;
    while ((this.queue.length || this.sentence.parts.length) && !this.over && !this.reserve) await this.step();
    this.working = false;
  }

  async step() {
    if (!this.queue.length) { // an unfinished sentence waits for its other half
      if (performance.now() - this.sentenceAt < (this.phrases.rest ? 7000 : HOLD)) return sleep(100);
      return this.close();
    }
    if (this.sentence.isFull(this.queue[0].phrase)) return this.close(); // too long to read as one line
    const next = this.queue.shift(), before = [...this.sentence.parts];
    this.sentence.add(next.phrase);
    this.sentenceAt = next.at;
    const { whole, tiny, text } = this.sentence;
    if (!whole && (this.queue.length || tiny)) { // the next part is here already, or it means little alone
      this.shown = null;
      return;
    }
    const found = await this.translator.say(text, { open: !whole });
    if (this.over) return;
    if (found && whole) this.line(text, found.text);
    else if (found) { // shown at once, but it can still grow
      this.shown = found.text;
      if (found.text && !this.queue.length) this.tell({ draft: found.text });
    } else if (this.translator.usedUp) {
      Object.assign(this, { reserve: true, model: 0, queue: [] }); // this one needs no translating requests
      this.sentence.clear();
      this.tell({ reserve: true });
      this.connect();
    } else if (performance.now() - next.at < 15_000) { // once more
      this.sentence.parts = before;
      this.queue.unshift(next);
      await sleep(500);
    } else this.sentence.clear();
  }

  /** Nothing more came, or it is long enough: what is there becomes a line. */
  async close() {
    const { text } = this.sentence, found = this.shown ?? (await this.translator.say(text))?.text;
    if (this.over) return;
    if (found !== undefined) this.line(text, found);
    this.sentence.clear();
    this.shown = null;
  }

  line(from, text) {
    if (text) this.translator.remember(from, text);
    this.tell({ line: text });
    this.sentence.clear();
    this.shown = null;
  }

  /** The newest phrase, while the person is still talking. */
  async draft() {
    const now = this.phrases.rest, text = asOne([...this.sentence.parts, now]);
    if (this.drafting || letters(now).length < this.language.lineLength(now) * .3 || Date.now() - this.drafted < DRAFT_EVERY || text === this.lastDraft) return;
    Object.assign(this, { drafting: true, drafted: Date.now(), lastDraft: text });
    const round = this.round, found = await this.translator.say(text, { draft: true });
    this.drafting = false;
    if (found?.text && round === this.round && !this.over) this.tell({ draft: found.text });
  }

  stop() {
    this.over = true;
    for (const timer of [this.next, this.quiet, this.missing]) clearTimeout(timer);
    clearInterval(this.awake);
    this.socket?.close();
  }
}

/** The YouTube page opens this line and sends its sound over it. When the page closes, the live subs end. */
export function listen(port) {
  let live = null, closed = false;
  port.onDisconnect.addListener(() => { closed = true; live?.stop(); });
  port.onMessage.addListener(async message => {
    if (message.start) {
      const [key, pack, target] = [await myKey(), await kept.get("pack", EMPTY_PACK), await kept.get("target")];
      if (closed) return;
      if (!key) return port.postMessage({ state: "off", problem: "Add your Gemini key first." });
      live?.stop();
      live = new Live(port, { key, pack, language: spokenLanguage(message.start), target: targetLanguage(target) });
    } else if (message.sound) live?.send(message.sound);
    else if (message.pause) live?.pause();
  });
}
