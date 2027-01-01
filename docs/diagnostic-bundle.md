# Bundles for a bug report

When Kalinka goes wrong on your computer, we need to see what happened. One command gathers it into a zip file for you:

```sh
./academy diagnose            # a setup bundle, for a bug report
./academy diagnose --grade    # a grade dispute bundle, when a verdict looks wrong
```

On Windows, run `.\academy.cmd diagnose` with the same option.

The command prints the list of files it put in the zip and where the zip is. It sends nothing. You decide what to send, and where.

## What a setup bundle holds

- `kalinka.log` and its older files from the `logs` folder of your academy home: what the server did.
- The newest 200 lines of your event log, and the newest failing test run.
- The launcher's files from the `target` folder of your Kalinka clone: the build, the self-test and the server output. Each file over 1 MB goes in by its last 1 MB, and the bundle says it was cut.
- `environment.txt`: your operating system, your Java version, whether port 8080 is free and whether a proxy is set. It never holds the proxy address.

A setup bundle never holds your exercise files.

In every file, your home folder is written as `~`. Your user name, your computer's name and anything that looks like a password or a token are written as `[masked]`.

The zip lands in the `diagnostics` folder of your academy home. Its name holds the kind and the time, for example `kalinka-setup-20261216-070000.zip`.

## Look inside before you send it

Open the zip and read the files before you send it anywhere. Masking catches the usual things, but you know your files best. If a line shows something you want to keep private, delete the line and zip the folder again.

Then attach the setup bundle to a new issue made with the "Bug report" form of the project's issues page.

## A grade dispute bundle

When a verdict looks wrong, run `./academy diagnose --grade`. The bundle adds the newest verdict of each item. The command then asks whether to add your exercise files. Only "y" or "yes" adds them; any other answer is no. When the command runs with no terminal to answer in, the answer is no.

Before the zip is written, the command prints this notice:

```text
About the grade dispute bundle:
It holds Kalinka's log files, the newest lines of your event log, the newest verdict of each item and a short report on your setup.
It also holds the end of each of the launcher's files from the target folder of your Kalinka clone, at most 1 MB each: academy-launcher.log, academy-build.log, academy-self-test-maven.log and academy-server.log.
It holds your exercise files only if you say yes below.
Your user name, your computer's name and anything that looks like a password or a token are masked in every file.
Send it only to feedback@kalinka.academy, never to a public issue.
It is used to check this one grade and is then deleted, at the latest 90 days after it arrives.
Your code is read for this dispute only. It is never published or reused in the course without your separate written permission.
The privacy note is docs/privacy.md in your copy of Kalinka.
```

A grade dispute bundle never goes to a public issue. Send it by email to feedback@kalinka.academy. The [privacy note](privacy.md) says what happens to it.

To add your exercise files, run the command in a terminal that can answer: `academy.cmd` in the Windows command prompt, or the terminal of your IDE. Git Bash on Windows may give Java no terminal, so there the answer is always no.

## When the build fails

The command needs the server, so it builds Kalinka first when needed. When that build fails, it makes no bundle. It prints two lines: where the build output is, with your home folder as `~`, and a pointer to this section.

Send the build output instead. It is `target/academy-build.log` in your Kalinka clone. Open it first: it is not masked, so replace your user name and any path with your home folder before you attach it to a bug report.

When your Java is older than 25, `./academy` stops before anything runs and says which JDK to install. Install JDK 25 and run the command again.

## What the command never does

- It reads nothing outside the academy home's `logs` folder and event log, the clone's `target` folder and, after your yes, the `.java` files of the course's tests. A link that leads elsewhere is skipped and named.
- It reads no other project, no solution, no build folder and no IDE folder.
- It finds your clone only when the launcher starts it, never from the folder you happen to be in.
- It sends nothing. The only network call it makes asks whether port 8080 on your own computer is free.
- When a file cannot be read, it writes no zip at all and says which file failed.
