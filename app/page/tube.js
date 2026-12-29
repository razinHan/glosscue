// YouTube's own player inside our page. We only talk to it with messages, so no code from YouTube runs here.
// It also tells the title and the length of a video, so nobody needs a second key for that.
import { h } from "./parts.js";

const PLACE = "https://www.youtube-nocookie.com";

/** Makes a player. changed gets { title, seconds, live, now, problem } every time something is new. */
export function tube(id, changed) {
  const frame = h("iframe.tube", { title: "YouTube video", allow: "autoplay; encrypted-media; fullscreen; picture-in-picture", referrerPolicy: "strict-origin-when-cross-origin",
    src: `${PLACE}/embed/${id}?enablejsapi=1&playsinline=1&cc_load_policy=0&origin=${encodeURIComponent(location.origin)}` });
  const about = { title: "", seconds: 0, live: false, now: 0, problem: 0 };
  let heard = false;
  const tell = message => frame.contentWindow?.postMessage(JSON.stringify({ id: 1, channel: "widget", ...message }), PLACE);
  const listen = event => {
    if (event.source !== frame.contentWindow || event.origin !== PLACE) return;
    let message;
    try { message = JSON.parse(event.data); } catch { return; }
    heard = true;
    if (message.event === "onError") about.problem = Number(message.info) || 1;
    const { videoData, duration, currentTime } = message.info ?? {};
    if (videoData?.title) Object.assign(about, { title: String(videoData.title), live: !!videoData.isLive });
    if (Number.isFinite(duration) && duration > 0) about.seconds = duration;
    if (Number.isFinite(currentTime)) about.now = currentTime;
    changed({ ...about });
  };
  addEventListener("message", listen);
  const timer = setInterval(() => { // it only answers after it is loaded, so ask until it does
    if (heard) return clearInterval(timer);
    tell({ event: "listening" });
  }, 250);
  return {
    frame,
    seek(seconds) {
      tell({ event: "command", func: "seekTo", args: [seconds, true] });
      tell({ event: "command", func: "playVideo", args: [] });
    },
    remove() {
      clearInterval(timer);
      removeEventListener("message", listen);
      frame.remove();
    },
  };
}

/** The title and the length of a video. null when YouTube does not show it. */
export function lookUp(id) {
  return new Promise(done => {
    const finish = about => { clearTimeout(timer); player.remove(); done(about); };
    const player = tube(id, about => {
      if (about.title && (about.seconds || about.live)) finish(about);
      else if (about.problem) finish(null);
    });
    const timer = setTimeout(() => finish(null), 12_000);
    player.frame.className = "tube away";
    document.body.append(player.frame);
  });
}
