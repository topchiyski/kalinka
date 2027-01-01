# Click sheet: opening a course file in the IDE on macOS and Linux

> [Testing hub](../README.md) · [Charters](charters.md) · [Test design: opening a course file in the IDE](../test-design/open-in-ide.md)

*Version 1.0.0 · last reviewed 2026-12-18*

Kalinka can ask the IDE to open a course file at a line. On Windows a real click proved it. On macOS and Linux the
server knows where IntelliJ IDEA and Visual Studio Code usually install, but no one has clicked there yet, so the
server does not use those places. This sheet is that click. Fill it in as you go, one copy per computer, and send it
back with the listing at the end.

You need about 45 minutes. Nothing here changes your IDE's settings or your files outside the Kalinka folder.

## 1. Before you start

- [ ] Java 25 is installed (`java -version` says 25).
- [ ] Kalinka is cloned twice: once in a plain folder, and once in a folder whose name holds a space and Cyrillic
      letters, for example `Kalinka тест`.
- [ ] Install IntelliJ IDEA the vendor's usual way: on macOS, the app dragged to Applications; on Linux, the archive
      unpacked under `/opt` or the Toolbox App.
- [ ] Install Visual Studio Code the vendor's usual way: on macOS, the app dragged to Applications; on Linux, the
      `.deb` or `.rpm` package.

Write down what you installed:

| | Version | How installed | Where it landed |
|---|---|---|---|
| Computer and system version | | | |
| IntelliJ IDEA | | | |
| Visual Studio Code | | | |

## 2. Start Kalinka with the switch on

The switch makes the server try the install places no click has proved yet. Set it for this one start only, in the
terminal you start Kalinka from, then start Kalinka from the clone's folder:

```
ACADEMY_IDE_TRYUNCLICKEDPROGRAMS=true ./academy --no-browser
```

The server's log should hold one line that says it also tries the IDE programs no real click has proved yet. When you
are done, stop the server; the next start without the variable has the switch off again.

## 3. Ask the server to open a file

The page that shows the button comes later, so ask the way the page will, from a second terminal. Use a file and a
line that exist in your clone:

```
curl -s http://localhost:8080/api/ide/open \
  -H 'Origin: http://localhost:8080' -H 'X-Academy-Client: academy-page' -H 'Content-Type: application/json' \
  -d '{"course":"rest-assured","file":"src/test/java/academy/restassured/lesson01/FirstRequestExerciseTest.java","line":12}'
```

Add `,"ide":"intellij"` or `,"ide":"vscode"` inside the braces to ask for one IDE. To see what the server found, ask
`curl -s http://localhost:8080/api/ide/found`.

## 4. The cases

Write the answer the server gave and what you saw in the IDE. "At the line" means the cursor stands on the line asked
for.

| Case | Expected | What happened |
|---|---|---|
| IntelliJ IDEA running, no IDE named | `opened`; IntelliJ IDEA shows the file at the line | |
| IntelliJ IDEA closed, no other IDE running, `"ide":"intellij"` | `starting` or `opened`; IntelliJ IDEA starts and shows the file at the line | |
| Visual Studio Code running, no IDE named | `opened`; Visual Studio Code shows the file at the line | |
| Visual Studio Code closed, `"ide":"vscode"` | `starting` or `opened`; Visual Studio Code starts and shows the file at the line | |
| Both running, no IDE named | the one you started last opens the file at the line | |
| The same request from the clone whose folder has a space and Cyrillic letters | the IDE shows the right file, the folder name unchanged | |
| `/api/ide/found` with both installed | both listed, the running ones first, no path in the answer | |

## 5. Didn't open?

Stop the server and start it again without the variable:

```
./academy --no-browser
```

| Case | Expected | What happened |
|---|---|---|
| Any IDE running, no IDE named | `failed`, `no-ide-found`, with the file's name and line, so you can open it by hand | |
| `/api/ide/found` | an empty list | |

## 6. The listing to send back

The server knows two names for the Visual Studio Code program on macOS, and the IntelliJ IDEA program on Linux may or
may not sit beside its script. Copy the output of these lines into your reply.

On macOS:

```
ls -l "/Applications/IntelliJ IDEA.app/Contents/MacOS" "/Applications/Visual Studio Code.app/Contents/MacOS"
```

If an app is under `~/Applications` or has another name, list its `Contents/MacOS` folder the same way.

On Linux, for each install folder you used:

```
ls -l /opt/<the IntelliJ IDEA folder>/bin /usr/share/code
```

For the Toolbox App, list `~/.local/share/JetBrains/Toolbox/apps/` and the `bin` folder of the IntelliJ IDEA folder
under it.

## 7. What happens next

Each row your click proves gets that click written into Kalinka's table of IDE programs: the system, the IDE's version
and the date. From then on that row is used with the switch off, as the Windows rows are. A row the listing shows to be
wrong is changed or removed before it is ever used.
