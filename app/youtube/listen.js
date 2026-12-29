// Listens to the player on the YouTube page and keeps the live lines. overlay.js draws them, button.js starts and stops it.
(() => {
  const RATE = 16000;
  let port = null, sound = null, tap = null, stream = null, track = null, source = null, video = null, wasPlaying = false;
  let level = 0, talked = 0, silent = 0, nothing = 0; // how loud people talk, and how many pieces they talked or were silent
  let rows = [], draft = null;
  const live = globalThis.hintmarkLive = { on: false, state: "off", reserve: false, problem: "", start, stop, lines };

  /** Finished phrases stay long enough to read them. At most two rows, and the newest can be a soft draft. */
  function lines() {
    const now = Date.now();
    rows = rows.filter(row => now < row.until);
    if (draft && now - draft.at > 6000) draft = null;
    return draft ? [...rows.slice(-1), { text: draft.text, soft: !draft.steady }] : rows.slice(-2);
  }

  function hearVideo() {
    // After an ad, YouTube replaces the sound. Chrome then keeps the old one in the list, but silent
    if (nothing > 23) { nothing = 0; stream = null; }
    stream ??= video.captureStream();
    const newest = stream.getAudioTracks().findLast(one => one.readyState === "live") ?? null;
    if (newest === track) return;
    source?.disconnect();
    source = null;
    track = newest;
    if (!track) return; // the video has not started. The next round tries again
    source = sound.createMediaStreamSource(new MediaStream([track]));
    source.connect(tap);
  }

  function send(event) {
    if (!port || !video) return;
    const ad = document.querySelector("#movie_player")?.classList.contains("ad-showing");
    const playing = !video.paused && !video.ended && !ad;
    if (wasPlaying && !playing) port.postMessage({ pause: true });
    wasPlaying = playing;
    if (!playing) return;
    const heard = event.inputBuffer.getChannelData(0), bytes = new Uint8Array(heard.length * 2), numbers = new DataView(bytes.buffer);
    let loud = 0, power = 0;
    for (let i = 0; i < heard.length; i++) {
      const value = Math.max(-1, Math.min(1, heard[i]));
      numbers.setInt16(i * 2, value * 32767, true);
      loud = Math.max(loud, Math.abs(value));
      power += value * value;
    }
    nothing = loud ? 0 : nothing + 1;
    port.postMessage({ sound: btoa(String.fromCharCode(...bytes)) });
    // A short silence ends a phrase. When somebody talks for long, a very short one is enough
    power = Math.sqrt(power / heard.length);
    level = Math.max(power, level * .985);
    if (power < Math.max(.003, level * .15)) silent++;
    else { silent = 0; talked++; }
    if (talked > 11 && silent >= (talked > 54 ? 2 : 3)) {
      talked = silent = 0;
      port.postMessage({ pause: true });
    }
  }

  /** language: the code of the language that people speak. */
  function start(language) {
    stop();
    video = document.querySelector("#movie_player video") ?? document.querySelector("video");
    if (!video?.captureStream) throw new Error("I can't hear this video.");
    Object.assign(live, { on: true, state: "starting", reserve: false, problem: "" });
    rows = [];
    draft = null;
    sound = new AudioContext({ sampleRate: RATE });
    sound.resume();
    tap = sound.createScriptProcessor(2048, 1, 1); // an eighth of a second. The newer way would need a file that YouTube can see
    tap.onaudioprocess = event => { hearVideo(); send(event); };
    tap.connect(sound.destination); // it stays silent, but without this Chrome does not run it
    port = chrome.runtime.connect({ name: "live" });
    const mine = port;
    port.onMessage.addListener(message => {
      if (port !== mine) return;
      if (message.state) live.state = message.state;
      if (message.reserve) live.reserve = true;
      if (message.problem) live.problem = message.problem;
      if (message.draft !== undefined) draft = message.draft ? { text: message.draft, at: Date.now(), steady: message.steady } : null;
      if (message.line !== undefined) {
        draft = null;
        if (message.line) rows.push({ text: message.line, until: Date.now() + Math.min(9000, Math.max(2600, message.line.length * 85)) });
      }
      if (message.state === "off") stop(true);
    });
    port.onDisconnect.addListener(() => { if (port === mine) { live.problem = "The live subs were stopped. Start them again."; stop(true); } });
    port.postMessage({ start: language });
  }

  function stop(keepProblem = false) {
    port?.disconnect();
    source?.disconnect();
    tap?.disconnect();
    sound?.close();
    port = source = tap = sound = stream = track = null;
    wasPlaying = false;
    rows = [];
    draft = null;
    Object.assign(live, { on: false, state: "off" }, keepProblem ? {} : { problem: "" });
  }
})();
