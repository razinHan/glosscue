// Runs inside YouTube's own page, where the player tells what the video is. The other files can't ask it directly.
// What it says is only used after a check, because the page could say anything.
document.addEventListener("hintmark-ask", () => {
  const found = document.querySelector("#movie_player")?.getPlayerResponse?.();
  const about = found?.videoDetails;
  if (!about) return;
  const subs = found.captions?.playerCaptionsTracklistRenderer?.captionTracks ?? [];
  document.dispatchEvent(new CustomEvent("hintmark-answer", { detail: JSON.stringify({ id: about.videoId, title: about.title, channel: about.author, channelId: about.channelId, seconds: Number(about.lengthSeconds),
    published: found.microformat?.playerMicroformatRenderer?.publishDate ?? "", live: !!about.isLive || !!about.isUpcoming, subs: subs.filter(track => track.kind !== "asr").map(track => track.languageCode) }) }));
});
