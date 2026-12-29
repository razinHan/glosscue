// Everything that is sent to Google goes through this file, with your own key.
import { kept, change, Problem } from "./keep.js";
import * as making from "./making.js";

const GOOGLE = "https://generativelanguage.googleapis.com/v1/models";
const FREE = 20; // free requests a day for the best model, as developers report it. Google does not publish it
const PAUSE = 60_000, LONG = 6 * 3_600_000; // milliseconds that a busy or a used up model rests

/** later: the same request may work in a few minutes. other: another model may do it now. */
export class Refused extends Problem {
  constructor(message, later, other = later) { super(message); Object.assign(this, { later, other }); }
}
const NONE_LEFT = "You used all free requests of today. New ones come at midnight in California.";
const BUSY = "Google is too busy right now.";

// ---------- your key ----------
export const myKey = () => kept.get("key", "");

export async function saveKey(key) {
  key = String(key).trim();
  if (key) {
    const answer = await fetch(`${GOOGLE}/${making.MODEL}`, { headers: { "x-goog-api-key": key } })
      .catch(() => { throw new Problem("I can't reach Google. Check your internet."); });
    if ([400, 401, 403].includes(answer.status)) throw new Problem("Google did not accept that key. Copy it again.");
    if (!answer.ok) throw new Problem(`Google had a problem (${answer.status}). Try again later.`);
  }
  resting.clear(); // another key has its own limits
  await change("count", {}, () => ({}));
  await kept.set("key", key);
}

// ---------- counting requests ----------
/** Google starts a new day at midnight in California. */
const today = () => new Intl.DateTimeFormat("en-CA", { timeZone: "America/Los_Angeles", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());

const count = ({ answered = 0, busy = 0, limit = 0 } = {}) => change("count", {}, old => {
  const day = today(), same = old.day === day;
  return { day, limit: limit || old.limit || 0, used: Math.max((same ? old.used : 0) + answered, limit), busy: (same ? old.busy : 0) + busy };
});

/** sure: Google itself told the limit. */
export async function requestsToday() {
  const { limit, used } = await count();
  return { used, free: limit || FREE, sure: !!limit };
}

// ---------- which model ----------
const resting = new Map(); // model → { until, long }. A busy model rests, so no request is wasted on it
const rest = (model, long) => resting.set(model, { until: Date.now() + (long ? LONG : globalThis.glosscueTest?.pause ?? PAUSE), long });
const rests = model => (resting.get(model)?.until ?? 0) > Date.now();

async function usedUp(model) {
  if (rests(model) && resting.get(model).long) return true;
  const { limit, used } = await count();
  return model === making.MODEL && limit > 0 && used >= limit;
}
async function nextModel(tried) {
  for (const model of making.MODELS) if (!tried.has(model) && !rests(model) && !await usedUp(model)) return model;
  return null;
}

// ---------- one request ----------
/** main: a request for subs. Titles are extra, and never change which models rest. */
export async function askGemini(model, body, main = true) {
  const key = await myKey(), best = main && model === making.MODEL;
  if (!key) throw new Refused("Add your Gemini key in Settings first.", false);
  let answer, text;
  try { // as a stream, because a browser gives up when nothing arrives for minutes
    answer = await fetch(`${GOOGLE}/${model}:streamGenerateContent?alt=sse`, { method: "POST", body: JSON.stringify(body),
      headers: { "Content-Type": "application/json", "x-goog-api-key": key } });
    text = await answer.text();
  } catch {
    if (best) await count({ busy: 1 });
    if (main) rest(model);
    throw new Refused("The connection to Google was lost.", true);
  }
  if (answer.ok) {
    if (best) await count({ answered: 1 });
    return making.answerText(text.split(/\r?\n/).filter(row => row.startsWith("data:")).map(row => JSON.parse(row.slice(5))));
  }
  const code = answer.status, limit = code === 429 ? making.dailyLimit(text) : null;
  if (best) await count(limit ? { limit } : code >= 500 ? { busy: 1 } : code !== 429 ? { answered: 1 } : {});
  if (main && (code === 429 || code >= 500)) rest(model, !!limit);
  else if (main && (code === 404 || !best)) rest(model, true); // this one can't do it
  if (limit) throw new Refused(NONE_LEFT, false, true);
  if (code === 429) throw new Refused("You reached the free limit for now.", true);
  if ([400, 401, 403].includes(code)) throw new Refused("Google refused. Check your Gemini key, and that the video is public.", false, main && !best);
  if (code === 404) throw new Refused("Google can't find the model or the video.", false, true);
  throw new Refused(BUSY, true);
}

/** Asks the best model that has room. When none has, it waits and tries again a few times. Gives the text and the model. */
export async function askPatiently(body, { stopped, waiting }) {
  const waits = globalThis.glosscueTest?.waits ?? [65, 130, 260]; // seconds. Over a minute, because of the limit for one minute
  for (const seconds of [...waits, null]) {
    const tried = new Set();
    let problem = new Refused(BUSY, true);
    for (let model; (model = await nextModel(tried));) {
      tried.add(model);
      try {
        return { text: await askGemini(model, body), model };
      } catch (refused) {
        if (!(refused instanceof Refused) || !refused.other || stopped()) throw refused;
        if (refused.later) problem = refused;
      }
    }
    if ((await Promise.all(making.MODELS.map(usedUp))).every(Boolean)) throw new Refused(NONE_LEFT, false);
    if (seconds === null) throw problem;
    await waiting(`${problem.message} Trying again in ${Math.floor(seconds / 60) + 1} min.`);
    await new Promise(done => setTimeout(done, seconds * 1000));
    if (stopped()) throw problem;
  }
}
