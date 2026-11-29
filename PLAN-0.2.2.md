# F1 Now Bar 0.2.2 plan (current line; installed LiveBridge route stays)

## Report (user, 30 Nov 2026 1:41 AM IST): "The text is not showing" in 0.2.1 TEXT mode.

## Root cause (from LiveBridge source, github.com/Spottq/livebridge commit 21d5475, liveupdate/LiveUpdateNotifier.kt)
My 0.2.1 plan was wrong about the bridge. I read the chip precedence chain but not the gate in front of it.
- L1600-2115: `when { media -> ..; otp -> ..; textProgressMatch -> ..; smartMatch -> ..; hasNativeProgress -> mirror; else -> cancelMirroredNotification + notMirrored }`.
- A plain ongoing notification with no progress, no smart-rule match, no media, no OTP and no "N%" text is NOT mirrored. The bridge cancels any mirror of it.
- Smart rules and the text-percent detector need `!hasNativeProgress` (L1615, L1647, L4558), and the first only matches taxi/food/navigation/weather/VPN/device apps by dictionary.
- So TEXT mode (no progress) means LiveBridge does nothing: no Now Bar card, no chip from the bridge. Only our own native Live Update remains, and One UI 8 may not promote third-party Live Updates into the Now Bar by itself (community reports, unverified: https://github.com/nsh07/Tomato/issues/77).
- Therefore, with this LiveBridge, a custom chip text is impossible: bridged = progress = "N%" chip; not bridged = no card. Same conclusion for ProgressStyle-only.
Evidence level: source code (decisive for that commit), not a device log. The user's installed build is unproven identical, but the 0.2.0 phone screenshots (bridged card, "10%" chip) match it. A device diagnostic would confirm (see Track 1).

## What the bridge itself writes (this is how a Now Bar card is made)
SamsungLiveUpdateReparser.kt L48-135: the bridge posts its OWN third-party notification with Samsung extras: android.ongoingActivityNoti.style=1, primaryInfo, secondaryInfo, chipExpandedText (chip text), nowbarPrimaryInfo, nowbarSecondaryInfo, chipBgColor, chipIcon, progress, progressMax, plus android.showSmallIcon, and requests Live Update promotion. A third-party app can therefore set the same extras itself. That is the lead for the separate "no LiveBridge needed" release (not in this plan's scope; unverified that SystemUI honours them without extra privileges beyond what LiveBridge has).

## 0.2.2 scope (current repo, rohan-instinct/f1-now-bar, regular release, same key)
1. Decision (30 Nov 2026): do NOT change the default or any stored mode. `NowBarMode.DEFAULT` stays TEXT and a stored value is kept. The UI marks TEXT as experimental: "LiveBridge (inspected source) does not convert a notification without progress, so the Now Bar card may not appear; only the native Live Update remains" and offers BAR as "the mode that showed a bridged card with a bar and a percentage chip on your phone (0.2.0)". The user chooses; no rollback.
2. Honest UI wording: why a text chip cannot come through LiveBridge, with one line saying the lap/total is always in the card text.
3. In-app "Dump my notification" diagnostic: shows the posted notification's flags, category, whether promoted/promotable (`NotificationManager.canPostPromotedNotifications`, `Notification.hasPromotableCharacteristics`, `FLAG_PROMOTED_ONGOING`), progress extras, short critical text, Samsung extras, and the active-notification list for this app. The user can screenshot it. This gives real device evidence for the next step instead of source inference.
4. Do not touch OpenF1 or replay logic. No LiveBridge change, no spoofing.

## Frozen interfaces
- `NowBarMode`: NO change (DEFAULT stays TEXT; PREF_FILE/PREF_KEY unchanged).
- New `NotificationDump.describe(android.app.Notification n, android.app.NotificationManager nm) : String` (Android class, no unit tests; Track B owns). Pure helper `BridgeGateModel.mirrored(boolean hasProgress, boolean smartRuleMatch, boolean textPercent) : boolean` and `BridgeGateModel.chip(boolean hasProgress, int percent, String sourceChip)` in a pure file, pinned to the source lines above.
- `LiveUpdateNotifier.build(...)` signature unchanged (8-arg with NowBarMode).

## Tracks (parallel, single file owners)
- Track A (UI and defaults): `MainActivity.java` only (NowBarMode.java is frozen, untouched); add the "Dump my notification" button and wording. 
- Track B (diagnostics): new `NotificationDump.java` (Android API 26 to 36; guard 36-only calls with SDK_INT).
- Track C (tests/docs): `BridgeGateModel.java` (pure), `test/BridgeGateModelTest.java` pinned to the gate table above, README, this plan's evidence section. Keep the 134 existing checks passing.
- Merge/release (me): same key, versionCode 5, versionName 0.2.2, tests, push, regular release v0.2.2, hash verify; APK goes to the tester.

## Separate (not this plan): standalone release without LiveBridge
Planned separately. Recommended constraints: separate applicationId and a separate release/tag so it never replaces the current app; use the Samsung extras listed above; per-OEM equivalents (HyperOS, ColorOS, OriginOS, Pixel Live Updates) researched separately; label every claim "unverified on device" until the user tests; no private APIs that need privileged permissions.

## Not verified
Whether the phone promotes our native Live Update alone, whether the installed LiveBridge matches commit 21d5475, whether SystemUI honours Samsung extras from our app. Track B's dump gives the first two device facts.
