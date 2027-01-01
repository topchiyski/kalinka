// The live part of a server-built page. The stream says when progress changed; htmx then asks the server again for
// each live part, which the server renders from its model. When the stream drops, the health check tells
// reconnecting (the server answers) from stopped (it does not). A browser opens at most six connections to one
// server, so a page holds its one stream only while it is shown: a left page and a background tab hold none, and a
// page that is shown again opens a new one. This file holds no word: every text a page shows is in the page from the
// server, and this file only picks which one shows.
"use strict";

(function keepThePageLive() {
  const RUNNING = "running";
  const RECONNECTING = "reconnecting";
  const STOPPED = "stopped";
  const RETRY_MILLISECONDS = 3000;

  // The page's one stream, or null while the page is not shown.
  let stream = null;
  let wasNotShown = false;

  function header() {
    return document.querySelector("[data-server-state]");
  }

  function state() {
    const element = header();
    return element ? element.dataset.serverState : RUNNING;
  }

  function setState(next) {
    const element = header();
    if (element) {
      element.dataset.serverState = next;
    }
  }

  function progressChanged() {
    htmx.trigger(document.body, "kalinka-changed");
  }

  function streamOpened() {
    const cameBack = state() !== RUNNING || wasNotShown;
    wasNotShown = false;
    setState(RUNNING);
    if (cameBack) {
      // Results may have landed while the page had no stream.
      progressChanged();
    }
  }

  function streamDropped(dropped) {
    // The answer of an old stream's health check says nothing about the stream that followed it.
    const setStateOfThisStream = (next) => dropped === stream && setState(next);
    fetch("/actuator/health", { cache: "no-store" })
      .then(() => setStateOfThisStream(RECONNECTING))
      .catch(() => setStateOfThisStream(STOPPED));
    if (dropped.readyState === EventSource.CLOSED) {
      // The browser gave up on this stream: open a new one.
      setTimeout(connect, RETRY_MILLISECONDS);
    }
  }

  function connect() {
    if (document.visibilityState === "hidden") {
      wasNotShown = true;
      return;
    }
    if (stream !== null && stream.readyState !== EventSource.CLOSED) {
      return;
    }
    const opened = new EventSource("/api/stream");
    opened.addEventListener("open", streamOpened);
    opened.addEventListener("progress", progressChanged);
    opened.addEventListener("resync", progressChanged);
    opened.addEventListener("error", () => streamDropped(opened));
    stream = opened;
  }

  function disconnect() {
    if (stream !== null) {
      stream.close();
      stream = null;
      wasNotShown = true;
    }
  }

  document.addEventListener("DOMContentLoaded", connect);
  document.addEventListener("visibilitychange",
    () => (document.visibilityState === "hidden" ? disconnect() : connect()));
  // The browser may keep a left page and bring it back as it was, without a new load.
  window.addEventListener("pagehide", disconnect);
  window.addEventListener("pageshow", connect);
})();
