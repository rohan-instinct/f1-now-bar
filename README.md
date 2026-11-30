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

Status: v0.2.3 test build (new red chequered-flag launcher icon, shared design with the sibling builds; no code changes). 0.2.1's TEXT mode does not reach the Now Bar through LiveBridge (see below); this build says so honestly in the app and adds a local notification dump for real device facts. Replay logic is tested on the JVM against saved real OpenF1 data (Brazil, Australia, Monaco, USA 2024; see test/data).

No live data and no paid OpenF1 tier is used. OpenF1 is unofficial and not affiliated with Formula 1.

## Now Bar mode (TEXT or BAR) and the LiveBridge gate
The app posts a native Live Update either way; the route is native Live Update -> LiveBridge -> Samsung Now Bar. Two modes, chosen in the app, stored in SharedPreferences file `f1nowbar`, key `now_bar_mode` (`TEXT` or `BAR`). Default is TEXT, also when no value is stored (fresh install, upgrade from 0.2.0 or an unreadable value); a stored choice is always kept.

- TEXT (default, chosen by the user; EXPERIMENTAL, see the gate below): the minimised chip is meant to read `9/69` (current lap / race laps), or `YEL`, `VSC`, `SC`, `RED`, `FIN` in those states. The source notification carries no progress data. If the race total is unknown the chip says `L9`; if the lap is unknown it says `GREEN`. A total is never guessed. Lap is capped at the total. The lap/total text is always in the card text even when no chip appears.
- BAR: same as 0.2.0 plus a fix to the source card bar (filled part plus faded remainder). The bridged card has a lap progress bar, and LiveBridge forces the minimised chip to a percentage (`13%`). This is the mode the phone actually showed working in 0.2.0 (bridged card, bar, percent chip).

The gate (why 0.2.1 TEXT showed nothing, source-derived): in the LiveBridge source we read (https://github.com/Spottq/livebridge, commit 21d5475, liveupdate/LiveUpdateNotifier.kt L1679-2113), LiveBridge only mirrors a notification that is media, an OTP, a `N%`-in-text match, a smart-rule app (taxi / food / navigation / weather / VPN / device dictionaries), or carries native progress. Anything else is not mirrored: any existing mirror is cancelled (L2107-2113). This app is none of the first four, so TEXT mode (no progress) produces NO LiveBridge card and NO chip at all, and BAR mode is mirrored but its chip is always `<percent>%` (round of 100 * value / max, L3959-3966; the source's own `setShortCriticalText` is never read, L4179-4181). With this LiveBridge build a custom chip through the bridge is impossible: bridged means a percentage, not bridged means no card. Only a patched LiveBridge could do both; this project does not modify or ship one and no category spoofing (media, delivery, taxi) is used. The gate model lives in `BridgeGateModel.java` and is pinned by `test/BridgeGateModelTest.java`.

Notification dump (0.2.2): the app can show what IT posted - flags, category, promotion state (`canPostPromotedNotifications`, `hasPromotableCharacteristics`, `FLAG_PROMOTED_ONGOING`), progress extras, short critical text, Samsung extras, and this app's active notifications. This is LOCAL ONLY: it reads only this app's own notification data, shows it on screen for the user to copy or screenshot, and sends nothing anywhere. It exists to replace source inference with real device facts.

Limits, stated plainly:
- The gate model is derived from LiveBridge commit 21d5475 source. The LiveBridge build installed on the phone has NOT been confirmed identical to that commit. The `10%` chip seen in 0.2.0 matches it.
- Whether One UI 8 promotes this app's own native Live Update into the Now Bar without LiveBridge is unverified (community reports suggest it may not).
- This build does not fix the TEXT chip; it makes the limitation explicit and adds the dump so the next step uses device evidence.
- Colours on the bridged card are not controlled by this app beyond the accent colour it sets; per-state colour is not promised.
- Lap shown is the highest lap started; there is no within-lap fraction.

## Layout
- `src/dev/instinct/f1nowbar/ReplayEngine.java` timeline and track-state logic (pure Java)
- `OpenF1.java` loads drivers, race control and position data
- `Demo.java` offline scripted sequence for colour tests
- `ReplayService.java` foreground service that posts the notification
- `MainActivity.java` race picker, speed, start/stop, manual flag buttons
- `ChipText.java`, `NowBarMode.java` chip text and mode (pure Java)
- `BridgeGateModel.java` LiveBridge mirror gate and chip precedence, source-derived from commit 21d5475 (pure Java)
- `test/ReplayTest.java` JVM replay test (needs `org.json` jar on the classpath)
- `test/ChipTextTest.java` JVM test for ChipText and NowBarMode (34 checks, no jar needed)
- `test/BridgeGateModelTest.java` JVM test for the gate model (14 checks, no jar needed)
- `build.sh` builds a signed test APK with the Android SDK command line tools (aapt2, javac, d8, apksigner)

Note: "sector" in yellow-flag text means a track marshal sector as reported by race control, not one of the three timing sectors.
The signing key (`test.keystore`) is created locally by build.sh and is not committed. Keep it to update an installed copy without uninstalling.

## Test
`javac -cp json.jar:out/cls -d out/jv test/ReplayTest.java && java -cp json.jar:out/cls:out/jv ReplayTest test/data 5`
(json.jar: org.json:json:20240303)

ChipText, NowBarMode and the gate model (needs only the pure classes):
`javac -d out/pure src/dev/instinct/f1nowbar/{ChipText,Snapshot,FlagState,NowBarMode,BridgeGateModel}.java && javac -cp out/pure -d out/pure test/ChipTextTest.java test/BridgeGateModelTest.java && java -cp out/pure ChipTextTest && java -cp out/pure BridgeGateModelTest`
Expected last lines: `34 checks, 0 failed` and `14 checks, 0 failed` (148 JVM checks in total with ReplayTest's 100).
