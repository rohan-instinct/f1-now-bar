# F1 Now Bar 0.2.0 plan: real Live Update + lap progress bar

## Diagnosis (why 0.1.1 did not reach the Now Bar)
- 0.1.1 posts an ordinary foreground-service notification and calls setColorized(true). Android's Live Update rules
  (https://developer.android.com/develop/ui/views/notifications/live-update) forbid setColorized(true), and require:
  ongoing, a contentTitle, no custom RemoteViews, non-MIN channel, permission android.permission.POST_PROMOTED_NOTIFICATIONS,
  and the promotion request (extra "android.requestPromotedOngoing" = true; Notification.Builder.setRequestPromotedOngoing is API 36.1).
  Style should be Notification.ProgressStyle (API 36) for a progress bar.
- Samsung One UI 8 routes Android 16 Live Updates to the Now Bar. Reports say third-party Now Bar is OFF by default on One UI 8 and needs
  Developer options > "Live notifications for all apps" (https://github.com/nsh07/Tomato/issues/77, Android Authority 2025-07-03).
- Working reference with the same stack on One UI 8: Tomato (github.com/nsh07/Tomato, TimerService.kt): ProgressStyle with segments,
  setShortCriticalText, setWhen, setRequestPromotedOngoing(true), POST_PROMOTED_NOTIFICATIONS, specialUse FGS.
- LiveBridge is no longer the route. 0.2.0 does not depend on it.
- Not provable here: no device/emulator. The user's phone (S22, One UI 8) is the only runtime test.

## Design
- compile against android-36.1 jar (installed in ~/sdk), targetSdk 36, minSdk 26. Guard every API 36 call with Build.VERSION.SDK_INT >= 36
  and set the promotion request through the extras key so it works on base 36 as well as 36.1 (builder.getExtras().putBoolean("android.requestPromotedOngoing", true)).
- Notification = Notification.ProgressStyle: progress = current lap, max = total laps, one segment per flag-coloured stretch is NOT needed;
  v0.2: single segment in the current flag colour (green/yellow/red/SC orange/VSC) + points marking laps where a yellow/SC/VSC/red happened.
- Title: "P1 VER  P2 NOR  P3 LEC". Text: flag label, detail, "Lap 23/66", DEMO label if demo. Chip: setShortCriticalText(short flag word, e.g. "SC", "YEL", "RED", "L23").
- NO setColorized, NO RemoteViews. Fallback below API 36: normal notification with setProgress(max, lap) bar.
- Lap progress when total laps unknown: indeterminate off, show "Lap N" text only, and say so.

## Parallel tracks (disjoint files, interface frozen below)
Interface contract (frozen):
  Snapshot gains `public final int totalLaps;` (0 = unknown) and `public final int[][] markers;` ({lapNumber, FlagState.ordinal()} for each flag period that started so far, in order; empty array if none).
  New 7-arg ctor: Snapshot(String[] top3, FlagState flag, String detail, int lap, boolean demo, int totalLaps, int[][] markers). Old ctors stay, totalLaps=0, markers=new int[0][].
  New class `LiveUpdateNotifier` with `static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing, PendingIntent open, PendingIntent stop)`.
  Track A owns: build.sh, AndroidManifest.xml, README, test run, signing, push.
  Track B (Android notification worker) owns: LiveUpdateNotifier.java (new), ReplayService.java, MainActivity.java (permission/settings hints: promoted-notification permission via Settings.ACTION_MANAGE_APP_PROMOTED_NOTIFICATIONS, and a "Live notifications for all apps" Samsung developer-option hint), res/ drawables.
  Track C (data worker) owns: Snapshot.java, ReplayEngine.java, OpenF1.java, Demo.java, test/ReplayTest.java, test/data fixtures: totalLaps from OpenF1 (free historical endpoints only), markers, demo totalLaps=10, tests for lap/total/markers on the 4 saved races.
Merge: Track A applies B and C patches, builds, runs tests, signs with the existing key, then pushes.

## Acceptance
- ReplayTest passes incl. new lap/total/markers asserts. APK builds with android-36.1 jar, apksigner verify OK, aapt badging shows targetSdk 36 and POST_PROMOTED_NOTIFICATIONS.
- Static check: notifier output on JVM is not possible; verify via code review that colorized/RemoteViews/MIN importance are absent (grep).
- Honest label: not run on device.
