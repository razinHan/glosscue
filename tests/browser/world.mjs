// A small stand-in for YouTube and Google, so the tests need no key, no internet, and never bother the real ones.
// Chrome is told that every address in the world is this server.
import { execFileSync } from "node:child_process";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import { createServer } from "node:https";
import { tmpdir } from "node:os";
import { extname, join } from "node:path";
import { chromium } from "playwright";
import { WebSocketServer } from "ws";
import { HEADERS } from "../../tools/build-website.mjs";

export const VIDEO = "aqz-KE-bpKQ", LONG = "bbbbbbbbbbb", LIVE = "ccccccccccc", CHANNEL = "UCtestkitchentestkitchen";
export const KEY = "test-key-that-is-not-real";
const TITLES = { [VIDEO]: ["김치찌개 끓이는 날", 300], [LONG]: ["Una tarde larga en la cocina", 800], [LIVE]: ["지금 요리 중", 0] };
const TYPES = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".svg": "image/svg+xml", ".png": "image/png", ".woff2": "font/woff2" };

/** A second of sound, half a second of silence, again and again: somebody who talks in short phrases. */
function talking(seconds) {
  const rate = 8000, data = Buffer.alloc(rate * seconds, 128), head = Buffer.alloc(44);
  for (let i = 0; i < data.length; i++) if (i / rate % 1.5 < 1) data[i] = 128 + Math.round(70 * Math.sin(i * 440 * 2 * Math.PI / rate));
  head.write("RIFF"); head.writeUInt32LE(36 + data.length, 4); head.write("WAVEfmt ", 8); head.writeUInt32LE(16, 16); head.writeUInt16LE(1, 20); head.writeUInt16LE(1, 22);
  head.writeUInt32LE(rate, 24); head.writeUInt32LE(rate, 28); head.writeUInt16LE(1, 32); head.writeUInt16LE(8, 34); head.write("data", 36); head.writeUInt32LE(data.length, 40);
  return Buffer.concat([head, data]);
}

const watchPage = id => `<!DOCTYPE html><title>${TITLES[id][0]} - YouTube</title><style>body{margin:0;background:#0f0f0f}#movie_player{position:relative;width:960px;height:540px;background:#345}video{width:100%;height:100%}</style>
<div id="movie_player"><video src="/sound.wav" muted loop></video></div><script>
  window.heard = [];
  document.querySelector("#movie_player").getPlayerResponse = () => ({ videoDetails: { videoId: "${id}", title: ${JSON.stringify(TITLES[id][0])}, author: "Kitchen <b>bold</b>", channelId: "${CHANNEL}", lengthSeconds: "${TITLES[id][1]}", isLive: ${id === LIVE} },
    microformat: { playerMicroformatRenderer: { publishDate: "2026-12-01T10:00:00Z" } } });
  // A curious page: it notes everything that it can hear.
  for (const name of ["message", "glosscue-answer", "glosscue-ask"]) { addEventListener(name, e => heard.push(JSON.stringify(e.data ?? e.detail ?? ""))); document.addEventListener(name, e => heard.push(JSON.stringify(e.data ?? e.detail ?? ""))); }
</script>`;

const embedPage = id => `<!DOCTYPE html><body style="margin:0;background:#345"><script>
  let now = 0; const known = ${JSON.stringify(TITLES[id] ?? null)};
  const tell = (event, info) => parent.postMessage(JSON.stringify({ event, info, id: 1, channel: "widget" }), "*");
  addEventListener("message", ({ data }) => { const m = JSON.parse(data);
    if (m.event === "listening") { if (!known) return tell("onError", 150);
      tell("initialDelivery", { currentTime: now, duration: known[1], videoData: { video_id: "${id}", title: known[0], isLive: ${id === LIVE} } }); }
    if (m.func === "seekTo") { now = m.args[0] + .2; tell("infoDelivery", { currentTime: now }); } });
</script>`;

const FEED = `<feed>${[["ddddddddddd", "새로운 요리"], [VIDEO, TITLES[VIDEO][0]]].map(([id, title]) => `<entry><yt:videoId>${id}</yt:videoId><title>${title}</title><link rel="alternate" href="https://www.youtube.com/watch?v=${id}"/><author><name>Kitchen</name></author><published>${new Date().toISOString()}</published></entry>`).join("")}</feed>`;

/** What the pretend Gemini says about one piece of a video. */
function subsFor(body) {
  const from = parseInt(body.contents[0].parts[0].videoMetadata.start_offset);
  const at = s => `${String(Math.floor((from + s) / 60)).padStart(2, "0")}:${String((from + s) % 60).padStart(2, "0")}.0`;
  const row = (start, end, source, original, translation) => ({ start: at(start), end: at(end), source, original, translation });
  return [row(6, 200, "both", "준호가 또 태웠어요", "Junho burned it again."), row(8, 200, "screen", "잠시 후", "A moment later"), row(202, 204, "speech", "<img src=x>", "<img src=x onerror=alert(1)>")];
}

/** scene: another video page and other answers, for the moving picture in the README. */
export async function makeWorld({ scene = null } = {}) {
  const asked = [];                       // every request to Google: { path, body, key }
  const google = { busy: 0, feed: 503 };  // the tests change how Google and YouTube behave
  const folder = await mkdtemp(join(tmpdir(), "glosscue-"));
  execFileSync("openssl", ["req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "2", "-subj", "/CN=stand-in", "-keyout", join(folder, "key.pem"), "-out", join(folder, "cert.pem")], { stdio: "ignore" });
  const sound = talking(300);

  const server = createServer({ key: await readFile(join(folder, "key.pem")), cert: await readFile(join(folder, "cert.pem")) }, async (request, response) => {
    const { hostname, pathname, searchParams } = new URL(request.url, `https://${request.headers.host}`);
    const send = (code, type, text, more = {}) => { response.writeHead(code, { "Content-Type": type, ...more }); response.end(text); };
    if (hostname === "glosscue.test") {
      const file = pathname === "/" ? "/index.html" : pathname;
      try { return send(200, TYPES[extname(file)] ?? "text/plain", await readFile(join("dist/website", file)), HEADERS); } catch { return send(404, "text/plain", "", HEADERS); }
    }
    if (hostname === "evil.test") return send(200, "text/html", `<iframe src="https://glosscue.test/"></iframe>`);
    if (hostname === "i.ytimg.com") return send(200, "image/svg+xml", `<svg xmlns="http://www.w3.org/2000/svg" width="320" height="180"><rect width="320" height="180" fill="#8aa"/></svg>`);
    if (hostname === "www.youtube-nocookie.com") return send(200, "text/html", embedPage(pathname.split("/").at(-1)));
    if (hostname === "www.youtube.com") {
      if (pathname === "/watch") return send(200, "text/html; charset=utf-8", (scene?.page ?? watchPage)(searchParams.get("v")));
      if (pathname === "/feeds/videos.xml") return send(google.feed, "text/xml", google.feed === 200 ? FEED : "");
      if (pathname === "/sound.wav") { // Chrome asks for parts
        const start = Number(request.headers.range?.match(/\d+/)?.[0] ?? 0);
        return send(206, "audio/wav", sound.subarray(start), { "Accept-Ranges": "bytes", "Content-Range": `bytes ${start}-${sound.length - 1}/${sound.length}` });
      }
      return send(404, "text/plain", "");
    }
    if (hostname !== "generativelanguage.googleapis.com") { asked.push({ path: `UNKNOWN ${hostname}${pathname}` }); return send(404, "text/plain", ""); }
    const open = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*" };
    if (request.method === "OPTIONS") return send(204, "text/plain", "", open);
    let text = "";
    for await (const part of request) text += part;
    const body = text ? JSON.parse(text) : null, key = request.headers["x-goog-api-key"];
    asked.push({ path: pathname, body, key });
    const json = (code, data) => send(code, "application/json", JSON.stringify(data), open);
    if (key !== KEY) return json(400, { error: { message: "API key not valid" } });
    if (request.method === "GET") return json(200, {});
    if (pathname.endsWith(":streamGenerateContent")) {
      if (google.busy > 0 && pathname.includes("3.8-flash")) { google.busy--; return json(503, { error: { message: "overloaded" } }); }
      const isTitle = !body.contents[0].parts[0].fileData, answer = isTitle ? [scene?.title ?? "Kimchi stew day"] : (scene?.subs ?? subsFor)(body);
      if (scene) await new Promise(done => setTimeout(done, 1500)); // so there is something to see
      return send(200, "text/event-stream", `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: JSON.stringify(answer) }] }, finishReason: "STOP" }] })}\n\n`, open);
    }
    const phrase = body.contents[0].parts[0].text.split("\n").at(-1);
    return json(200, { candidates: [{ content: { parts: [{ text: `EN(${phrase})` }] } }] });
  });

  // The live service: every pause gives the next phrase. The second sentence comes in two halves.
  const phrases = [["소금을 먼저 넣어요."], ["저는 항상.", "마지막에 간을 봐요."]];
  new WebSocketServer({ server }).on("connection", (socket, request) => {
    let next = 0;
    const live = { path: "live", key: new URL(request.url, "https://x").searchParams.get("key"), sounds: 0 };
    asked.push(live);
    socket.on("message", raw => {
      const message = JSON.parse(raw);
      if (message.setup) { live.setup = message.setup; socket.send(JSON.stringify({ setupComplete: {} })); }
      if (message.realtimeInput?.audio) live.sounds++;
      if (message.realtimeInput?.audioStreamEnd && next < phrases.length) for (const [i, text] of phrases[next++].entries())
        setTimeout(() => socket.send(JSON.stringify({ serverContent: { inputTranscription: { text } } })), i * 900);
    });
  });
  await new Promise(done => server.listen(0, "127.0.0.1", done));

  /** Chrome with this world around it. extension: with Glosscue in it. */
  async function browser({ extension = false } = {}) {
    const profile = await mkdtemp(join(tmpdir(), "chrome-")), app = join(process.cwd(), "app");
    const context = await chromium.launchPersistentContext(profile, { channel: "chromium", ignoreHTTPSErrors: true, viewport: { width: 1200, height: 860 }, args: [
      "--no-proxy-server", "--ignore-certificate-errors", "--autoplay-policy=no-user-gesture-required", `--host-resolver-rules=MAP * 127.0.0.1:${server.address().port}`,
      ...extension ? [`--disable-extensions-except=${app}`, `--load-extension=${app}`] : []] });
    let id = "";
    if (extension) {
      const worker = context.serviceWorkers()[0] ?? await context.waitForEvent("serviceworker");
      id = new URL(worker.url()).hostname;
    }
    return { context, page: async name => { const page = await context.newPage(); page.problems = []; page.on("pageerror", e => page.problems.push(String(e))); page.on("console", m => m.type() === "error" && page.problems.push(m.text())); await page.goto(name.startsWith("https:") ? name : `chrome-extension://${id}/${name}`); return page; },
      close: async () => { await context.close(); await rm(profile, { recursive: true, force: true }); } };
  }
  /** Places outside this world that somebody tried to reach. Chrome asks a few of Google's by itself. */
  const strangers = () => asked.map(a => a.path).filter(path => path.startsWith("UNKNOWN") && !/^UNKNOWN [\w.-]+\.(google|googleapis|gvt1|gstatic)\.com\//.test(path));
  return { asked, google, browser, strangers, close: async () => { server.closeAllConnections(); server.close(); await rm(folder, { recursive: true, force: true }); } };
}
