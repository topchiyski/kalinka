// Ends the Kalinka servers that this folder's test runs started and left running, and only those. A process number
// alone proves nothing, since the system reuses numbers: a process is ended only when its command line names a home
// under browser-tests/test-results. Any other process is named and left running.
import { spawnSync } from "node:child_process";
import { existsSync, readdirSync, readFileSync, rmSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const testResultsFolder = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..", "test-results");
const serverRecordsFolder = path.join(testResultsFolder, "servers");

/**
 * The command line of a running process, or "" when no process has that number.
 * @param {number} processId
 * @returns {string}
 */
function commandLineOf(processId) {
  const lookup = process.platform === "win32"
    ? spawnSync("powershell.exe", ["-NoProfile", "-NonInteractive", "-Command",
      `(Get-CimInstance Win32_Process -Filter 'ProcessId=${processId}').CommandLine`],
    { encoding: "utf8", windowsHide: true })
    : spawnSync("ps", ["-o", "args=", "-p", String(processId)], { encoding: "utf8" });
  if (lookup.error !== undefined) {
    throw new Error(`Cannot read the command line of process ${processId}: ${lookup.error.message}`);
  }
  // ps answers 1 when no process has the number; Get-CimInstance answers 0 and prints nothing.
  if (process.platform === "win32" && lookup.status !== 0) {
    throw new Error(`Cannot read the command line of process ${processId}: ${lookup.stderr}`);
  }
  return lookup.stdout.trim();
}

/**
 * A path or command line in one form, so the two can be compared on every system.
 * @param {string} text
 * @returns {string}
 */
function comparable(text) {
  const forward = text.replaceAll("\\", "/");
  return process.platform === "win32" ? forward.toLowerCase() : forward;
}

/**
 * Whether a command line is that of a server one of these tests started with the given home.
 * @param {string} commandLine
 * @param {string} home
 * @returns {boolean}
 */
function isServerOfThisFolder(commandLine, home) {
  const homeIsOurs = comparable(home).startsWith(`${comparable(testResultsFolder)}/`);
  return homeIsOurs && comparable(commandLine).includes(comparable(`-Dacademy.home=${home}`));
}

/**
 * Ends the server one record names, if the record's process is still that server.
 * @param {string} recordFile
 */
function stopServerOf(recordFile) {
  const record = JSON.parse(readFileSync(recordFile, "utf8"));
  const commandLine = commandLineOf(record.processId);
  if (commandLine === "") {
    console.log(`Process ${record.processId} has already ended.`);
  } else if (isServerOfThisFolder(commandLine, record.home)) {
    process.kill(record.processId);
    console.log(`Stopped process ${record.processId}, the server with the home ${record.home}.`);
  } else {
    console.log(`Process ${record.processId} is not a server these tests started; left running: ${commandLine}`);
  }
  rmSync(recordFile);
}

const records = existsSync(serverRecordsFolder)
  ? readdirSync(serverRecordsFolder).filter((name) => name.endsWith(".json"))
  : [];
if (records.length === 0) {
  console.log("No server record: no server of these tests is running.");
}
for (const name of records) {
  stopServerOf(path.join(serverRecordsFolder, name));
}
