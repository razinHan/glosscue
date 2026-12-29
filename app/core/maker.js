// Your videos, and the work of making their subs. The website does it in its tab, the extension in a hidden page.
import { kept, change, Problem } from "./keep.js";
import { EMPTY_PACK, contextFor } from "./pack.js";
import { askGemini, askPatiently, myKey, Refused } from "./gemini.js";
import { targetLanguage } from "../languages/index.js";
import * as making from "./making.js";

const now = () => Date.now() / 1000;
const wait = seconds => new Promise(done => setTimeout(done, seconds * 1000));

// ---------- the list ----------
export const videos = () => kept.get("videos", []);
const setVideo = (id, changes) => change("videos", [], list => list.map(v => v.id === id ? { ...v, ...changes } : v));

/** Puts a video on the list, or changes it when it is there. */
export async function addVideo({ id, title, seconds = 0, published = 0, channel = "" }, status, message = "") {
  if (!making.isVideoId(id)) throw new Problem("That is not a YouTube video link.");
  await change("videos", [], list => {
    const old = list.find(v => v.id === id);
    const about = { title: String(title).slice(0, 200), seconds: Math.floor(seconds) || old?.seconds || 0, published: published || old?.published || 0, channel: String(channel).slice(0, 100) };
    if (old) return list.map(v => v.id === id ? { ...v, ...about, status, message } : v);
    return [{ id, titleTo: "", message, status, done: 0, total: 0, readyUntil: 0, made: 0, maker: "gemini", added: now(), ...about }, ...list];
  });
}

export async function orderSubs(video) {
  if (!await myKey()) throw new Problem("Add your Gemini key in Settings first.");
  if (!(video.seconds > 0 && video.seconds < 12 * 3600)) throw new Problem("I can't use this video. It may be live, private or deleted.");
  await addVideo(video, "waiting");
}
export const tryAgain = id => setVideo(id, { status: "waiting", message: "" });
export const skipVideo = id => setVideo(id, { status: "skipped", message: "You skipped it." });

export async function removeVideo(id) {
  if ((await videos()).find(v => v.id === id)?.status === "working") throw new Problem("Its subs are being made right now. Remove it when they are done.");
  await change("videos", [], list => list.filter(v => v.id !== id));
  for (const name of [`subs ${id}`, `fixes ${id}`, `context ${id}`, ...await kept.names(`piece ${id} `)]) await kept.delete(name);
}

// ---------- the subs ----------
export async function subsOf(id) {
  const lines = await kept.get(`subs ${id}`);
  return lines && making.withFixes(lines, await kept.get(`fixes ${id}`, {}));
}

/** Changes one line. It also waits on the Context page, because the fix may hold a word worth keeping. */
export async function fixLine(id, line, text) {
  text = text.trim().slice(0, 500);
  if (!text || text === line.text) return;
  await change(`fixes ${id}`, {}, fixes => ({ ...fixes, [making.lineKey(line)]: text }));
  await change("pack", EMPTY_PACK, pack => ({ ...pack, waiting: [...pack.waiting, { id: crypto.randomUUID(), from: line.from, old: line.text, new: text }].slice(-50) }));
}

// ---------- making them ----------
async function make(video) {
  const { id } = video, length = Math.floor(video.seconds), pieces = making.splitVideo(length);
  const target = targetLanguage(await kept.get("target"));
  // A video keeps the context it started with. Otherwise a new word would not fit its finished parts.
  let context = await kept.get(`context ${id}`);
  if (context === undefined) await kept.set(`context ${id}`, context = contextFor(await kept.get("pack", EMPTY_PACK)));

  const finished = async () => (await Promise.all(pieces.map(([start]) => kept.get(`piece ${id} ${start}`))))
    .map((piece, i) => piece && { start: pieces[i][0], ...piece }).filter(Boolean);
  const show = async (status, message, more = {}) => {
    const done = await finished(), have = new Set(done.map(piece => piece.start));
    if (done.length) await kept.set(`subs ${id}`, making.joinPieces(done.map(piece => [piece.start, piece.lines])));
    const missing = pieces.find(([start]) => !have.has(start));
    await setVideo(id, { status, message, done: done.length, total: pieces.length, readyUntil: missing ? missing[0] : length, ...more });
  };
  await show("working", "");

  if (!video.titleTo) try { // a title never stops the real work
    const title = JSON.parse(await askGemini(making.TITLES_MODEL, making.titleRequest(video.title, target, context), false))[0];
    await setVideo(id, { titleTo: String(title).trim().slice(0, 200) });
  } catch { /* it keeps its own title */ }

  const have = new Set((await finished()).map(piece => piece.start)), todo = pieces.filter(([start]) => !have.has(start));
  const failed = [];
  let stopped = "";
  const worker = async number => {
    await wait(number * (globalThis.hintmarkTest?.gap ?? 6)); // if Google is busy, only the first part finds out
    for (let piece; !stopped && (piece = todo.shift());) {
      const [from, to] = making.askedPart(piece, length);
      try {
        const { text, model } = await askPatiently(making.subsRequest(id, from, to, making.promptFor(from, to, target, context)),
          { stopped: () => stopped, waiting: message => setVideo(id, { message }) });
        await kept.set(`piece ${id} ${piece[0]}`, { lines: making.readPiece(text, piece, length), model });
      } catch (problem) {
        // Start nothing new, but let running parts finish, because their requests are spent. An odd answer costs only its own part.
        if (problem instanceof Refused) stopped ||= problem.message;
        else failed.push(`${making.clock(piece[0])} to ${making.clock(piece[1])}`);
      }
      await show("working", "");
    }
  };
  await Promise.all([0, 1, 2, 3].slice(0, todo.length).map(worker)); // more would pass the free limit for one minute

  if (stopped) return show("paused", stopped);
  const done = await finished();
  if (failed.length) return show(done.length ? "incomplete" : "failed", `These parts did not work: ${failed.sort().join(", ")}`);
  const light = done.filter(piece => piece.model.includes("lite")).length; // you should know, because its subs can be worse
  return show("ready", light ? `Made ${light < pieces.length ? "partly " : ""}with the lighter Gemini model.` : "", { made: now() });
}

/** Makes the waiting videos one after another. Only one tab does this. */
export const work = () => navigator.locks.request("hintmark making", { ifAvailable: true }, async lock => {
  if (!lock) return;
  // A video that was busy when the last tab was closed goes on. Its finished parts are not made again.
  await change("videos", [], list => list.map(v => v.status === "working" ? { ...v, status: "waiting" } : v));
  for (let next; (next = (await videos()).findLast(v => v.status === "waiting"));) {
    try {
      await make(next);
    } catch (problem) {
      console.error(problem);
      await setVideo(next.id, { status: "failed", message: "Something unexpected went wrong. Try again." });
    }
  }
});
