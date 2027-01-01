# Test design: opening a course file in the IDE

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-28 · test basis: [technical design, main interfaces](../../design/technical-design.md#64-main-interfaces) and the code in `academy.server.ide` · rows keyed by test method; IDs come with the traceability rows*

Every case below runs with every build, on Windows, macOS and Linux, except one that needs the system's permission
to run a file: `ProcessLauncherTest.aNativeFileWithoutTheExecutableBitNeverStarts` runs on macOS and Linux and is
skipped on Windows with its reason. The cases for macOS and Linux rows pass the system to the finder and the launcher,
so they run on Windows too. No case starts a real IDE: the launcher records each call, then starts a fake IDE, a small
Java program that records what it received. Each refused case proves the launcher was called zero times. All methods
are in `OpenInIdeSecurityTest` unless the row names another class.

## Answers only Kalinka's own page

**Technique:** one header changed at a time from the page's own request; after each refusal the page's request is
sent as a control and must answer `200`.

| Case | Expected | Automated in |
|---|---|---|
| POST with no `Origin` | `403`, no body, zero launches | `aPostWithNoOriginIsRefused` |
| POST with `Origin: http://evil.example` | `403`, no body, zero launches | `aPostFromAnotherSiteIsRefused` |
| POST with `Origin: http://localhost:<another port>` | `403`, no body, zero launches | `aPostFromAnotherLocalPortIsRefused` |
| POST with two `Origin` headers, both the page's own | `403`, no body, zero launches | `aPostWithTwoOriginsIsRefused` |
| POST with the page's `Origin` and no `X-Academy-Client` | `403`, no body, zero launches | `aPostWithoutTheClientHeaderIsRefused` |
| POST with `Host: evil.example:<port>` (a rebinding attempt) | `403`, no body, zero launches | `aPostWithAForeignHostIsRefused` |
| GET on the open path, the found path and an unknown path under it | `405`, `200` (the found list, which starts nothing), `404`; zero launches | `aGetOnAnIdePathLaunchesNothing` |
| HEAD on the same three paths | `405`, `200`, `404`; zero launches | `aHeadOnAnIdePathLaunchesNothing` |
| PUT on the same three paths | `405`, `405`, `404`; zero launches | `aPutOnAnIdePathLaunchesNothing` |

## Opens only the exercise a lesson page names

A lesson page's button uses an address of its own, `POST /lessons/{course}/{lesson}/exercises/{number}/open`, which
reaches the same opener. In these cases the launcher records each launch and starts nothing at all.

**Technique:** as above for the guard, each refusal followed by the page's own request as a control; equivalence
partitioning of the address and of what else a request may name.

| Case | Expected | Automated in |
|---|---|---|
| POST with `Host: attacker.example:<port>` | `403`, no body, zero launches | `PageGuardTest.aForeignHostOpensNoFile` |
| POST with `Origin: http://attacker.example` | `403`, no body, zero launches | `PageGuardTest.aForeignOriginOpensNoFile` |
| POST with the page's `Origin` and no `X-Academy-Client` | `403`, no body, zero launches | `PageGuardTest.aPostWithoutTheClientHeaderOpensNoFile` |
| GET, HEAD and PUT | `405`, zero launches | `OpenInIdePageTest.onlyAPostOpensAFile` |
| An unknown lesson or course; the exercise numbers 0, 01, 99 and a word | `404`, zero launches | `OpenInIdePageTest.anAddressThatNamesNoExerciseAnswers404AndOpensNothing` |
| A body and a query that name another file, line and IDE | one launch, of the file and line the exercise locator found | `OpenInIdePageTest.aRequestThatNamesAnotherFileStillOpensTheExercisesPlace` |
| An exercise with no single test file | `200` with the sentence that says so, zero launches | `OpenInIdePageTest.anExerciseWithNoPlaceOpensNothingAndSaysSo` |

## Answers only this computer

| Case | Expected | Automated in |
|---|---|---|
| The server's bound address | a loopback address; the page's request over loopback answers `200` | `theOpenEndpointIsServedOnLoopbackOnly` |
| A connection to each non-loopback address of the machine | refused or unanswered on the server's port, where a listener on every address is reachable on the same address; on a machine with no such address it passes and prints that it found none | `nonLoopbackAddressesRefuseTheOpenEndpoint` |

## Opens files only inside the course folder

**Techniques:** equivalence partitioning of the path's text and of what it names on disk; boundary values of the line.
Every row answers `200`, `failed`, the reason named, and zero launches.

| Case | Reason | Automated in |
|---|---|---|
| An absolute path to a file inside the course | `outside-course` | `anAbsolutePathIsRefused` |
| `..` in front | `outside-course` | `aParentSegmentInFrontIsRefused` |
| `..` in the middle | `outside-course` | `aParentSegmentInTheMiddleIsRefused` |
| `..` encoded as `%2e%2e` | `outside-course` | `anEncodedParentSegmentIsRefused` |
| Backslash traversal | `outside-course` | `aBackslashTraversalIsRefused` |
| A Windows network path | `outside-course` | `aWindowsNetworkPathIsRefused` |
| A drive letter | `outside-course` | `aDriveLetterIsRefused` |
| A colon (an alternate data stream on Windows) | `outside-course` | `aColonIsRefused` |
| A null character | `outside-course` | `aNulCharacterIsRefused` |
| Other control characters | `outside-course` | `otherControlCharactersAreRefused` |
| A segment ending in a dot | `outside-course` | `aSegmentEndingInADotIsRefused` |
| A segment ending in a space | `outside-course` | `aSegmentEndingInASpaceIsRefused` |
| Windows device names in any case: con, nul and com1, alone and as con.java, nul.md, com1.java and more | `outside-course` | `windowsDeviceNamesAreRefused` |
| A path into `.git` | `outside-course` | `aPathIntoGitIsRefused` |
| A path into `target` | `not-allowed-type` | `aPathIntoTargetIsRefused` |
| A folder | `not-allowed-type` | `aFolderIsRefused` |
| A missing file | `no-such-file` | `aMissingFileIsRefused` |
| A `.class`, `.exe`, `.bat` file and a file with no extension | `not-allowed-type` | `otherFileTypesAreRefused` |
| A course ID the catalog does not know | `not-a-course` | `anUnknownCourseIsRefused` |
| A body that is no request: `null`, an array, a string, `{}`, fields of the wrong type | `not-a-course` | `aBodyThatIsNoRequestIsRefused` |
| A link inside the course that points outside it; skipped with its reason only where the test cannot make a link | `outside-course` | `aLinkThatPointsOutsideTheCourseIsRefused` |
| Line 0 | `line-out-of-range` | `aLineOfZeroIsRefused` |
| Line minus 1 | `line-out-of-range` | `aNegativeLineIsRefused` |
| One line beyond the file's line count | `line-out-of-range` | `aLineBeyondTheFileIsRefused` |
| A line that is not a whole number: text and a fraction | `line-out-of-range` | `aLineThatIsNotANumberIsRefused` |

## Launches safely

The file in the first two rows lies in a folder whose name holds a space and Cyrillic letters. On Windows the fake
IDE reads its own command line from the system, as a native IDE does; a Java program there decodes its arguments in
the system code page and would lose those letters.

| Case | Expected | Automated in |
|---|---|---|
| IntelliJ IDEA running, no IDE named | the fake IDE receives exactly `--line`, the line and the file's absolute real path; the program is the IntelliJ IDEA the finder found | `intellijReceivesTheLineAndTheAbsolutePath` |
| The request names Visual Studio Code | exactly `--goto` and `<absolute real path>:<line>`; the program is the installed Visual Studio Code | `visualStudioCodeReceivesGotoWithPathAndLine` |
| A file named `-dash.java`, as the server asks for it | the last argument is the absolute path, never a word that starts with a dash | `aFileNamedWithALeadingDashArrivesAsAnAbsolutePath` |
| A file named `-dash.java`, as the fake IDE receives it | exactly `--line`, the line and the absolute path | `aDashFileReachesTheFakeIdeAsAnAbsolutePath` |
| The server's environment holds `ELECTRON_RUN_AS_NODE` and `NODE_OPTIONS` | neither is in the fake IDE's environment | `theFakeIdeSeesNoElectronRunAsNodeOrNodeOptions` |
| The fake IDE reads its standard input | its input ends at once | `theFakeIdeGetsAClosedStandardInput` |
| The fake IDE writes a megabyte to each output | it ends, and the answer is `opened` | `aFakeIdeThatFloodsItsOutputStillAnswersOpened` |
| The fake IDE's working folder | the course folder | `theFakeIdeWorksInTheCourseFolder` |
| The fake IDE's own split of a Windows command line | the system's rules for quotes and backslashes, Cyrillic letters kept | `theFakeIdeSplitsACommandLineAsWindowsDoes` |
| Two requests at once | one launch; the second answers `failed`, `busy` | `twoRequestsAtOnceGiveOneLaunchAndOneBusy` |
| The child's environment, at the level of the process | the server's without `ELECTRON_RUN_AS_NODE` and `NODE_OPTIONS`, in any case; only the given variables | `ProcessLauncherTest.theChildEnvironmentDropsElectronRunAsNodeAndNodeOptions`, `ProcessLauncherTest.theChildGetsOnlyTheGivenEnvironmentNotTheServersOwn` |
| The child's input and output, at the level of the process | input from the system's null device; output and error output discarded | `ProcessLauncherTest.theChildReadsAnEmptyStandardInput`, `ProcessLauncherTest.theChildOutputIsDiscarded`, `ProcessLauncherTest.theNullDeviceIsTheSystemsOwn` |
| A program without `.exe` on Windows | not started: `launch-error` | `ProcessLauncherTest.onWindowsOnlyAnExeProgramStarts`, `ProcessLauncherTest.onlyWindowsAsksForAnExeEnding` |
| A text file of shell commands without a `#!` line, on macOS and on Linux | not startable, `launch-error`, and the file the commands would write stays absent | `ProcessLauncherTest.aTextFileWithoutAScriptLineNeverStarts` |
| A script that starts with `#!`, on macOS and on Linux | the same | `ProcessLauncherTest.aScriptLineFileNeverStarts` |
| An empty file, a folder, a missing file, on macOS and on Linux | the same | `ProcessLauncherTest.anEmptyFileNeverStarts`, `ProcessLauncherTest.aFolderNeverStarts`, `ProcessLauncherTest.aMissingFileNeverStarts` |
| A native program of each system, each start of a macOS program for one processor | startable on its own system only | `ProcessLauncherTest.eachSystemStartsItsOwnNativeProgramsOnly` |
| A universal macOS program for 1, 2 and 19 processors | startable on macOS | `ProcessLauncherTest.aUniversalMacOsProgramForOneToNineteenProcessorsStarts` |
| A universal start for 0 or 20 processors, or cut off after its first four bytes | not startable | `ProcessLauncherTest.aUniversalStartWithNoOrTooManyProcessorsNeverStarts`, `ProcessLauncherTest.aFileThatEndsAfterTheUniversalStartNeverStarts` |
| A Java class file given as the program on macOS | not startable, `launch-error` | `ProcessLauncherTest.aJavaClassFileNeverStartsOnMacOs` |
| A native program file this user may not run (macOS and Linux only) | not startable | `ProcessLauncherTest.aNativeFileWithoutTheExecutableBitNeverStarts` |
| A script found in a row's install place, with the switch on | the finder finds it; the launcher answers `launch-error`, and the file it would write stays absent | `IdeFinderTest.aScriptFoundInARowsPlaceNeverStarts` |

## Uses only programs a click proved

**Technique:** every macOS and Linux row's install place laid out as fake folders under a temporary folder, each root
mapped there, with a fake running program in each place; no case reads the real `/Applications`, `/opt`, `/usr/share`
or home folder.

| Case | Expected | Automated in |
|---|---|---|
| Rows no click has proved, with the switch off | none found | `IdeFinderTest.withTheSwitchOffAnUnprovedRowIsSkipped` |
| The same rows, with the switch on | found | `IdeFinderTest.withTheSwitchOnAnUnprovedRowIsUsed` |
| Every macOS and Linux place laid out and running, with the switch off | none found | `IdeFinderTest.onMacOsAndLinuxNoUnclickedProgramIsUsed` |
| The same, through the opener | `failed`, `no-ide-found`, zero launches | `IdeFinderTest.aSwitchOffFinderStartsNothingForAnyUnprovedRow` |
| Every macOS and Linux place laid out, with the switch on | each found, in the table's order | `IdeFinderTest.withTheSwitchOnEveryMacOsAndLinuxPlaceIsFound` |
| A running IDE in its place, with the switch on | first, as running | `IdeFinderTest.withTheSwitchOnARunningIdeInItsPlaceComesBeforeTheInstalledOnes` |
| Two IntelliJ IDEA folders under `/opt`, with the switch on | the newest first | `IdeFinderTest.withTheSwitchOnTheNewestIntellijFolderUnderOptComesFirst` |
| A running program named like an IDE outside its row's places, on macOS and on Linux | not used | `IdeFinderTest.onMacOsAndLinuxARunningProgramOutsideItsInstallPlacesIsNotUsed` |
| Running `Electron`, `Code` and `code` outside every place, with the switch on | not used | `IdeFinderTest.runningElectronAndCodeOutsideThePlacesAreNeverChosen` |
| A root that is a fixed folder | that folder, read from no environment | `IdeFinderTest.aRootThatIsAnAbsoluteFolderIsThatFolder` |
| Every macOS and Linux row | carries no proving click; every Windows row carries one | `IdeTableTest.everyMacOsAndLinuxRowWaitsForAProvingClick` |
| Each IDE on macOS and on Linux | has a row | `IdeTableTest.eachIdeHasAMacOsAndALinuxRow` |
| Every macOS and Linux row's source | says "not yet clicked" and "the installed app layout, not a vendor page", with the vendor pages' read date | `IdeTableTest.everyMacOsAndLinuxRowNamesTheInstalledAppLayout` |
| Every row's program and place | no script name, and no wrapper folder: the Toolbox scripts, `/usr/local/bin`, `/usr/bin/code`, `Contents/Resources/app/bin`, a snap or a flatpak | `IdeTableTest.noEntryIsAScript` |
| Every row's root | an environment variable's name or a fixed folder | `IdeTableTest.everyRootIsAVariableNameOrAnAbsoluteFolder` |

## The switch for the proving click

| Case | Expected | Automated in |
|---|---|---|
| Nothing set | off | `IdeSettingsTest.theSwitchIsOffUnlessSomeoneTurnsItOn` |
| Nothing set, the launch wait beside the switch | 10 seconds | `IdeSettingsTest.theLaunchWaitIsTenSecondsUnlessSomeoneSetsIt` |
| The environment variable `ACADEMY_IDE_TRYUNCLICKEDPROGRAMS=true` | on | `IdeSettingsTest.theSwitchBindsFromTheEnvironmentVariable` |
| The property `academy.ide.try-unclicked-programs=true` | on | `IdeSettingsTest.theSwitchBindsFromTheProperty` |
| The switch on at start | exactly one log line says so | `IdeSettingsTest.withTheSwitchOnTheServerLogsOneLineAtStart` |
| The switch off at start | no line about it | `IdeSettingsTest.withTheSwitchOffTheServerLogsNothingAboutIt` |
| A POST whose body and headers try to turn it on | still off; the answers never name it; one launch, as for any request | `aPostCannotTurnOnUnclickedPrograms` |

## Never leaks

| Case | Expected | Automated in |
|---|---|---|
| An opened file's answer | exactly `result`, `ide`, `fileName` and `line` | `anOpenedFileIsAnsweredWithItsNameAndLineOnly` |
| The found list | each IDE's short ID, name and whether it runs; no program path | `theFoundListNamesEachIdeWithoutItsProgramPath` |
| Answers to every kind of request, opened and refused, with absolute and home paths in them | no answer holds the test computer's path, the academy home or the user's home | `noAnswerHoldsAnAbsolutePathOrTheHomePath` |
| The log written while those requests run | no line holds any of those paths; refused paths are logged as "(not checked)" | `noLogLineHoldsAnAbsolutePathOrTheHomePath` |

## What these cases do not prove

They never start a real IDE. A real click proved both IDEs on Windows. The macOS and Linux rows come from the
installed app layout and no click has proved them, so the finder answers `no-ide-found` there until a click proves a
row; the [click sheet](../exploratory/open-in-ide-click-sheet.md) is how that click is made and written down. The
case that needs the permission to run a file runs only on the macOS and Linux build machines.
