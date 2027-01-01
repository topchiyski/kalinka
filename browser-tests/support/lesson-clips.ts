// A copy of lesson 01 with clips, for the tests of a lesson page's player: no real clip is in this repository. The copy
// holds the lesson, a clip list and captions; the videos go into the home of the server a test started.
import { createHash, randomUUID } from "node:crypto";
import { copyFileSync, mkdirSync, writeFileSync } from "node:fs";
import path from "node:path";
import { clipFolder, testResultsFolder } from "./kalinka-server.ts";
import { repositoryRoot } from "./product-words.ts";

/** A step of lesson 01 that has a clip in the copy, with the words its captions hold. */
export interface TestClip {
  step: string;
  words: string;
  video: Buffer;
}

/** The length the copy's list states for every clip. */
export const clipSeconds = 30;

const lessonFile = path.join("courses", "api-rest-assured", "lessons", "01-first-request.md");

/** Thirty seconds of a dark picture, 32 by 18 pixels, without sound: longer than a test looks at it. */
const darkPicture = Buffer.from([
  "AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAA2Ztb292AAAAbG12aGQAAAAAAAAAAAAAAAAAAAPoAAB1MAABAAABAAAAAAAA",
  "AAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACAAACtXRy",
  "YWsAAABcdGtoZAAAAAMAAAAAAAAAAAAAAAEAAAAAAAB1MAAAAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAA",
  "AAAAAAAAAEAAAAAAIAAAABIAAAAAACRlZHRzAAAAHGVsc3QAAAAAAAAAAQAAdTAAAAAAAAEAAAAAAi1tZGlhAAAAIG1kaGQAAAAA",
  "AAAAAAAAAAAAAEAAAAeAAFXEAAAAAAAtaGRscgAAAAAAAAAAdmlkZQAAAAAAAAAAAAAAAFZpZGVvSGFuZGxlcgAAAAHYbWluZgAA",
  "ABR2bWhkAAAAAQAAAAAAAAAAAAAAJGRpbmYAAAAcZHJlZgAAAAAAAAABAAAADHVybCAAAAABAAABmHN0YmwAAACoc3RzZAAAAAAA",
  "AAABAAAAmHZwMDkAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAIAASAEgAAABIAAAAAAAAAAEPTGF2YyBsaWJ2cHgtdnA5AAAAAAAA",
  "AAAAAAAAAAAAAAAY//8AAAAUdnBjQwEAAAAACoICAgIAAAAAAApmaWVsAQAAAAAQcGFzcAAAAAEAAAABAAAAFGJ0cnQAAAAAAAAD",
  "6AAAAHsAAAAYc3R0cwAAAAAAAAABAAAAHgAAQAAAAAAUc3RzcwAAAAAAAAABAAAAAQAAABxzdHNjAAAAAAAAAAEAAAABAAAAHgAA",
  "AAEAAACMc3RzegAAAAAAAAAAAAAAHgAAAB0AAAAPAAAADwAAAA8AAAAPAAAADwAAAA8AAAAPAAAADwAAAA8AAAAPAAAADwAAAA8A",
  "AAAPAAAADwAAAA8AAAAPAAAADwAAAA8AAAAPAAAADgAAAA8AAAAPAAAADwAAAA8AAAAPAAAADwAAAA8AAAAPAAAADwAAABRzdGNv",
  "AAAAAAAAAAEAAAOSAAAAPXVkdGEAAAA1bWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAIaWxzdAAA",
  "AAhmcmVlAAAB121kYXSCSYNCAAHwARYAOCQcGEIAADBgAAAQ3//9ZrxAAIYAQJKcAElAAANgAABDQIYAQJKcAErAAANgAABDQIYA",
  "QJKcAEnAAANgAABDQIYAQJKcAEigAANgAABDQIYAQJKcAEeAAANgAABDQIYAQJKcAEbgAANgAABDQIYAQJKcAEZAAANgAABDQIYA",
  "QJKcAEXAAANgAABDQIYAQJKcAEVAAANgAABDQIYAwJKcAEEAAANgAABDQIYAQJKcAETgAANgAABDQIYAQJKcAERgAANgAABDQIYA",
  "QJKcAEQAAANgAABDQIYAQJKcAEOgAANgAABDQIYAQJKcAENAAANgAABDQIYAQJKcAEMAAANgAABDQIYAQJKcAELAAANgAABDQIYA",
  "QJKcAEKAAANgAABDQIYAQJKcAEJAAANgAABDQIYAwJKcAEAAAAIAAENAhgBAkpwAQgAAA2AAAENAhgBAkpwAQeAAA2AAAENAhgBA",
  "kpwAQcAAA2AAAENAhgBAkpwAQYAAA2AAAENAhgBAkpwAQWAAA2AAAENAhgBAkpwAQSAAA2AAAENAhgBAkpwAQQAAA2AAAENAhgBA",
  "kpwAQOAAA2AAAENAhgBAkpwAQOAAA2AAAENA",
].join(""), "base64");

/** A clip of the theory, which plays. */
export const theoryClip: TestClip = {
  step: "theory-1",
  words: "A good question has a wrong answer.",
  video: darkPicture,
};

/** A clip of the worked example, which plays. */
export const exampleClip: TestClip = { step: "example-1", words: "Change 200 to 201.", video: darkPicture };

/** A clip of the real incident whose file no browser can play. */
export const unplayableClip: TestClip = {
  step: "real-incident-1",
  words: "The status said success.",
  video: Buffer.from("no video at all"),
};

/** Makes a copy of lesson 01 whose list names the clips, and gives its folder. */
export function lessonOneWithClips(clips: TestClip[]): string {
  const copy = path.join(testResultsFolder, "lesson-copies", randomUUID());
  const list = path.join(path.dirname(path.join(copy, lessonFile)), "clips");
  mkdirSync(path.join(copy, ".mvn"), { recursive: true });
  mkdirSync(list, { recursive: true });
  copyFileSync(path.join(repositoryRoot, lessonFile), path.join(copy, lessonFile));
  for (const clip of clips) {
    writeFileSync(path.join(list, `${clipName(clip)}.vtt`), `WEBVTT\n\n00:00.000 --> 00:30.000\n${clip.words}\n`);
  }
  writeFileSync(path.join(list, "clips.yaml"), `clips:\n${clips.map(listEntry).join("")}`);
  return copy;
}

/** Puts the clips' videos where the server with this home looks for them. */
export function putVideos(home: string, clips: TestClip[]): void {
  const folder = path.join(clipFolder(home), "rest-assured");
  mkdirSync(folder, { recursive: true });
  for (const clip of clips) {
    writeFileSync(path.join(folder, `${clipName(clip)}.mp4`), clip.video);
  }
}

function clipName(clip: TestClip): string {
  return `01-first-request-${clip.step}-v1`;
}

function listEntry(clip: TestClip): string {
  const checksum = createHash("sha256").update(clip.video).digest("hex");
  return `  - item: rest-assured/01-first-request/${clip.step}
    version: 1
    seconds: ${clipSeconds}
    bytes: ${clip.video.length}
    sha256: "${checksum}"
    release: clips-2027-01-04
`;
}
