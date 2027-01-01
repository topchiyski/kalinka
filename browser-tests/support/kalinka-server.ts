// Starts the real Kalinka server from its jar for one test: the same main class the Start Kalinka run setting runs,
// on a free port and with a new home under test-results/, never on port 8080 and never on the learner's own home.
import { spawn, type ChildProcess } from "node:child_process";
import { randomUUID } from "node:crypto";
import { closeSync, existsSync, mkdirSync, openSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { createServer } from "node:net";
import path from "node:path";
import { setTimeout as pause } from "node:timers/promises";
import { repositoryRoot, serverVersion } from "./product-words.ts";

/** The folder every run of these tests writes to; git ignores it. */
export const testResultsFolder = path.join(repositoryRoot, "browser-tests", "test-results");

/** Where each started server's record lies, so the stop-servers script can find a server a crashed run left. */
export const serverRecordsFolder = path.join(testResultsFolder, "servers");

const homesFolder = path.join(testResultsFolder, "homes");
// The port of the learner's own Kalinka, which a test never takes.
const kalinkaPort = 8080;
const startLimitMilliseconds = 60_000;
const stopLimitMilliseconds = 30_000;
const healthCheckEveryMilliseconds = 250;

/** One Kalinka server this folder started, with its own port and home; stop() ends it and is safe to call twice. */
export class KalinkaServer {
  readonly address: string;
  readonly home: string;
  private readonly serverProcess: ChildProcess;
  private readonly recordFile: string;

  /** A started server process with the port and home it was given and the record that names it. */
  constructor(serverProcess: ChildProcess, port: number, home: string, recordFile: string) {
    this.serverProcess = serverProcess;
    this.address = `http://127.0.0.1:${port}`;
    this.home = home;
    this.recordFile = recordFile;
  }

  /** Ends the server process and waits until it has ended, then removes its record. */
  async stop(): Promise<void> {
    if (this.isRunning()) {
      const ended = new Promise((resolve) => this.serverProcess.once("exit", resolve));
      this.serverProcess.kill();
      const outcome = await Promise.race([ended, pause(stopLimitMilliseconds, "still running")]);
      if (outcome === "still running") {
        this.serverProcess.kill("SIGKILL");
        await ended;
      }
    }
    rmSync(this.recordFile, { force: true });
  }

  /** Whether the server process has not ended yet. */
  isRunning(): boolean {
    return this.serverProcess.exitCode === null && this.serverProcess.signalCode === null;
  }

  /** The last lines the server wrote to its console, to explain a failed start. */
  consoleTail(): string {
    const consoleFile = path.join(this.home, "server-console.log");
    return existsSync(consoleFile) ? readFileSync(consoleFile, "utf8").split(/\r?\n/).slice(-40).join("\n") : "";
  }
}

/** A proxy that nothing answers for: a server started here can ask no other computer, whatever a test presses. */
const noWayOut = ["-Dhttps.proxyHost=127.0.0.1", "-Dhttps.proxyPort=1"];

/** The folder a server started here reads its clips' videos from: in its own home, never the learner's. */
export function clipFolder(home: string): string {
  return path.join(home, "clips");
}

/**
 * Starts a server on a free port with a new home and waits until its health check answers. It reads the lessons of
 * this repository, or of the copy in lessonsFrom.
 */
export async function startKalinkaServer(lessonsFrom: string = repositoryRoot): Promise<KalinkaServer> {
  const jar = serverJar();
  const port = await freePort();
  const home = path.join(homesFolder, randomUUID());
  mkdirSync(home, { recursive: true });
  mkdirSync(serverRecordsFolder, { recursive: true });
  const consoleFile = openSync(path.join(home, "server-console.log"), "w");
  // The home goes in as a system property: the server reads it before Spring starts, to place its log folder.
  const serverProcess = spawn(javaCommand(), [`-Dacademy.home=${home}`, ...noWayOut, "-jar", jar,
    `--server.port=${port}`,
    `--academy.clips.folder=${clipFolder(home)}`, `--academy.repository=${lessonsFrom}`], {
    cwd: repositoryRoot,
    stdio: ["ignore", consoleFile, consoleFile],
    windowsHide: true,
  });
  closeSync(consoleFile);
  if (serverProcess.pid === undefined) {
    throw new Error(`The server process did not start: ${javaCommand()} -jar ${jar}`);
  }
  const recordFile = path.join(serverRecordsFolder, `${serverProcess.pid}.json`);
  writeFileSync(recordFile, JSON.stringify({ processId: serverProcess.pid, port, home }), "utf8");
  const server = new KalinkaServer(serverProcess, port, home, recordFile);
  await untilHealthy(server);
  return server;
}

function serverJar(): string {
  const jar = path.join(repositoryRoot, "academy-server", "target", `academy-server-${serverVersion()}.jar`);
  if (!existsSync(jar)) {
    throw new Error(`The server jar is missing: ${jar}. Build it from the repository root first: `
      + "./mvnw -B -pl academy-server -am package -DskipTests");
  }
  return jar;
}

function javaCommand(): string {
  const javaHome = process.env["JAVA_HOME"];
  const javaName = process.platform === "win32" ? "java.exe" : "java";
  return javaHome === undefined || javaHome === "" ? javaName : path.join(javaHome, "bin", javaName);
}

async function freePort(): Promise<number> {
  for (;;) {
    const port = await portTheSystemGives();
    if (port !== kalinkaPort) {
      return port;
    }
  }
}

function portTheSystemGives(): Promise<number> {
  return new Promise((resolve, reject) => {
    const probe = createServer();
    probe.once("error", reject);
    probe.listen(0, "127.0.0.1", () => {
      const bound = probe.address();
      const port = typeof bound === "object" && bound !== null ? bound.port : 0;
      probe.close(() => resolve(port));
    });
  });
}

async function untilHealthy(server: KalinkaServer): Promise<void> {
  const deadline = Date.now() + startLimitMilliseconds;
  while (Date.now() < deadline) {
    if (!server.isRunning()) {
      throw new Error(`The server ended while starting. Its last console lines:\n${server.consoleTail()}`);
    }
    if (await answersHealth(server.address)) {
      return;
    }
    await pause(healthCheckEveryMilliseconds);
  }
  await server.stop();
  throw new Error(`The server did not answer its health check within ${startLimitMilliseconds} ms. Its last `
    + `console lines:\n${server.consoleTail()}`);
}

async function answersHealth(address: string): Promise<boolean> {
  try {
    const health = await fetch(`${address}/actuator/health`, { cache: "no-store" });
    return health.ok;
  } catch {
    // Nothing listens on the port yet while the server starts: ask again.
    return false;
  }
}
