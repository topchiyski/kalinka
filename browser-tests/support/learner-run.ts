// A learner's finished test run, as the JUnit side writes it to the event log of a home: one line in the event
// schema, appended in one write and ended with a line feed, since the server reads only whole lines.
import { randomUUID } from "node:crypto";
import { appendFile } from "node:fs/promises";
import path from "node:path";

/** The planted bugs a finished run reports, each with the verdict the grader gave it. */
export interface CaughtBugs {
  item: string;
  visibleBugs: string[];
}

/** One planted bug of a finished run, as the event log holds it; only a visible bug that escaped has a hint. */
export interface PlantedBugResult {
  id: string;
  verdict: "CAUGHT" | "ESCAPED" | "ERRORED";
  hidden: boolean;
  hint?: string;
}

/** A finished run of one item. */
export interface FinishedRun {
  item: string;
  status: "PASSED" | "FAILED" | "ABORTED";
  bugs: PlantedBugResult[];
}

/** Appends to the home's event log one finished run of the item in which every visible bug was caught. */
export async function appendRunThatCatchesEveryBug(home: string, run: CaughtBugs): Promise<void> {
  await appendRun(home, {
    item: run.item,
    status: "PASSED",
    bugs: run.visibleBugs.map((bug) => ({ id: bug, verdict: "CAUGHT", hidden: false })),
  });
}

/** Appends one finished run to the home's event log. */
export async function appendRun(home: string, run: FinishedRun): Promise<void> {
  const event = {
    v: 1,
    id: randomUUID(),
    ts: new Date().toISOString(),
    type: "test.finished",
    source: "browser-tests",
    session: `browser-tests-${randomUUID()}`,
    item: run.item,
    status: run.status,
    durationMs: 0,
    bugs: run.bugs,
    error: run.status === "PASSED" ? null : { message: "the test did not pass" },
  };
  await appendFile(path.join(home, "events.jsonl"), `${JSON.stringify(event)}\n`, "utf8");
}
