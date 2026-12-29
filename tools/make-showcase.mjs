// Records the moving picture of the README: the real extension, on a cartoon that was drawn for it.
// YouTube and Gemini are stand-ins, so the subs are written here and not made by the AI. Needs ffmpeg. Run: npm run website && node tools/make-showcase.mjs
import { execFileSync } from "node:child_process";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { KEY, makeWorld, VIDEO } from "../tests/browser/world.mjs";

const TITLE = "형제의 부엌 1화: 또 탔다", LENGTH = 300;
// [start, end, source, original, translation]
const SUBS = [[0.4, 3.2, "speech", "준호야, 불 좀 줄여!", "Junho, turn the heat down!"], [3.6, 6.2, "speech", "이 정도는 괜찮아, 형.", "It's fine like this, bro."],
  [6.6, 9.6, "screen", "10분 후", "10 minutes later"], [7.0, 9.4, "speech", "Oh my god...", "Oh my god..."], [9.8, 13.4, "both", "역시 탄셰프!", "That's our Chef Burnt!"]];

/** A kitchen with two brothers. What happens depends only on the time of the video. */
const page = () => `<!DOCTYPE html><meta charset="utf-8"><title>${TITLE} - YouTube</title><style>
  body{margin:0;overflow:hidden;background:#000}#movie_player{position:relative;width:960px;height:540px;overflow:hidden}video{position:absolute;inset:0;width:100%;height:100%;opacity:0}
  svg.scene{position:absolute;inset:0}.cap{position:absolute;font:800 34px/1.1 "Noto Sans CJK KR","Noto Sans KR",sans-serif;color:#fff;-webkit-text-stroke:7px #2a1a16;paint-order:stroke fill}
  #cursor{position:absolute;left:0;top:0;width:26px;z-index:99;pointer-events:none;transition:transform .7s cubic-bezier(.4,0,.2,1);transform:translate(480px,600px)}</style>
<div id="movie_player"><svg class="scene" viewBox="0 0 960 540">
  <rect width="960" height="540" fill="#f2c79b"/><rect y="372" width="960" height="168" fill="#9c5a3c"/><rect y="372" width="960" height="12" fill="#7d432b"/>
  <g fill="#e0ab7c"><rect x="60" y="40" width="190" height="120" rx="8"/><rect x="710" y="40" width="190" height="120" rx="8"/></g><circle cx="230" cy="100" r="6" fill="#7d432b"/><circle cx="730" cy="100" r="6" fill="#7d432b"/>
  <rect x="380" y="50" width="200" height="130" rx="10" fill="#bfe3ef"/><path d="M480 50v130M380 115h200" stroke="#fff" stroke-width="8"/>
  <g id="older"><path d="M150 372c0-70 34-104 84-104s84 34 84 104z" fill="#2f6f73"/><circle cx="234" cy="214" r="58" fill="#ffd9b8"/><path d="M176 206c0-44 26-66 58-66s60 22 58 66c-20-24-34-30-58-30s-40 8-58 30z" fill="#2a1a16"/><g fill="#2a1a16"><circle cx="216" cy="214" r="5"/><circle cx="254" cy="214" r="5"/></g><ellipse id="mouth1" cx="236" cy="238" rx="11" ry="3" fill="#8c2f28"/></g>
  <g id="younger"><path d="M640 372c0-66 32-98 80-98s80 32 80 98z" fill="#d9573a"/><circle cx="720" cy="224" r="54" fill="#ffd9b8"/><path d="M668 212c4-46 30-58 54-58s50 14 50 56c-10-18-16-14-26-26-8 12-54 8-78 28z" fill="#5a3322"/><g fill="#2a1a16"><circle cx="702" cy="226" r="5"/><circle cx="738" cy="226" r="5"/></g><ellipse id="mouth2" cx="720" cy="248" rx="11" ry="3" fill="#8c2f28"/></g>
  <rect x="400" y="392" width="180" height="20" rx="6" fill="#33302f"/><g id="flame" fill="#ff8a3c"><path d="M440 392q10-26 20 0zM478 392q12-34 24 0zM520 392q10-26 20 0z"/></g>
  <path d="M396 338h188q-6 46-40 46H436q-34 0-40-46z" fill="#33302f"/><rect x="580" y="340" width="92" height="14" rx="7" fill="#5a3a2a"/><ellipse id="food" cx="490" cy="340" rx="82" ry="12" fill="#d9573a"/>
  <g id="smoke" fill="#4b4646"><circle cx="450" cy="290" r="26"/><circle cx="500" cy="262" r="36"/><circle cx="540" cy="300" r="24"/><circle cx="480" cy="214" r="30"/><circle cx="530" cy="196" r="22"/></g></svg>
  <div class="cap" id="c1" style="left:40px;top:180px;background:#fff;color:#2a1a16;-webkit-text-stroke:0;padding:8px 18px;border-radius:8px">10분 후</div><div class="cap" id="c2" style="left:0;right:0;bottom:112px;text-align:center">역시 탄셰프!</div>
  <video src="/sound.wav" muted loop></video></div>
<svg id="cursor" viewBox="0 0 24 30"><path d="M2 2v22l6-5 4 9 5-2-4-9h8z" fill="#fff" stroke="#111" stroke-width="1.6"/></svg><script>
  const $=id=>document.getElementById(id),v=document.querySelector("video");document.querySelector("#movie_player").append($("cursor"));
  document.querySelector("#movie_player").getPlayerResponse=()=>({videoDetails:{videoId:"${VIDEO}",title:${JSON.stringify(TITLE)},author:"형제의 부엌",channelId:"",lengthSeconds:"${LENGTH}"}});
  const during=(a,b)=>v.currentTime>=a&&v.currentTime<b;
  (function draw(){const t=v.currentTime,talk=Math.abs(Math.sin(performance.now()/90))*9+2;
    $("mouth1").setAttribute("ry",during(.4,3)||during(9.8,13)?talk:3);$("mouth2").setAttribute("ry",during(3.6,6)||during(7,9)?talk:3);
    const burn=Math.min(1,Math.max(0,(t-6.2)/.6));$("smoke").style.opacity=t<6.2?Math.min(.12,t/40):.15+.7*burn;$("smoke").setAttribute("transform","translate(0 "+(-6*Math.sin(performance.now()/400))+")");
    $("food").setAttribute("fill",burn?"#231c1a":"#d9573a");$("flame").setAttribute("transform","translate(0 392) scale(1 "+(1+.25*Math.sin(performance.now()/70))+") translate(0 -392)");
    $("c1").style.display=during(6.6,9.6)?"":"none";$("c2").style.display=during(9.8,13.4)?"":"none";requestAnimationFrame(draw)})();
</script>`;
const at = s => `00:${s.toFixed(1).padStart(4, "0")}`;
const subs = () => SUBS.map(([start, end, source, original, translation]) => ({ start: at(start), end: at(end), source, original, translation }));

const world = await makeWorld({ scene: { page, subs, title: "Brothers' Kitchen, episode 1: burned again" } }), chrome = await world.browser({ extension: true });
const folder = await mkdtemp(join(tmpdir(), "showcase-")), frames = [];
/** Records a page while something happens on it. */
async function record(tab, run) {
  const session = await chrome.context.newCDPSession(tab), saving = [];
  session.on("Page.screencastFrame", ({ data, metadata, sessionId }) => {
    const file = join(folder, `${String(frames.length).padStart(5, "0")}.png`);
    frames.push({ file, at: metadata.timestamp, scene: tab });
    saving.push(writeFile(file, Buffer.from(data, "base64")));
    session.send("Page.screencastFrameAck", { sessionId }).catch(() => {});
  });
  await tab.bringToFront();
  await session.send("Page.startScreencast", { format: "png", maxWidth: 960, maxHeight: 540 });
  await run();
  await session.send("Page.stopScreencast");
  frames.push({ ...frames.at(-1), at: Date.now() / 1000 });
  await Promise.all(saving);
}

const home = await chrome.page("index.html");
await home.setViewportSize({ width: 960, height: 540 });
await home.emulateMedia({ colorScheme: "light" });
await home.evaluate(async key => {
  const { kept } = await import("./core/keep.js");
  await kept.set("key", key);
  await kept.set("pack", { name: "Brothers' Kitchen", about: "Two brothers cook. The younger one burns everything.", on: true, names: [["준호", "Junho"]], words: [["탄셰프", "Chef Burnt"]], waiting: [] });
}, KEY);
await home.goto(home.url().replace(/#.*|$/, "#context"));
await home.waitForTimeout(700);
await record(home, () => home.waitForTimeout(3200));

const tube = await chrome.page(`https://www.youtube.com/watch?v=${VIDEO}`);
await tube.setViewportSize({ width: 960, height: 540 });
await tube.emulateMedia({ colorScheme: "light" });
await tube.waitForTimeout(1200);
const move = async (x, y) => { await tube.evaluate(([a, b]) => { document.querySelector("#cursor").style.transform = `translate(${a}px,${b}px)`; }, [x, y]); await tube.waitForTimeout(850); };
await record(tube, async () => {
  await tube.waitForTimeout(500);
  await move(925, 74);
  await tube.mouse.click(928, 76);
  await tube.waitForTimeout(1100);
  await move(795, 222);
  await tube.mouse.click(795, 222);
  await tube.waitForTimeout(5200);
  await move(560, 480);
  await tube.mouse.click(300, 60);
  await move(480, 600);
  await tube.evaluate(() => { const v = document.querySelector("video"); v.currentTime = 0; return v.play(); });
  await tube.waitForTimeout(13_900);
});
await chrome.close();
await world.close();

const list = frames.map((frame, i) => `file '${frame.file}'\nduration ${Math.max(.01, (frames[i + 1]?.scene === frame.scene ? frames[i + 1].at - frame.at : .05)).toFixed(3)}`).join("\n");
await writeFile(join(folder, "list.txt"), list);
const from = ["-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", join(folder, "list.txt")];
await mkdir("dist", { recursive: true });
execFileSync("ffmpeg", [...from, "-vf", "fps=30,scale=1280:720:flags=lanczos,format=yuv420p", "-c:v", "libx264", "-crf", "18", "-movflags", "+faststart", "dist/showcase.mp4"]);
execFileSync("ffmpeg", [...from, "-vf", "fps=10,scale=800:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=96[p];[b][p]paletteuse=dither=none:diff_mode=rectangle", "docs/showcase.gif"]);
await rm(folder, { recursive: true, force: true });
console.log("docs/showcase.gif and dist/showcase.mp4 are ready");
