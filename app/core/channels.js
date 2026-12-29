// Following channels without a second key: YouTube has a public feed of the newest uploads of every channel.
// Only the extension can read it, because YouTube does not let other websites do so.
import { kept, change, Problem } from "./keep.js";
import { addVideo, videos } from "./maker.js";

const EVERY = 15 * 60; // seconds
export const isChannelId = id => /^UC[\w-]{22}$/.test(id);
export const channels = () => kept.get("channels", []);

const words = text => text.replace(/&(amp|lt|gt|quot|#39|apos);/g, (_, name) => ({ amp: "&", lt: "<", gt: ">", quot: "\"" })[name] ?? "'");
/** The uploads in a feed, newest first. Shorts are left out. */
export function readFeed(text) {
  const inside = (entry, tag) => words(entry.match(new RegExp(`<${tag}>([^<]*)</${tag}>`))?.[1] ?? "");
  return text.split("<entry>").slice(1).filter(entry => !entry.includes("youtube.com/shorts/")).map(entry => ({
    id: inside(entry, "yt:videoId"), title: inside(entry, "title"), channel: inside(entry, "name"), published: Date.parse(inside(entry, "published")) / 1000 || 0,
  })).filter(video => /^[\w-]{11}$/.test(video.id));
}

async function feedOf(id) {
  const answer = await fetch(`https://www.youtube.com/feeds/videos.xml?channel_id=${id}`, { credentials: "omit" }).catch(() => null);
  if (!answer?.ok) throw new Problem("YouTube's list of new videos does not answer right now. This happens now and then. Try again later.");
  return readFeed(await answer.text());
}

/** What is there already counts as seen, so only new videos appear. */
export async function follow({ id, title }) {
  if (!isChannelId(id)) throw new Problem("I can't find the channel of this video.");
  const seen = (await feedOf(id).catch(() => [])).map(video => video.id);
  await change("seen", [], list => [...new Set([...list, ...seen])].slice(-1000));
  await change("channels", [], list => [...list.filter(c => c.id !== id), { id, title: String(title).slice(0, 100), since: Date.now() / 1000 }]);
}
export const unfollow = id => change("channels", [], list => list.filter(c => c.id !== id));

/** Looks for new uploads. This needs no key and spends no requests. Gives how many are new. */
export async function look(always = false) {
  if (!always && Date.now() / 1000 - await kept.get("looked", 0) < EVERY) return 0;
  await kept.set("looked", Date.now() / 1000);
  let found = 0, problem = null;
  for (const channel of await channels()) {
    let uploads;
    try { uploads = await feedOf(channel.id); } catch (trouble) { problem = trouble; continue; }
    const seen = new Set(await kept.get("seen", [])), known = new Set((await videos()).map(v => v.id));
    for (const video of uploads) {
      // The feed was down when you followed? Then only what came after that is new.
      if (seen.has(video.id) || known.has(video.id) || video.published < channel.since - 86_400) continue;
      await addVideo({ ...video, channel: channel.title }, "new");
      found++;
    }
    await change("seen", [], list => [...new Set([...list, ...uploads.map(v => v.id)])].slice(-1000));
  }
  if (problem && !found) throw problem;
  return found;
}
