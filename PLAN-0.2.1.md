# F1 Now Bar 0.2.1 plan (versionCode 4, versionName 0.2.1)

## Why
Phone test of 0.2.0 (user screenshots, 29 Nov 2026): native Live Update -> LiveBridge -> Now Bar works, with a lap bar. The minimised chip shows "NN%". User wants lap/total ("9/69") and SC/VSC in the chip.

## Evidence (LiveBridge source, github.com/Spottq/livebridge commit 21d5475, liveupdate/)
- LiveUpdateNotifier.kt L7444-7456: progress exists only if EXTRA_PROGRESS_MAX > 0 or EXTRA_PROGRESS_INDETERMINATE. ProgressStyle is never read.
- L3949: hasProgress = source progress OR progress override OR Samsung extra progressMax > 0.
- L4171-4189: hasProgress + determinate -> chip = smartShortTextOverride ?: "<percent>%". smartShortTextOverride is set only by the bridge's media route and smart rules (taxi/food/navigation/weather/VPN/device), never from source extras; smart rules are skipped for sources with native progress (L4558).
- SamsungBridgeContentPolicy.kt L89-110: with no progress the chip chain is: otp..., Samsung extra chipExpandedText (via SamsungNotificationReparser), then the notification title.
- setShortCriticalText is never read by the bridge.
- Therefore: bridged bar and custom chip text are mutually exclusive with this build. Do NOT spoof media/delivery/taxi categories. Do NOT modify or install LiveBridge.
Unverified: the user's installed LiveBridge build equals that commit (the "10%" chip fits it).

## Decision (user, 29 Nov 2026 ~8:51 PM IST)
Text chip accepted ("9/69", SC/VSC in those periods), with a switch back to the bar mode.

## Frozen interface (already in this tree, compiles)
- `NowBarMode.java`: enum BAR, TEXT; PREF_FILE="f1nowbar", PREF_KEY="now_bar_mode", DEFAULT=TEXT, fromString(String).
- `ChipText.of(Snapshot)`: YEL / VSC / SC / RED / FIN by flag; green -> "lap/total", "L<lap>" if total unknown, "GREEN" if lap unknown. Do not change the strings.
- `LiveUpdateNotifier.build(Context, String channelId, Snapshot, String note, boolean ongoing, PendingIntent open, PendingIntent stop, NowBarMode mode)`. A 7-arg overload exists and means BAR. Track A implements the mode; Track B calls the 8-arg form.
Each track edits only its own files. Do not rename or reorder the frozen items.

## Tracks (parallel)
### Track A: notifier. Owns `LiveUpdateNotifier.java` only.
1. BAR mode: current 0.2.0 behaviour (setProgress + ProgressStyle), but `setStyledByProgress(true)` (0.2.0 painted the source bar solid full at 9/69). setShortCriticalText(ChipText.of(s)).
2. TEXT mode: NO progress at all on the source: no b.setProgress, no ProgressStyle, and after build() assert the extras have EXTRA_PROGRESS_MAX == 0 and no EXTRA_PROGRESS_INDETERMINATE (remove them if present). Still native Live Update: ongoing, CATEGORY_STATUS, setColor(flag), setShortCriticalText(ChipText.of(s)), promotion extra. Lap and total stay in the text line ("Lap 9/69").
3. Make the bridge chip say ChipText.of(s): set Samsung extra `android.ongoingActivityNoti.chipExpandedText` to it. Read SamsungNotificationReparser.kt L40-100 first (https://github.com/Spottq/livebridge, liveupdate/) and set exactly the keys it needs to accept the payload (style, primary/secondary info if required), nothing else. Fallback constant `TEXT_CHIP_VIA_TITLE`: if the Samsung extras route is judged unsafe, title = chip and top three move to the text line. Default false; document the choice in a comment.
4. No spoofing of categories (no TRANSPORT, no MediaStyle). No RemoteViews, no setColorized.
5. Keep the notification id and channel so TEXT/BAR switches update in place.
Report: what the extras contain per mode (a dump from a unit-style main() is fine), and what is unverified.

### Track B: app UI and wiring. Owns `MainActivity.java`, `ReplayService.java`, `AndroidManifest.xml` only if needed.
1. Two-option control (RadioGroup: "Text chip: 9/69, SC, VSC (no bar in LiveBridge)" / "Progress bar: chip shows NN%"), default from NowBarMode.DEFAULT, persisted in SharedPreferences NowBarMode.PREF_FILE / PREF_KEY as the enum name.
2. ReplayService reads the mode on every notification build (so a switch applies on the next update without restart) and calls the 8-arg build. Changing it while a replay runs must re-post the current snapshot immediately.
3. Wording: native Live Update -> LiveBridge -> Now Bar; say plainly that bar mode shows a percentage chip, that this is a LiveBridge behaviour. No claim of on-device verification.
4. Do not touch OpenF1 or replay timing.

### Track C: tests and docs. Owns `test/ReplayTest.java` (add a new `test/ChipTextTest.java` if cleaner), `README.md`, `PLAN-0.2.1.md` notes.
1. Tests for ChipText.of: every flag, green with and without total, lap beyond total clamps, lap 0.
2. NowBarMode.fromString: null, garbage, both values.
3. README: modes, the LiveBridge precedence, limits (lap = highest lap started, no within-lap fraction, bar absent if total unknown; chip "L9" when total unknown).
4. Keep all existing 100 checks passing; list the new total.

### Merge and release (me)
Merge A+B+C, resolve conflicts, `./build.sh` (versionCode 4 / versionName 0.2.1, same key, keystore never committed), run tests, check APK badging and signer SHA-256 a24affe1..., push to rohan-instinct/f1-now-bar, regular (not pre-release) release v0.2.1 with the APK asset, verify download and hash unauthenticated. Main sends the APK on Slack.

## Not verified until the user tests
Device run, Samsung extras accepted by the bridge, chip text in the minimised bar, any colour behaviour. TEXT mode's chip is an inference from source.

## Track C notes
Added test/ChipTextTest.java (34 checks) and README section "v0.2.1: Now Bar mode". ReplayTest unchanged: 100 checks still pass (101 PASS lines in its output including a summary-style line, 0 FAIL).
