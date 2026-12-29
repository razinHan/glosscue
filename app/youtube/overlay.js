// Shows your subs on top of the YouTube player.
(() => {
  let currentId = null, lines = [], asked = 0, ended = false;
  let look = null, dragged = null; // dragged: the line that you are moving

  /** null when the extension was updated or removed. This page then has to be loaded again. */
  async function subsOf(id) {
    try {
      const { lines, ...how } = (await chrome.runtime.sendMessage({ ask: "subs", value: id })).result;
      look = how;
      how.fonts.forEach(loadFont);
      return lines;
    } catch {
      ended = !chrome.runtime?.id;
      return null;
    }
  }

  const loaded = new Set();
  async function loadFont(id) {
    if (loaded.has(id)) return;
    loaded.add(id);
    const { result } = await chrome.runtime.sendMessage({ ask: "font", value: id });
    if (result) document.fonts.add(await new FontFace(`Glosscue ${id}`, Uint8Array.from(atob(result), letter => letter.charCodeAt(0)).buffer).load());
  }

  /** Drag a line up or down. A click still stops and starts the video. */
  function letDrag(span, name) {
    let start = 0, from = 0;
    span.onpointerdown = event => {
      if (event.button) return;
      start = event.clientY;
      from = look?.places[name] ?? look?.usual[name] ?? 0;
      span.setPointerCapture(event.pointerId);
      event.preventDefault();
    };
    span.onpointermove = event => {
      if (!span.hasPointerCapture(event.pointerId) || !look || !dragged && Math.abs(event.clientY - start) < 5) return;
      dragged = name;
      const by = (event.clientY - start) / span.closest(".glosscue-lane").parentElement.clientHeight;
      look.places[name] = Math.min(.85, Math.max(0, from + (name === "top" ? by : -by)));
    };
    span.onpointerup = () => {
      if (dragged) chrome.runtime.sendMessage({ ask: "place", value: { lane: name, at: look.places[name] } }).catch(() => {});
      else {
        const video = document.querySelector("#movie_player video") ?? document.querySelector("video");
        if (video?.paused) video.play(); else video?.pause();
      }
      dragged = null;
    };
    span.onpointercancel = () => { dragged = null; };
    span.onclick = event => event.stopPropagation(); // YouTube would stop or start it a second time
    span.ondblclick = event => {
      event.stopPropagation();
      document.querySelector(".ytp-fullscreen-button")?.click();
    };
  }

  function lane(player, name) {
    let box = player.querySelector(`.glosscue-${name}`);
    if (!box) {
      box = document.createElement("div");
      box.className = `glosscue-lane glosscue-${name}`;
      box.append(document.createElement("span"));
      player.append(box);
      letDrag(box.firstChild, name);
    }
    if (look) {
      const place = `${(look.places[name] ?? look.usual[name]) * 100}%`, size = `${Math.max(12, player.clientHeight * .046 * look.size)}px`;
      const side = name === "top" ? "top" : "bottom"; // so a second row of the spoken line grows upwards
      if (box.style[side] !== place) box.style[side] = place;
      if (box.style.fontSize !== size) box.style.fontSize = size;
      const css = JSON.stringify(look.css[name]);
      if (box.dataset.css !== css) {
        box.dataset.css = css;
        for (const [key, value] of Object.entries(look.css[name])) box.firstChild.style.setProperty(key, value);
      }
    }
    return box.firstChild;
  }

  // If two lines clash, only the newest is shown, so nothing overlaps.
  const lineAt = (name, time) => lines.filter(l => l.lane === name && l.start <= time && time < l.end).at(-1)?.text ?? "";

  async function refresh(id) {
    asked = Date.now();
    const found = dragged ? null : await subsOf(id);
    if (found && id === currentId) lines = found; // you may have changed video while we waited
  }

  /** Up to two rows. The soft one is what somebody is still saying. */
  function drawLive(box, rows) {
    const key = JSON.stringify(rows) + (rows.length ? box.dataset.css : "");
    if (box.dataset.live === key) return;
    box.dataset.live = key;
    box.querySelectorAll(".glosscue-live").forEach(row => row.remove());
    for (const { text, soft } of rows) {
      const row = document.createElement("div"), words = document.createElement("span");
      row.className = `glosscue-live${soft ? " glosscue-soft" : ""}`;
      words.textContent = text;
      for (const [name, value] of Object.entries(look?.css.bottom ?? {})) words.style.setProperty(name, value);
      letDrag(words, "bottom");
      row.append(words);
      box.append(row);
    }
  }

  function tick() {
    if (ended) {
      clearInterval(timer);
      document.querySelectorAll(".glosscue-lane").forEach(box => box.remove());
      return;
    }
    const id = location.pathname === "/watch" ? new URLSearchParams(location.search).get("v") : null;
    if (id !== currentId) {
      currentId = id;
      lines = [];
      asked = 0;
    }
    if (id && !document.hidden && Date.now() - asked > (asked ? 25_000 : 0)) refresh(id); // again and again, for new parts and fixes
    // The phone page and the computer page are built differently, so start from the video itself.
    const video = document.querySelector("#movie_player video") ?? document.querySelector("video");
    const player = video?.closest("#movie_player, .html5-video-player") ?? video?.parentElement;
    if (!player) return;
    const ad = player.classList.contains("ad-showing");
    const live = globalThis.glosscueLive?.on ? ad ? [] : glosscueLive.lines() : null; // live lines take the place of finished subs
    drawLive(lane(player, "bottom").parentElement, live ?? []);
    for (const name of ["top", "bottom"]) {
      const text = ad || live ? "" : lineAt(name, video.currentTime);
      const span = lane(player, name);
      if (span.textContent !== text) span.textContent = text;
    }
  }

  const timer = setInterval(tick, 100);
  chrome.runtime.onMessage.addListener(() => { asked = 0; });
  globalThis.glosscueAgain = () => { asked = 0; }; // for button.js
})();
