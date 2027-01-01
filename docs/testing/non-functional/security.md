# Security test specification

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Performance](performance.md) · **Security** · [Accessibility](accessibility.md) · [Compatibility](compatibility.md)

*Version 1.0.0 · last reviewed 2026-12-30 · risks: [RISK-06](../risk-register.md#register), [RISK-13](../risk-register.md#register), [RISK-17](../risk-register.md#register), [RISK-20](../risk-register.md#register), [RISK-21](../risk-register.md#register) · scope: our own code on the learner's machine*

## Threat model

The server runs on the learner's machine and binds to `127.0.0.1`. That stops other machines from reaching it, but it does not stop **web pages open in the learner's own browser**: any site can make the browser send requests to `http://localhost:8080`. That is the main threat.

| ID | Threat (STRIDE category) | Attack path | Control | Tests |
|---|---|---|---|---|
| THREAT-01 | Tampering | A malicious page sends `POST /api/progress/reset` or fake `notify` calls from the learner's browser (CSRF) | A foreign `Origin` is refused on every path; state-changing requests on every path except `/shelf/**` also need a matching `Origin` and the `X-Academy-Client` header (DESIGN-CHANGE-01; `/shelf/**`, the Shelf the lessons test, is exempt from the second check by the owner's decision); the custom header forces a CORS preflight, which the server refuses for foreign origins | SECURITY-03, SECURITY-04 |
| THREAT-02 | Information disclosure | DNS rebinding: a hostile domain re-resolves to 127.0.0.1, so the browser treats the localhost server as same-origin and reads `/api/progress` | `Host` header must be `localhost` or `127.0.0.1` with the configured port (DESIGN-CHANGE-01) | SECURITY-02, SECURITY-05 |
| THREAT-03 | Information disclosure | Another device on the network connects to the server | Bind to loopback only | SECURITY-01 |
| THREAT-04 | Tampering, elevation | Path traversal: a crafted academy home, archive name or docs path writes or reads outside the intended folder | Normalize and contain all paths | SECURITY-06, SECURITY-07 |
| THREAT-05 | Elevation | Script injection through lesson markdown rendered in the docs reader | Sanitized rendering, no raw HTML | SECURITY-08 |
| THREAT-06 | Information disclosure | Usernames or paths leak through exported error messages | Redaction ([TEST-CONDITION-LOG-13 to TEST-CONDITION-LOG-15](../test-design/event-log-and-home.md#redaction)) | Covered in event log spec |
| THREAT-07 | Supply chain | A vulnerable or compromised dependency | Dependabot, CodeQL. Planned: OWASP Dependency-Check | SECURITY-09 |
| THREAT-08 | Information disclosure | Secrets committed to the repository | GitHub secret scanning, isolation guard | SECURITY-10 |
| THREAT-09 | Elevation, tampering | A page or a request makes the server open a file outside the course folder, choose the program, or pass an option to it | The server opens only files inside the course folder, answers only this computer and Kalinka's own page (the existing guard), runs only a program from its own table, and builds the arguments itself | SECURITY-11 to SECURITY-13, SECURITY-16 to SECURITY-19 |
| THREAT-10 | Tampering | A corrupt or tampered lesson video is played | The clip list in the repository with its checksums, the fixed release hosts, and file names taken from the clip list | SECURITY-14, SECURITY-20, SECURITY-21, SECURITY-30 |
| THREAT-11 | Tampering, spoofing | A giving link points elsewhere | A build check: every giving link is https and on the allow list | SECURITY-15 |
| THREAT-12 | Information disclosure | A diagnostic bundle carries what names the learner, a secret, a file from outside its folders or the learner's code, and the learner posts it in public | The bundle reads only its allowed folders by real path, masks every file and line, takes exercise files only after a yes, writes all or nothing, sends nothing, and finds the clone only through the launcher's property | SECURITY-22 to SECURITY-29 |

## Test conditions

| ID | Condition | Expected | Automated in | Gate |
|---|---|---|---|---|
| SECURITY-01 | Connect to the server port on a non-loopback interface | On each non-loopback address, the server's port behaves exactly like a closed port (refused or silently dropped, as that machine treats closed ports), checked against a listener on the wildcard address that does answer on the same address | `BindAddressIT` | Main |
| SECURITY-02 | Request with `Host: evil.example:8080` or `Host: 127.0.0.1.evil.example` | `403`, no body | `LocalhostGuardTest` | PR |
| SECURITY-03 | `POST`, `PUT` or `DELETE` with a foreign `Origin` on any path, or without a matching `Origin` or `X-Academy-Client` on any path except `/shelf/**` | `403`; nothing changes in the event log | `LocalhostGuardTest` | PR |
| SECURITY-04 | `OPTIONS` preflight from a foreign origin | No `Access-Control-Allow-Origin` header; request not allowed | `LocalhostGuardTest` | PR |
| SECURITY-05 | `GET /api/stream` and `GET /api/progress` with a foreign `Host` | `403`; the SSE stream is not opened | `LocalhostGuardTest` | PR |
| SECURITY-06 | Academy home or archive names containing `..`, symlinks out of the home, or absolute paths | Resolved path stays inside the home; reset never writes outside it | `PathContainmentTest` | PR |
| SECURITY-07 | Docs and static requests such as `/docs/../../etc/passwd` and encoded forms of them | `400` or `404`; nothing outside the content folder served | `StaticPathTraversalTest` | PR |
| SECURITY-08 | Markdown with `<script>`, `javascript:` links and event-handler attributes | Rendered inert (see [TEST-CONDITION-FRONTEND-06](../test-design/frontend.md#page-test-conditions)) | `MarkdownSanitizerTest`, `GuidesPageTest` | PR |
| SECURITY-09 | Dependencies | No known vulnerability with CVSS 7.0 or higher unaddressed for more than 7 days | Dependabot alerts. Planned: OWASP Dependency-Check | Planned: nightly |
| SECURITY-10 | Repository content | No secrets; no tracked learner data | Secret scanning, [isolation guard](../test-design/event-log-and-home.md#isolation-guard) | PR |
| SECURITY-11 | An Open in IDE request for a path with `..`, an absolute path, a link that points out of the course, a Windows device name, a path into `.git` or `target`, or a missing file | Refused; nothing launched | `OpenInIdeSecurityTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-12 | An Open in IDE request with a foreign `Origin` or `Host` | `403`; nothing launched | `OpenInIdeSecurityTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-13 | An Open in IDE request that tries to name the program, an argument or an option | Nothing in a request chooses the program, an argument or an option; a file named like an option arrives as a path; the program's environment carries none of the variables that make an editor run code | `OpenInIdeSecurityTest`, `ProcessLauncherTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-14 | A lesson video that is cut short, too large or another file than the clip list states | Not kept and not played; the page says that not every video arrived | `ClipFetcherTest` | PR |
| SECURITY-15 | Every giving link | https and on the allow list, checked by the build | `GivingLinksTest` | PR |
| SECURITY-16 | The setup report and the Open in IDE answer | Hold no absolute path and no home path | `SetupReportTest` for the setup report; `OpenInIdeSecurityTest` for the answer ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-17 | An Open in IDE request with no `Origin` | Refused; nothing launched | `OpenInIdeSecurityTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-18 | The Open in IDE endpoint, asked from an address other than loopback | Answers on the loopback address only | `OpenInIdeSecurityTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-19 | Windows path forms of a course file: an alternate data stream (`name:stream`), a short 8.3 name, another letter case or Unicode form of the course folder, a trailing dot or space | Refused, or resolved to the same file inside the course and nothing else | `OpenInIdeSecurityTest` ([Open in IDE test design](../test-design/open-in-ide.md)) | PR |
| SECURITY-20 | The lesson video download | Only https. Only github.com is asked, for this repository's release download path only, and after at most one redirect a host under `githubusercontent.com` ([technical design, 6.8](../../design/technical-design.md#68-jobs-the-server-does-for-the-pages)); any other redirect is refused before its host is asked; no setting changes the hosts; no cookie and no authorization header is sent; the saved file name comes from Kalinka's clip list, never from the server; a file is never kept or played before its checksum matches; one class goes online, and it is the only one that writes files, into the clip folder alone | `ClipFetcherTest`, `ServerBoundariesTest` | PR |
| SECURITY-21 | The lesson video download request | Carries nothing about the learner: no identifier, no query string of Kalinka's own, no cookie, and `Kalinka` as its only name (the promise of [TEST-CONDITION-FRONTEND-31](../test-design/frontend.md#page-test-conditions)) | `ClipFetcherTest` | PR |
| SECURITY-22 | A link in the academy home's `logs` folder, the clone's `target` folder or the course's test folder leads outside it | The file is not in the bundle, and the command prints it as "skipped: outside allowed folders" (on Windows with a junction when the user may not make a symbolic link; a test that can make neither is skipped and says why) | `BundleRootsTest` | PR |
| SECURITY-23 | A proxy setting holds a user and a password | The environment report says only whether a proxy is set; neither the user nor the password is anywhere in the bundle | `EnvironmentReportTest`, `MaskerTest` | PR |
| SECURITY-24 | A line with the home path, the user name, the machine name and a secret value in each kind of bundle file: the log, the event log tail, a launcher file, the environment report and an exercise file | None of them survives in a file, a file name or a printed line | `BundleMaskingTest` | PR |
| SECURITY-25 | A bundle file cannot be read, a folder cannot be resolved, or the zip cannot be written | One line naming what failed, exit 1, no zip and no temporary file left | `FailClosedTest`, `DiagnosticZipTest` | PR |
| SECURITY-26 | The names inside a bundle, and a second run in the same second | Every entry is a relative name under one top folder named like the zip, never absolute and never `..`; a second bundle gets a new name and the first one stays | `DiagnoseCommandTest`, `DiagnosticZipTest` | PR |
| SECURITY-27 | Exercise files for a grade dispute | They go in only after "y" or "yes"; with no terminal the answer is no; only `.java` files of the course's tests, never the build folder or the solutions; a file over 200 KB, and any file past 2 MB in all, is left out and named | `LearnerFilesTest` | PR |
| SECURITY-28 | The network use of the diagnose command | Only the port check uses a network type, and it connects to 127.0.0.1 port 8080 by its four bytes, never by a name | `DiagnoseBoundariesTest`, `PortCheckTest` | PR |
| SECURITY-29 | The command runs from another working folder that holds decoy files | It reads nothing there: the academy home comes from the home resolver, the clone only from the launcher's `academy.repository`; without that property it reads nothing, says how to run it and exits 1 | `DiagnoseModeTest`, `DiagnoseCommandTest`, `RepositoryPropertyCloneTest` | PR |
| SECURITY-30 | A request for a clip of a lesson | Only the address of a listed clip is answered, and its video only while the file has the size and the checksum the clip list states; any other name, a way up the folders or a changed file gets `404` or `400`; the address never becomes a path | `ClipFolderTest`, `LessonClipsTest` | PR |

[CHARTER-09](../exploratory/charters.md#charter-09-make-open-in-ide-open-something-else) is the security charter of [RISK-17](../risk-register.md#register): it explores Open in IDE for what these conditions did not predict.

## Authorization boundary

All security testing targets this project's own code, run locally or in CI. No tests probe third-party systems.

## Not covered

- Malware already running as the learner's OS user: it can read the home folder directly, and no application control changes that.
- Hardening of the learner's browser or OS.
