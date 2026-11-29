package dev.instinct.f1nowbar;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;

/**
 * Builds the status notification.
 * API 36+: Live Update (promotion request, status chip; BAR mode adds a ProgressStyle lap bar, TEXT mode has no progress).
 * Below 36: ordinary ongoing notification with a plain progress bar.
 * Never uses setColorized or RemoteViews (both disqualify a Live Update).
 */
final class LiveUpdateNotifier {
    private LiveUpdateNotifier() {}

    /** Key of Notification.EXTRA_REQUEST_PROMOTED_ONGOING; set via extras so it works on base 36 and 36.1. */
    static final String EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing";

    /** Samsung extra read by LiveBridge's SamsungNotificationReparser (liveupdate/, commit 21d5475). Any key with the
     *  "android.ongoingActivityNoti." prefix activates the reparser; chipExpandedText becomes the minimised chip when
     *  the source has no progress. We set only this key: not style, primaryInfo, secondaryInfo or progress keys, so the
     *  bridge keeps our title and text and sees no bar. Unverified on device. */
    static final String EXTRA_SAMSUNG_CHIP_EXPANDED_TEXT = "android.ongoingActivityNoti.chipExpandedText";

    /** If true, TEXT mode also puts the chip text in the title (top three move to the text line) as a fallback for when
     *  the Samsung extra is not honoured. Default false: the Samsung extra route is used and the title stays as in 0.2.0. */
    static final boolean TEXT_CHIP_VIA_TITLE = false;

    /** FROZEN signature (0.2.1). BAR = 0.2.0 behaviour with a corrected bar fill; TEXT = no progress of any kind on the
     *  source, chip text via setShortCriticalText plus the Samsung chipExpandedText extra. Same channel and caller-supplied
     *  notification id, so switching modes updates in place. */
    static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing,
                              PendingIntent open, PendingIntent stop, NowBarMode mode) {
        if (mode == null) mode = NowBarMode.DEFAULT;
        boolean text = mode == NowBarMode.TEXT;
        String chip = ChipText.of(s);
        String body = s.text();
        if (note != null && !note.isEmpty()) body = body + " \u00B7 " + note;
        String title = s.title();
        if (text && TEXT_CHIP_VIA_TITLE) {
            body = title + " \u00B7 " + body;
            title = chip;
        }
        Notification.Builder b = new Notification.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_f1)
                .setContentTitle(title)
                .setContentText(body)
                .setColor(s.flag.color)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(open);
        if (ongoing && stop != null) b.addAction(new Notification.Action.Builder(null, "Stop", stop).build());
        boolean haveTotal = s.totalLaps > 0 && s.lap > 0;
        if (!text && haveTotal) {
            // BAR: standard progress extras (LiveBridge reads EXTRA_PROGRESS / EXTRA_PROGRESS_MAX) on every API level.
            b.setProgress(s.totalLaps, Math.min(s.lap, s.totalLaps), false);
        }
        if (Build.VERSION.SDK_INT >= 36) Api36.apply(b, s, ongoing, haveTotal && !text, chip);
        if (text) b.getExtras().putCharSequence(EXTRA_SAMSUNG_CHIP_EXPANDED_TEXT, chip);
        Notification n = b.build();
        if (text) {
            // Guarantee: no progress extras at all, otherwise LiveBridge forces "NN%" into the chip.
            n.extras.remove(Notification.EXTRA_PROGRESS);
            n.extras.remove(Notification.EXTRA_PROGRESS_MAX);
            n.extras.remove(Notification.EXTRA_PROGRESS_INDETERMINATE);
        }
        return n;
    }

    /** 0.2.0-compatible overload: BAR mode. */
    static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing,
                              PendingIntent open, PendingIntent stop) {
        return build(ctx, channelId, s, note, ongoing, open, stop, NowBarMode.BAR);
    }

    /** Short chip text; same as ChipText.of (kept for callers of 0.2.0). */
    static String chip(Snapshot s) { return ChipText.of(s); }

    private static final class Api36 {
        static void apply(Notification.Builder b, Snapshot s, boolean ongoing, boolean withBar, String chip) {
            b.setShortCriticalText(chip);
            if (ongoing) b.getExtras().putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true);
            if (!withBar) return;   // TEXT mode or unknown total: no ProgressStyle, lap shown as text only
            int max = s.totalLaps;
            int lap = Math.max(0, Math.min(s.lap, max));
            Notification.ProgressStyle ps = new Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgress(lap)
                    .addProgressSegment(new Notification.ProgressStyle.Segment(max).setColor(s.flag.color));
            b.setStyle(ps);
        }
    }
}
