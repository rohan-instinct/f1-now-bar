# F1 Now Bar replay test

Small Android app (Java, no Gradle) that replays a finished Formula 1 race from the free OpenF1 historical API
and keeps one ongoing notification up to date:

- title: top three, e.g. `P1 VER  P2 NOR  P3 LEC`
- text: track state (green, yellow with marshal sector, virtual safety car, safety car, red flag, finished) and lap
- notification colour changes with the track state

v0.2.0 posts a native Android 16 Live Update: `Notification.ProgressStyle` with a lap progress bar (current lap / race total laps),
a status-bar chip (flag or lap), and the promotion request (`android.requestPromotedOngoing`, permission `POST_PROMOTED_NOTIFICATIONS`).
It does not use `setColorized` or custom views, which disqualify a Live Update, so the notification is not fully colour-filled; the flag colour is the accent and the progress segment colour.
Below Android 16 it falls back to a normal ongoing notification with a plain progress bar.
Intended route: native Live Update -> LiveBridge (https://github.com/appsfolder/livebridge) -> Samsung Now Bar. Turn this app on inside LiveBridge and leave its per-app colour unset. LiveBridge reads the standard title, text and progress extras (EXTRA_PROGRESS / EXTRA_PROGRESS_MAX), which this app sets alongside the ProgressStyle.
Diagnostic only: the Live Update can also be tried without LiveBridge; on One UI 8 some reports say Developer options > "Live notifications for all apps" is needed (unverified).
Whether the Now Bar actually picks it up on a Galaxy S22 / One UI 8 is NOT verified yet.

Lap progress meaning: current lap = the highest lap start seen so far, from the free OpenF1 `laps` endpoint (lap start timestamps, any driver) combined with race-control lap numbers. It has no within-lap fraction, so the bar moves one lap at a time. If the `laps` request fails, it falls back to race-control lap numbers only, which can stall between messages. The total comes from the free OpenF1 `session_result` (winner's laps); if missing, only "Lap N" text is shown and there is no bar.

Status: v0.2.0 test build. Replay logic is tested on the JVM against saved real OpenF1 data (Brazil, Australia, Monaco, USA 2024; see test/data).

No live data and no paid OpenF1 tier is used. OpenF1 is unofficial and not affiliated with Formula 1.

## Layout
- `src/dev/instinct/f1nowbar/ReplayEngine.java` timeline and track-state logic (pure Java)
- `OpenF1.java` loads drivers, race control and position data
- `Demo.java` offline scripted sequence for colour tests
- `ReplayService.java` foreground service that posts the notification
- `MainActivity.java` race picker, speed, start/stop, manual flag buttons
- `test/ReplayTest.java` JVM replay test (needs `org.json` jar on the classpath)
- `build.sh` builds a signed test APK with the Android SDK command line tools (aapt2, javac, d8, apksigner)

Note: "sector" in yellow-flag text means a track marshal sector as reported by race control, not one of the three timing sectors.
The signing key (`test.keystore`) is created locally by build.sh and is not committed. Keep it to update an installed copy without uninstalling.

## Test
`javac -cp json.jar:out/cls -d out/jv test/ReplayTest.java && java -cp json.jar:out/cls:out/jv ReplayTest test/data 5`
(json.jar: org.json:json:20240303)
