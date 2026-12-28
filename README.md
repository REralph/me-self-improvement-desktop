# ME (Self-Improvement) – Desktop

![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Compose Multiplatform](https://img.shields.io/badge/Compose-Desktop-4285F4?logo=jetpackcompose&logoColor=white)
![Windows](https://img.shields.io/badge/platform-Windows-0078D6?logo=windows&logoColor=white)
![Tests](https://img.shields.io/badge/tests-1824%20passing-brightgreen)
![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)

**ME** is a self-improvement app I designed and built. It puts a habit tracker, a skin-care scheduler, a vitamin
scheduler, a to-do list, a gym log and a dream recorder on one calendar, and turns each day into a score.

This is the **Windows** app. It syncs over home Wi-Fi with [ME for Android](https://github.com/REralph/me-self-improvement-android).
There is also an [iPhone version](https://github.com/REralph/me-self-improvement-ios).

![The calendar: things to do, habits, tonight's skin care and today's vitamins on the left, the month in the middle, the Vitality score on the right](docs/screenshots/calendar.png)

## What it does

- **Habit tracker.** Tick habits off on a month calendar. Each one shows how long since the last time, the current
  streak and how often it was done, and earns or costs points.
- **Skin-care scheduler.** Plans every evening: exfoliating nights, serum nights and rest nights. It never puts two
  exfoliating nights in a row, and it looks at the UV forecast and your work times before picking one.
- **Vitamin and supplement scheduler.** What to take in the morning, at midday and in the evening, with each day's
  total checked against NHS and EFSA upper limits. You can add your own.
- **To-do list and repeating tasks.** Events, chores that come round every few days or weeks, and "smart days" that
  move a chore to your next day off.
- **Dream recorder.** Write a dream down before it fades, keep drafts and search old ones.
- **Gym log.** Every workout with its exercises, sets, weights and total volume.
- **Vitality score.** Each day is worth 100 points from vitamins, skin care, chores and habits, with bonus points on
  top for training, stretching and meditating. The card shows where points were lost and what to change.
- **Days-off countdown.** Work shifts come from [Fourth Better](https://github.com/REralph/fourth-better-work-schedule),
  my rota app, and the 👾 counts down to the next day off.
- **Job tracker.** Reads application emails from Gmail (read-only) and keeps one table of what was applied for, and
  which jobs led to an interview, an offer or a rejection.
- **Life in months.** A whole life as a grid of months, with the ones already lived filled in.

| Skin-care scheduler | Dream recorder |
|---|---|
| ![Skin care page](docs/screenshots/skin-care.png) | ![Dreams page](docs/screenshots/dreams.png) |

| Gym log | Job tracker |
|---|---|
| ![Gym page](docs/screenshots/gym.png) | ![Jobs page](docs/screenshots/jobs.png) |

| Days-off countdown | Life in months |
|---|---|
| ![Countdown on the calendar](docs/screenshots/countdown.png) | ![Life page](docs/screenshots/life.png) |

*The pictures are drawn by the app itself from invented sample data.*

## Try it (Windows 10 or 11, nothing to install)

1. Download `ME-desktop-1.2.0-windows-x64.zip` from the [latest release](https://github.com/REralph/me-self-improvement-desktop/releases/latest)
   and unzip it. Java is included.
2. Double-click **`Start ME demo.bat`**. The app opens with invented sample data and a pretend phone. It reads nothing
   from your PC and saves nothing to it.

Windows may warn that the app isn't code-signed: click **More info**, then **Run anyway**. `ME.exe` on its own is the
real app, which pairs with the phone app over Wi-Fi.

## How it works

- **Phone and PC sync with a secure protocol of its own.** The phone runs a small HTTP server and the PC talks to it.
  Requests are signed with **HMAC-SHA256** (with a timestamp and a one-time number, so they can't be replayed), and
  answers are compressed and encrypted with **AES-256-GCM**. Pairing is one **QR code** scan.
- **The phone holds the records.** Changes made on the PC are sent as commands, which the phone checks and saves. While
  the phone is out of reach they wait in an **offline outbox**, and the later change wins.
- **The planners are plain, tested rules.** Skin care, supplements, streaks and points are ordinary Kotlin with no
  screen or network code in them, and the phone app uses the same files.
- **Gmail through read-only OAuth.** The app sorts application emails by simple rules and keeps only the result, never
  the email.
- **A Kindle page.** ME serves a small black-and-white page to a Kindle on the same Wi-Fi, for ticking things off, with
  live London bus times (TfL) and the rain forecast.
- **It watches its own health.** An activity log, a watchdog that notes where the window froze, and a check for runs
  that didn't close properly.
- **1,824 automated tests**, run on every push by GitHub Actions, which also draws the pictures above and builds the
  Windows app. Extra tests run the phone's real sync code against the PC's when both projects are side by side.

**Built with:** Kotlin 2.4, Compose Multiplatform, Material 3, kotlinx.serialization, Java HTTP client, javax.crypto,
ZXing (QR codes), Gmail REST API with OAuth 2.0, Gradle, jpackage.

## Build and run

Needs JDK 17 or newer on Windows.

```bash
gradlew run                 # start the app
gradlew run --args=--demo   # start it with sample data and a pretend phone
gradlew test                # run the tests
gradlew renderPreviews      # draw every page to a picture (build/previews)
gradlew createDistributable # a folder with ME.exe (build/compose/binaries)
install.bat                 # build it and install it with Desktop and Start-menu shortcuts
```

Without a paired phone the real app shows only its **Phone** page. The demo needs no phone.

The [user guide](docs/USER_GUIDE.md) covers every page and setting. ME was called Mimi until December 2026, so a few
names in the code still say so.

## Licence

[MIT](LICENSE) © 2026 Ralph Estrocio
