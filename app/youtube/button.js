// The Glosscue button on the YouTube player, and the small window behind it. It is our own layer on the player and hides
// nothing of it. It lives in a closed shadow root, so scripts of the page can't read it.
(() => {
  const h = (tag, settings = {}, ...inside) => {
    const made = Object.assign(document.createElement(tag), settings);
    made.append(...inside.filter(Boolean));
    return made;
  };
  const p = (text, className = "small") => h("p", { className, textContent: text });
  const title = text => h("b", { textContent: text });
  const row = (...inside) => h("div", { className: "row" }, ...inside);
  const ask = async (what, value) => {
    const { result, problem } = await chrome.runtime.sendMessage({ ask: what, value });
    if (problem) throw new Error(problem);
    return result;
  };

  const LOOK = `
    :host { all: initial; position: absolute; inset: 0; z-index: 45; pointer-events: none; font: 15px/1.4 "Segoe UI", Roboto, system-ui, sans-serif; color: var(--text); }
    * { box-sizing: border-box; }
    [hidden] { display: none !important; }
    #open { position: absolute; top: 56px; right: 12px; min-width: 40px; height: 40px; padding: 0 9px; border: 0; border-radius: 20px; background: #000a; color: #fff;
      font: 600 13px/1 "Segoe UI", Roboto, system-ui, sans-serif; display: flex; align-items: center; justify-content: center; gap: 7px; cursor: pointer; pointer-events: auto; transition: opacity .15s; }
    #open:hover { background: #000d; } #open.away { opacity: 0; pointer-events: none; } #open:focus-visible { opacity: 1; } #open.live { background: #b3261e; }
    span:empty { display: none; }
    svg { width: 22px; height: 22px; fill: currentColor; display: block; }
    #window { position: absolute; top: 104px; right: 12px; width: 300px; max-width: calc(100% - 24px); max-height: calc(100% - 116px); overflow: auto; padding: 16px;
      border-radius: 18px; background: var(--card); box-shadow: 0 8px 30px #0008; pointer-events: auto; display: flex; flex-direction: column; gap: 10px; cursor: default; }
    b { font-size: 17px; } p { margin: 0; } .small { font-size: 13.5px; color: var(--soft); } .bad { color: var(--bad); font-size: 13.5px; }
    .row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .row button { flex: 1; min-height: 42px; padding: 6px 14px; border-radius: 99px; border: 1px solid var(--edge); background: none; color: var(--text); font: 600 14.5px/1.2 "Segoe UI", Roboto, system-ui, sans-serif; cursor: pointer; white-space: nowrap; }
    .row button.strong { background: var(--main); border-color: var(--main); color: var(--on-main); } button:disabled { opacity: .5; }
    select { flex: 1; min-height: 42px; padding: 6px 10px; border-radius: 12px; border: 1px solid var(--edge); background: var(--card); color: var(--text); font: 14.5px "Segoe UI", Roboto, system-ui, sans-serif; }
    :focus-visible { outline: 3px solid var(--main); outline-offset: 2px; }
    hr { width: 100%; margin: 4px 0; border: 0; border-top: 1px solid var(--line); }
    .parts { display: flex; gap: 4px; } .parts i { flex: 1; height: 6px; border-radius: 3px; background: var(--track); } .parts i.done { background: var(--main); }`;
  function logo() {
    const draw = (name, settings, ...inside) => {
      const made = document.createElementNS("http://www.w3.org/2000/svg", name);
      for (const [key, value] of Object.entries(settings)) made.setAttribute(key, value);
      made.append(...inside);
      return made;
    };
    const star = draw("path", { stroke: "#000", "stroke-width": 7, "stroke-linecap": "round", d: "M32 17v22M22.5 22.5l19 11M41.5 22.5l-19 11" });
    return draw("svg", { viewBox: "0 0 64 64", "aria-hidden": "true" },
      draw("mask", { id: "star" }, draw("rect", { width: 64, height: 64, fill: "#fff" }), star),
      draw("path", { mask: "url(#star)", d: "M18 5h28a13 13 0 0 1 13 13v20a13 13 0 0 1-13 13H31L18.6 60.4A2 2 0 0 1 15 59V50.7A13 13 0 0 1 5 38V18A13 13 0 0 1 18 5Z" }));
  }

  let id = null;        // the video of this page
  let about = null;     // what YouTube's player says about it
  let now = null;       // what Glosscue knows about it
  let open = false, problem = "", busy = false, asked = 0, drawn = "";
  const live = globalThis.glosscueLive;

  const host = document.createElement("div"), root = host.attachShadow({ mode: "closed" });
  host.className = "glosscue";
  const count = h("span"), button = h("button", { id: "open", title: "Glosscue subs", ariaLabel: "Glosscue subs" }, logo(), count), panel = h("div", { id: "window", hidden: true });
  root.append(h("style", { textContent: LOOK }), button, panel);
  // YouTube would take a click as "pause" and a key as one of its shortcuts.
  for (const name of ["click", "dblclick", "pointerdown", "mousedown", "keydown", "keyup", "keypress"]) host.addEventListener(name, event => event.stopPropagation());

  /** Only a real click counts, not one that a script of the page makes. */
  const press = (words, run, look = "") => h("button", { type: "button", textContent: words, className: look, disabled: busy, onclick: async event => {
    if (!event.isTrusted || busy) return;
    busy = true;
    problem = "";
    draw();
    try { await run(); } catch (error) { problem = chrome.runtime?.id ? error.message : "Glosscue was updated. Reload this page."; }
    busy = false;
    await refresh();
    draw(true);
  } });
  const addKey = look => press("Add your Gemini key", () => ask("settings"), look);

  // ---------- what this video is ----------
  document.addEventListener("glosscue-answer", event => {
    try {
      const found = JSON.parse(event.detail);
      if (found.id !== id) return;
      about = { title: String(found.title), channel: String(found.channel ?? ""), channelId: String(found.channelId ?? ""), seconds: Number(found.seconds) || 0,
        published: Date.parse(found.published) / 1000 || 0, live: !!found.live, subs: Array.isArray(found.subs) ? found.subs.map(String) : null };
    } catch { /* YouTube changed something. The page itself still tells the length and the title */ }
  });
  const videoOf = () => document.querySelector("#movie_player video") ?? document.querySelector("video");
  function whatIsIt() {
    if (!about) document.dispatchEvent(new CustomEvent("glosscue-ask"));
    const video = videoOf();
    return about ?? { title: document.title.replace(/^\(\d+\) /, "").replace(/ - YouTube$/, ""), channel: "", channelId: "", published: 0,
      seconds: Number.isFinite(video?.duration) ? video.duration : 0, live: video?.duration === Infinity, subs: null };
  }

  async function refresh() {
    asked = Date.now();
    const mine = id, before = now?.making?.done, { seconds, channelId } = whatIsIt();
    try {
      const found = await ask("video", { id: mine, seconds, channelId });
      if (mine !== id) return;
      now = found;
      if (found?.making && found.making.done !== before) globalThis.glosscueAgain?.(); // a new part: show its lines at once
    } catch { now = null; }
    draw();
  }

  // ---------- the window ----------
  const STATE = { starting: "Connecting.", on: "Listening. The first line can take a few seconds.", again: "The connection was lost. Trying again." };
  /** Live subs work on every video, so this is part of every window. */
  function liveInside(first) {
    if (live.on) return [title("Live subs are on"), p(STATE[live.state] ?? ""), row(press("Stop", async () => live.stop(), "strong")),
      p(live.reserve ? "Today's free translations are used up, so a simpler way goes on. It is less exact with names." : "Nothing is saved.")];
    if (!now.hasKey) return first ? [title("Translate live"), p("It needs your free Gemini key once."), row(addKey("strong"))] : [];
    const language = h("select", { ariaLabel: "People speak", onchange: () => ask("spoken", language.value).then(refresh) }, ...now.languages.map(([code, name]) => new Option(name, code)));
    language.value = now.spoken;
    return [title("Translate live"), p(first ? "Subs appear a few seconds after somebody speaks." : "Starts at once, a few seconds behind. Full subs are better."),
      live.problem && p(live.problem, "bad"), row(p("People speak"), language), row(press("Start", async () => live.start(language.value), first ? "strong" : ""))];
  }

  function subsInside() {
    const video = whatIsIt(), { making, requests: { used, free, sure } } = now;
    const start = () => ask("make", { id, title: video.title, seconds: video.seconds, published: video.published, channel: video.channel });
    if (making && ["working", "waiting"].includes(making.status)) return [title("Making subs"),
      making.total > 0 && h("div", { className: "parts" }, ...Array.from({ length: making.total }, (_, i) => h("i", { className: i < making.done ? "done" : "" }))),
      p(making.message || (making.total ? `${making.done} of ${making.total} parts are done.${making.done ? " You can start watching." : ""}` : "It starts in a moment.")),
      p("You can close this video. Only keep Chrome open.")];
    const stopped = making && ["paused", "incomplete", "failed"].includes(making.status), cost = Math.max(1, now.cost - (stopped ? making.done : 0));
    if (now.subs && !stopped) return [title("This video has your subs"),
      row(press(now.hidden ? "Show subs" : "Hide subs", () => ask("hide", !now.hidden), now.hidden ? "strong" : "")),
      p("Size and style: click the Glosscue icon next to the address bar. Drag a line to move it.")];
    return [
      title(!stopped ? "Make English subs?" : making.status === "incomplete" ? "Some parts are missing" : "Making subs stopped"),
      stopped ? p(making.message) : video.subs?.some(language => language.toLowerCase().startsWith("en")) && p("This video already has English subs from the uploader."),
      p(!now.hasKey ? "It needs your free Gemini key once."
        : `Gemini needs about ${cost} ${cost === 1 ? "request" : "requests"}. Used today: ${used} of ${sure ? "" : "about "}${free}.${sure && used >= free ? " The best model is used up, so another one helps." : ""}`),
      row(now.hasKey ? press(stopped ? "Try again" : "Make subs", start, "strong") : addKey("strong"))];
  }

  function followInside() {
    const { channel, channelId } = whatIsIt();
    if (!channelId) return [];
    return [h("hr"), p(now.follows ? "New videos of this channel appear on your Videos page." : "See new videos of this channel on your Videos page."),
      row(press(now.follows ? "Stop following" : "Follow this channel", () => ask("follow", { id: channelId, title: channel, on: !now.follows })))];
  }

  function inside() {
    if (live.on || whatIsIt().live) return liveInside(true);
    const second = liveInside(false);
    return [...subsInside(), ...second.length ? [h("hr"), ...second] : [], ...followInside()];
  }

  function draw(always = false) {
    const making = now?.making, working = making && ["working", "waiting"].includes(making.status);
    button.classList.toggle("live", live.on);
    count.textContent = live.on ? "LIVE" : working ? making.total ? `${making.done}/${making.total}` : "…" : "";
    panel.hidden = !open || !now;
    if (panel.hidden) return;
    const all = JSON.stringify([now, about, problem, busy, live.on, live.state, live.problem, live.reserve]);
    if (!always && all === drawn) return;
    drawn = all;
    const { day, night, mode } = now.colors, dark = mode === "night" || mode === "auto" && matchMedia("(prefers-color-scheme: dark)").matches;
    for (const [name, color] of Object.entries(dark ? night : day)) host.style.setProperty(`--${name.replace("onMain", "on-main")}`, color);
    host.style.setProperty("--bad", dark ? "#ff9a91" : "#b3261e");
    panel.replaceChildren(...inside().filter(Boolean), ...problem ? [p(problem, "bad")] : []);
  }

  function show(yes) {
    open = yes;
    problem = "";
    if (open) refresh();
    draw(true);
  }
  button.onclick = event => { if (event.isTrusted) show(!open); };
  document.addEventListener("click", event => { if (open && !event.composedPath().includes(host)) show(false); }, true);
  chrome.runtime.onMessage.addListener(message => { if (message === "open window") show(true); });

  // ---------- following the page ----------
  let before = "";
  const timer = setInterval(() => {
    if (!chrome.runtime?.id) { // the extension was updated or removed
      live.stop();
      clearInterval(timer);
      return host.remove();
    }
    if (before !== (before = `${live.on}${live.state}${live.problem}`)) draw(true);
    const next = location.pathname === "/watch" ? new URLSearchParams(location.search).get("v") : null;
    if (next !== id) { // YouTube changes the video without loading a new page
      id = next;
      about = now = null;
      live.stop();
      show(false);
      asked = 0;
    }
    const video = videoOf(), player = video?.closest("#movie_player, .html5-video-player") ?? video?.parentElement;
    if (!id || !player) return host.remove();
    if (host.parentElement !== player) player.append(host);
    const working = ["working", "waiting"].includes(now?.making?.status);
    if (!document.hidden && Date.now() - asked > (open || working ? 3000 : 30_000)) refresh();
    // Like YouTube's own buttons, it goes away while you watch.
    button.classList.toggle("away", !open && player.classList.contains("ytp-autohide"));
  }, 300);
})();
