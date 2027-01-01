// The clips of a lesson page. The browser opens, closes and keeps one clip open at a time by itself; this file starts
// a clip when the learner opens it, stops it when it closes, and shows the words when the browser cannot play it. It
// holds no word, sends nothing and keeps nothing: that a clip was watched is recorded nowhere.
"use strict";

(function playTheOpenClip() {
  function opened(clip) {
    // A refused start is no error to report: the player's own controls are there to press.
    clip.querySelector("video").play().catch(() => {});
  }

  function showTheWords(clip) {
    clip.querySelector(".clip-failed").hidden = false;
    clip.querySelector(".clip-words").open = true;
  }

  for (const clip of document.querySelectorAll(".clip-box")) {
    const video = clip.querySelector("video");
    clip.addEventListener("toggle", () => (clip.open ? opened(clip) : video.pause()));
    video.addEventListener("error", () => showTheWords(clip));
  }
})();
