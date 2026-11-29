# F1 Now Bar replay test

Small Android app (Java, no Gradle) that replays a finished Formula 1 race from the free OpenF1 historical API
and keeps one ongoing notification up to date:

- title: top three, e.g. `P1 VER  P2 NOR  P3 LEC`
- text: track state (green, yellow with marshal sector, virtual safety car, safety car, red flag, finished) and lap
- notification colour changes with the track state

Samsung's Now Bar is fed by [LiveBridge](https://github.com/appsfolder/livebridge). Turn this app on inside
LiveBridge and leave LiveBridge's per-app colour unset so the colour is copied from the notification.

Status: v0.1.1 test build. Replay logic is tested on the JVM against saved real OpenF1 data (Brazil, Australia, Monaco, USA 2024; see test/data).
How the notification looks in the Now Bar on a Galaxy S22 is not yet verified on a device.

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
