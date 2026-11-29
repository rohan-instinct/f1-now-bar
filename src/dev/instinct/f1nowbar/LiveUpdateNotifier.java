package dev.instinct.f1nowbar;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;

/**
 * Builds the status notification.
 * API 36+: Notification.ProgressStyle Live Update (lap progress bar, status chip, promotion request).
 * Below 36: ordinary ongoing notification with a plain progress bar.
 * Never uses setColorized or RemoteViews (both disqualify a Live Update).
 */
final class LiveUpdateNotifier {
    private LiveUpdateNotifier() {}

    /** Key of Notification.EXTRA_REQUEST_PROMOTED_ONGOING; set via extras so it works on base 36 and 36.1. */
    static final String EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing";

    static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing,
                              PendingIntent open, PendingIntent stop) {
        String text = s.text();
        if (note != null && !note.isEmpty()) text = text + " \u00B7 " + note;
        Notification.Builder b = new Notification.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_f1)
                .setContentTitle(s.title())
                .setContentText(text)
                .setColor(s.flag.color)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(open);
        if (ongoing && stop != null) b.addAction(new Notification.Action.Builder(null, "Stop", stop).build());
        boolean haveTotal = s.totalLaps > 0 && s.lap > 0;
        // Standard progress extras on every API level: LiveBridge reads EXTRA_PROGRESS / EXTRA_PROGRESS_MAX from the source notification.
        if (haveTotal) b.setProgress(s.totalLaps, Math.min(s.lap, s.totalLaps), false);
        if (Build.VERSION.SDK_INT >= 36) Api36.apply(b, s, ongoing, haveTotal);
        return b.build();
    }

    /** Short chip text (under 7 chars shows in full). */
    static String chip(Snapshot s) {
        switch (s.flag) {
            case YELLOW: return "YEL";
            case VSC: return "VSC";
            case SC: return "SC";
            case RED: return "RED";
            case CHEQUERED: return "FIN";
            default: return s.lap > 0 ? "L" + s.lap : "GREEN";
        }
    }

    private static final class Api36 {
        static void apply(Notification.Builder b, Snapshot s, boolean ongoing, boolean haveTotal) {
            b.setShortCriticalText(chip(s));
            if (ongoing) b.getExtras().putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true);
            if (!haveTotal) return;   // unknown total: no bar, lap shown as text only
            int max = s.totalLaps;
            int lap = Math.max(0, Math.min(s.lap, max));
            Notification.ProgressStyle ps = new Notification.ProgressStyle()
                    .setStyledByProgress(false)
                    .setProgress(lap)
                    .addProgressSegment(new Notification.ProgressStyle.Segment(max).setColor(s.flag.color));
            b.setStyle(ps);
        }
    }
}
