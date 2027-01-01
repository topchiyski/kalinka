// The words and facts a page shows, read from the product's own files, so no test types a sentence the page shows
// and a change of wording changes the test with it.
import { readFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

/** The repository root: the folder that holds browser-tests/. */
export const repositoryRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..", "..");

const messagesFile = path.join(repositoryRoot, "academy-server", "src", "main", "resources", "messages.properties");
const lessonsFolder = path.join(repositoryRoot, "courses", "api-rest-assured", "lessons");
const serverPom = path.join(repositoryRoot, "academy-server", "pom.xml");

/** The text of one key of the server's messages.properties, as a page shows it. */
export function message(key: string): string {
  for (const line of readFileSync(messagesFile, "utf8").split(/\r?\n/)) {
    const entry = line.trim();
    const separator = entry.indexOf("=");
    if (entry.startsWith("#") || entry.startsWith("!") || separator <= 0) {
      continue;
    }
    if (entry.slice(0, separator).trim() === key) {
      return entry.slice(separator + 1).trim();
    }
  }
  throw new Error(`No key "${key}" in ${messagesFile}`);
}

/** The words of a message before its first argument, for example "DEV PROFILE (development profile): ". */
export function messageBeforeArgument(key: string): string {
  const text = message(key);
  const argument = text.indexOf("{0}");
  if (argument < 0) {
    throw new Error(`The message "${key}" has no argument {0}: "${text}"`);
  }
  return text.slice(0, argument);
}

/** The title in a lesson file's front-matter, which Today shows for the lesson. */
export function lessonTitle(lessonFileName: string): string {
  const lessonFile = path.join(lessonsFolder, lessonFileName);
  const frontMatter = /^---\r?\n([\s\S]*?)\r?\n---/.exec(readFileSync(lessonFile, "utf8"));
  const title = frontMatter?.[1] === undefined ? null : /^title:[ \t]*(.+)$/m.exec(frontMatter[1]);
  if (title?.[1] === undefined) {
    throw new Error(`No title in the front-matter of ${lessonFile}`);
  }
  return title[1].trim().replace(/^(["'])(.*)\1$/, "$2");
}

/** The version in academy-server/pom.xml, which names the server's jar. */
export function serverVersion(): string {
  const version = /<parent>[\s\S]*?<version>([^<]+)<\/version>/.exec(readFileSync(serverPom, "utf8"));
  if (version?.[1] === undefined) {
    throw new Error(`No parent version in ${serverPom}`);
  }
  return version[1].trim();
}
