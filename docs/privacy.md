# Privacy note

Kalinka runs on your computer and sends nothing about you anywhere. Your progress, your event log and Kalinka's log files stay in your academy home. There is no account, no tracking and no data sent home.

If the box for the course videos is ticked when you press the button, your computer asks GitHub for the files. GitHub then sees your internet address, as with any download. Kalinka sends no name, no progress and no identifier with the request. The videos are kept in `.kalinka/clips` in your home folder. You can delete that folder whenever you like; Kalinka then asks again before it fetches anything.

This note covers the one case where you send us something yourself: a bundle made by `./academy diagnose`. The [bundle guide](diagnostic-bundle.md) says how to make one and how to look inside it first.

## A setup bundle

You attach a setup bundle to a public bug report, so anyone can read it. It holds Kalinka's log files, the newest lines of your event log, the launcher's output and a short report on your setup, all masked. It never holds your exercise files. Open it and look before you post it.

## A grade dispute bundle

You send a grade dispute bundle by email to feedback@kalinka.academy, never to a public issue.

**What is collected.** Kalinka's log files, the newest lines of your event log, the newest verdict of each item and a short report on your setup. The bundle also holds the end of each of the launcher's files from the target folder of your Kalinka clone, at most 1 MB each: academy-launcher.log, academy-build.log, academy-self-test-maven.log and academy-server.log. Your exercise files are in it only if you said yes when the command asked. Your user name, your computer's name and anything that looks like a password or a token are masked in every file.

**Why.** To check the one grade you dispute: whether the grader was right about your test.

**How long it is kept.** Until the dispute is closed, and then it is deleted. It is kept 90 days at the most after it arrives.

**What happens to your code.** It is read for this dispute only. It is never published or reused in the course without your separate written permission.

**Who to contact.** Write to feedback@kalinka.academy with any question about your bundle.

**How to ask for deletion.** Write to feedback@kalinka.academy and ask us to delete your bundle. Name the date you sent it. We delete it and tell you when it is done.
