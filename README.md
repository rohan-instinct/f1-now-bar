# F1 Now Bar replay test

Small Android app (Java, no Gradle) that replays a finished Formula 1 race from the free OpenF1 historical API
and keeps one ongoing notification up to date:

- title: top three, e.g. `P1 VER  P2 NOR  P3 LEC`
- text: track state (green, yellow with marshal sector, virtual safety car, safety car, red flag, finished) and lap
- notification colour changes with the track state

v0.2.0 posted a native Android 16 Live Update: `Notification.ProgressStyle` with a lap progress bar (current lap / race total laps),
a status-bar chip (flag or lap), and the promotion request (`android.requestPromotedOngoing`, permission `POST_PROMOTED_NOTIFICATIONS`).
It does not use `setColorized` or custom views, which disqualify a Live Update, so the notification is not fully colour-filled; the flag colour is the accent and the progress segment colour.
Below Android 16 it falls back to a normal ongoing notification with a plain progress bar.
Intended route: native Live Update -> LiveBridge (https://github.com/appsfolder/livebridge) -> Samsung Now Bar. Turn this app on inside LiveBridge and leave its per-app colour unset. LiveBridge reads the standard title, text and progress extras (EXTRA_PROGRESS / EXTRA_PROGRESS_MAX), which this app sets alongside the ProgressStyle.
Diagnostic only: the Live Update can also be tried without LiveBridge; on One UI 8 some reports say Developer options > "Live notifications for all apps" is needed (unverified).
Whether the Now Bar actually picks it up on a Galaxy S22 / One UI 8 is NOT verified yet.

Lap progress meaning: current lap = the highest lap start seen so far, from the free OpenF1 `laps` endpoint (lap start timestamps, any driver) combined with race-control lap numbers. It has no within-lap fraction, so the bar moves one lap at a time. If the `laps` request fails, it falls back to race-control lap numbers only, which can stall between messages. The total comes from the free OpenF1 `session_result` (winner's laps); if missing, only "Lap N" text is shown and there is no bar.

Status: v0.2.1 test build (see Now Bar mode above; device behaviour unverified). Replay logic is tested on the JVM against saved real OpenF1 data (Brazil, Australia, Monaco, USA 2024; see test/data).

No live data and no paid OpenF1 tier is used. OpenF1 is unofficial and not affiliated with Formula 1.

## v0.2.1: Now Bar mode (TEXT or BAR)
The app posts a native Live Update either way; the route is native Live Update -> LiveBridge -> Samsung Now Bar. Two modes, chosen in the app, stored in SharedPreferences file `f1nowbar`, key `now_bar_mode` (`TEXT` or `BAR`). Default is TEXT, also when no value is stored (fresh install, upgrade from 0.2.0 or an unreadable value).

- TEXT (default, chosen by the user): the minimised chip is meant to read `9/69` (current lap / race laps), or `YEL`, `VSC`, `SC`, `RED`, `FIN` in those states. The source notification carries no progress data, so LiveBridge shows NO progress bar, and the app's own source card has no bar either (no ProgressStyle in TEXT mode). If the race total is unknown the chip says `L9`; if the lap is unknown it says `GREEN`. A total is never guessed. Lap is capped at the total.
- BAR: same as 0.2.0 plus a fix to the source card bar (filled part plus faded remainder). The bridged card has a lap progress bar, but LiveBridge forces the minimised chip to a percentage (`10%`).

Why it is a switch: in the LiveBridge source we read (https://github.com/Spottq/livebridge, commit 21d5475, liveupdate/LiveUpdateNotifier.kt), any source notification with progress gets a `<percent>%` chip, `setShortCriticalText` is never read, and no setting turns the percentage off. Without progress, the chip falls back to the Samsung extra `android.ongoingActivityNoti.chipExpandedText`, then to the notification title. So a custom chip and a bridged bar cannot both come from this app with that build. Only a patched LiveBridge could do both; this project does not modify or ship one and no category spoofing (media, delivery, taxi) is used.

Limits, stated plainly:
- The LiveBridge build installed on the phone has NOT been confirmed identical to that commit. The `10%` chip seen in 0.2.0 matches it.
- Whether TEXT mode's chip text actually appears in the minimised Now Bar needs a phone test. It is inferred from source, not verified on a device.
- Colours on the bridged card are not controlled by this app beyond the accent colour it sets; per-state colour is not promised.
- Lap shown is the highest lap started; there is no within-lap fraction.

## Layout
- `src/dev/instinct/f1nowbar/ReplayEngine.java` timeline and track-state logic (pure Java)
- `OpenF1.java` loads drivers, race control and position data
- `Demo.java` offline scripted sequence for colour tests
- `ReplayService.java` foreground service that posts the notification
- `MainActivity.java` race picker, speed, start/stop, manual flag buttons
- `ChipText.java`, `NowBarMode.java` chip text and mode (pure Java)
- `test/ReplayTest.java` JVM replay test (needs `org.json` jar on the classpath)
- `test/ChipTextTest.java` JVM test for ChipText and NowBarMode (34 checks, no jar needed)
- `build.sh` builds a signed test APK with the Android SDK command line tools (aapt2, javac, d8, apksigner)

Note: "sector" in yellow-flag text means a track marshal sector as reported by race control, not one of the three timing sectors.
The signing key (`test.keystore`) is created locally by build.sh and is not committed. Keep it to update an installed copy without uninstalling.

## Test
`javac -cp json.jar:out/cls -d out/jv test/ReplayTest.java && java -cp json.jar:out/cls:out/jv ReplayTest test/data 5`
(json.jar: org.json:json:20240303)

ChipText and NowBarMode (needs only the pure classes):
`javac -d out/pure src/dev/instinct/f1nowbar/{ChipText,Snapshot,FlagState,NowBarMode}.java && javac -cp out/pure -d out/pure test/ChipTextTest.java && java -cp out/pure ChipTextTest`
Expected last line: `34 checks, 0 failed`.
