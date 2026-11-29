package dev.instinct.f1nowbar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Human-readable (0.2.2) diagnostic dump of THIS app's own notification state.
 *
 * Purpose: replace source inference about "the text chip is not showing" with on-device facts.
 * The user opens the app, taps "Dump my notification" and screenshots the result. The dump answers:
 *  - is Live Update promotion allowed for this app (canPostPromotedNotifications, API 36+)?
 *  - did the system actually promote our notification (FLAG_PROMOTED_ONGOING)?
 *  - is our notification promotable at all (hasPromotableCharacteristics, API 36+)?
 *  - does it carry native progress (the input to LiveBridge's mirror gate from commit 21d5475)?
 *  - are the short-critical-text chip and the Samsung chipExpandedText extra present?
 *  - which notifications of this app are active right now?
 *
 * Privacy and scope rules (do not relax):
 *  - reads ONLY this app's own notifications: the Notification objects we posted ourselves
 *    and NotificationManager.getActiveNotifications(),
 *    which by contract returns only the calling app's notifications. No NotificationListenerService,
 *    no access to LiveBridge or any other app's notifications or state.
 *  - the report is shown locally and copied to the clipboard locally by the caller; this class
 *    never transmits anything (no network, no IPC, no logging of the report).
 *  - no secrets, accounts or device identifiers: only the public Android version and API level.
 *
 * Runs on API 26-36. API 36-only members (canPostPromotedNotifications, hasPromotableCharacteristics,
 * FLAG_PROMOTED_ONGOING) are guarded by SDK_INT and report an honest "n/a" below 36.
 * Verified against AOSP android16-release: FLAG_PROMOTED_ONGOING=0x00040000 (Notification.java:789),
 * EXTRA_SHORT_CRITICAL_TEXT (Notification.java:1359), hasPromotableCharacteristics() (Notification.java:3297),
 * canPostPromotedNotifications() (NotificationManager.java:1148), getActiveNotifications() returns
 * only the calling app's notifications (NotificationManager.java:3258-3278).
 */
public final class NotificationDump {
    private NotificationDump() {}

    /**
     * FROZEN interface (PLAN-0.2.2): describe one posted notification plus this app's promotion
     * environment. Either argument may be null; the report says so instead of failing.
     * @param n   the notification to describe, normally null, in which case the active list is used
     * @param nm  system NotificationManager for environment and active-list sections
     */
    public static String describe(Notification n, NotificationManager nm) {
        StringBuilder sb = new StringBuilder(2048);
        header(sb);
        environment(sb, nm);
        activeSummary(sb, nm);
        sb.append('\n');
        if (n == null) {
            line(sb, "notification", "(none captured - start a replay or a manual flag test, then dump again; "
                    + "if the service was killed, the active-list section above is the fallback evidence)");
        } else {
            notification(sb, n);
        }
        sb.append("\nEnd of dump. Screenshot or copy this text to share it.\n");
        return sb.toString();
    }

    /**
     * Fallback when no captured Notification object exists (service killed but notification may
     * still be up): full detail for every active notification posted by THIS app.
     */
    public static String describeActive(NotificationManager nm) {
        StringBuilder sb = new StringBuilder(2048);
        header(sb);
        environment(sb, nm);
        if (nm == null) {
            line(sb, "active notifications", "unavailable (no NotificationManager)");
            return sb.toString();
        }
        StatusBarNotification[] actives;
        try {
            actives = nm.getActiveNotifications();
        } catch (RuntimeException e) {
            line(sb, "active notifications", "error: " + err(e));
            return sb.toString();
        }
        if (actives == null || actives.length == 0) {
            line(sb, "active notifications", "none posted by this app right now");
            return sb.toString();
        }
        for (StatusBarNotification s : actives) {
            sb.append("\n--- active #").append(s.getId());
            if (s.getTag() != null) sb.append(" tag=").append(s.getTag());
            sb.append(" ---\n");
            notification(sb, s.getNotification());
        }
        sb.append("\nEnd of dump. Screenshot or copy this text to share it.\n");
        return sb.toString();
    }

    // ---------------------------------------------------------------- sections

    private static void header(StringBuilder sb) {
        sb.append("F1 Now Bar notification dump\n");
        sb.append("time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(new Date())).append('\n');
        sb.append("device: Android ").append(Build.VERSION.RELEASE)
          .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n\n");
    }

    private static void environment(StringBuilder sb, NotificationManager nm) {
        sb.append("== Promotion environment ==\n");
        if (nm == null) {
            line(sb, "NotificationManager", "unavailable (null)");
            return;
        }
        try {
            line(sb, "areNotificationsEnabled()", String.valueOf(nm.areNotificationsEnabled()));
        } catch (RuntimeException e) {
            line(sb, "areNotificationsEnabled()", "error: " + err(e));
        }
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                line(sb, "canPostPromotedNotifications()",
                        String.valueOf(nm.canPostPromotedNotifications()) + allowedNote(nm));
            } catch (RuntimeException | NoSuchMethodError e) {
                line(sb, "canPostPromotedNotifications()", "error: " + err(e));
            }
        } else {
            line(sb, "canPostPromotedNotifications()",
                    "n/a (needs Android 16 / API 36; this device is API " + Build.VERSION.SDK_INT
                            + ", so no native Live Update promotion is possible)");
        }
        try {
            NotificationChannel ch = nm.getNotificationChannel(ReplayService.CHANNEL);
            if (ch == null) {
                line(sb, "channel " + ReplayService.CHANNEL, "(not created yet - nothing posted this session)");
            } else {
                line(sb, "channel " + ReplayService.CHANNEL,
                        "importance=" + importance(ch.getImportance())
                                + (ch.getImportance() == NotificationManager.IMPORTANCE_NONE ? " (BLOCKED)" : "")
                                + ", badge=" + ch.canShowBadge()
                                + ", bypassDnd=" + ch.canBypassDnd());
            }
        } catch (RuntimeException e) {
            line(sb, "channel " + ReplayService.CHANNEL, "error: " + err(e));
        }
    }

    private static String allowedNote(NotificationManager nm) {
        try {
            return nm.canPostPromotedNotifications() ? ""
                    : " (Live Update promotion is OFF for this app; enable it in notification settings)";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static void activeSummary(StringBuilder sb, NotificationManager nm) {
        if (nm == null) return;
        try {
            // getActiveNotifications() returns only notifications posted by THIS app (no listener
            // permission involved), so this never touches another app's data.
            StatusBarNotification[] a = nm.getActiveNotifications();
            line(sb, "active notifications posted by this app", String.valueOf(a == null ? 0 : a.length));
            if (a != null) {
                SimpleDateFormat t = new SimpleDateFormat("HH:mm:ss", Locale.US);
                for (StatusBarNotification s : a) {
                    Notification n = s.getNotification();
                    sb.append("  #").append(s.getId());
                    if (s.getTag() != null) sb.append(" tag=").append(s.getTag());
                    sb.append(" ongoing=").append(n != null && (n.flags & Notification.FLAG_ONGOING_EVENT) != 0)
                      .append(" clearable=").append(s.isClearable())
                      .append(" posted=").append(t.format(new Date(s.getPostTime())))
                      .append('\n');
                }
            }
        } catch (RuntimeException e) {
            line(sb, "active notifications", "error: " + err(e));
        }
    }

    private static void notification(StringBuilder sb, Notification n) {
        sb.append("== Posted notification ==\n");

        // Promotion state: the two device facts the "text not showing" report needs.
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                line(sb, "hasPromotableCharacteristics()", String.valueOf(n.hasPromotableCharacteristics()));
            } catch (RuntimeException | NoSuchMethodError e) {
                line(sb, "hasPromotableCharacteristics()", "error: " + err(e));
            }
        } else {
            line(sb, "hasPromotableCharacteristics()", "n/a (needs Android 16 / API 36)");
        }
        line(sb, "flags", flags(n.flags));

        line(sb, "category", trim(n.category));
        line(sb, "priority", priority(n.priority));
        line(sb, "visibility", visibility(n.visibility));
        line(sb, "color", String.format(Locale.US, "#%08x", n.color));
        line(sb, "colorized (extra)", String.valueOf(n.extras.getBoolean(Notification.EXTRA_COLORIZED, false))
                + " (colorized notifications are not promotable, this app never sets it)");
        line(sb, "channelId", trim(n.getChannelId()));
        line(sb, "when", String.valueOf(n.when));
        line(sb, "actions", String.valueOf(n.actions == null ? 0 : n.actions.length));

        Bundle x = n.extras;

        // Chip text sources.
        String sct = null;
        if (Build.VERSION.SDK_INT >= 36) {
            try { sct = n.getShortCriticalText(); } catch (RuntimeException | NoSuchMethodError e) { sct = null; }
        }
        line(sb, "shortCriticalText (native chip)", Build.VERSION.SDK_INT < 36 ? "n/a (API 36+)"
                : sct == null ? "(unset)" : quote(sct));
        boolean requested = x.getBoolean(LiveUpdateNotifier.EXTRA_REQUEST_PROMOTED_ONGOING, false);
        line(sb, "requestPromotedOngoing extra", String.valueOf(requested)
                + (requested ? "" : " (not requested - only set for ongoing posts on API 36+)"));

        // Native progress: the input to LiveBridge's mirror gate.
        boolean hasProgress = x.containsKey(Notification.EXTRA_PROGRESS);
        if (hasProgress) {
            line(sb, "progress extras", x.getInt(Notification.EXTRA_PROGRESS, -1) + "/"
                    + x.getInt(Notification.EXTRA_PROGRESS_MAX, -1)
                    + (x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) ? " indeterminate" : ""));
        } else {
            line(sb, "progress extras", "none");
        }
        line(sb, "gate model (LiveBridge commit 21d5475, source-only)",
                hasProgress
                        ? "hasNativeProgress=true -> bridge would mirror and force the chip to \"NN%\""
                        : "hasNativeProgress=false -> bridge would NOT mirror: no bridged card, no bridged chip");

        // Style (ProgressStyle in BAR mode on API 36+).
        String tmpl = x.getString(Notification.EXTRA_TEMPLATE);
        line(sb, "template", tmpl == null ? "(unset)" : trim(tmpl));

        // Visible content (this app's own text).
        line(sb, "title", quote(x.getCharSequence(Notification.EXTRA_TITLE)));
        line(sb, "text", quote(x.getCharSequence(Notification.EXTRA_TEXT)));

        // Samsung extras (read by LiveBridge's SamsungNotificationReparser).
        List<String> samsung = new ArrayList<>();
        for (String k : x.keySet()) {
            if (k.startsWith("android.ongoingActivityNoti.")) samsung.add(k);
        }
        Collections.sort(samsung);
        if (samsung.isEmpty()) {
            line(sb, "Samsung ongoingActivityNoti extras", "none (BAR mode sets none; TEXT mode sets chipExpandedText)");
        } else {
            sb.append("Samsung ongoingActivityNoti extras:\n");
            for (String k : samsung) sb.append("  ").append(k).append('=').append(safeValue(x.get(k))).append('\n');
        }

        List<String> keys = new ArrayList<>(x.keySet());
        Collections.sort(keys);
        sb.append("all extras keys: ").append(join(keys)).append('\n');
    }

    // ---------------------------------------------------------------- helpers

    private static String flags(int f) {
        StringBuilder s = new StringBuilder(String.format(Locale.US, "0x%08x", f));
        List<String> names = new ArrayList<>();
        if ((f & Notification.FLAG_ONGOING_EVENT) != 0) names.add("ONGOING_EVENT");
        if ((f & Notification.FLAG_NO_CLEAR) != 0) names.add("NO_CLEAR");
        if ((f & Notification.FLAG_FOREGROUND_SERVICE) != 0) names.add("FOREGROUND_SERVICE");
        if ((f & Notification.FLAG_ONLY_ALERT_ONCE) != 0) names.add("ONLY_ALERT_ONCE");
        if ((f & Notification.FLAG_AUTO_CANCEL) != 0) names.add("AUTO_CANCEL");
        if ((f & Notification.FLAG_LOCAL_ONLY) != 0) names.add("LOCAL_ONLY");
        if ((f & Notification.FLAG_GROUP_SUMMARY) != 0) names.add("GROUP_SUMMARY");
        if ((f & Notification.FLAG_HIGH_PRIORITY) != 0) names.add("HIGH_PRIORITY");
        if ((f & Notification.FLAG_SHOW_LIGHTS) != 0) names.add("SHOW_LIGHTS");
        if ((f & Notification.FLAG_INSISTENT) != 0) names.add("INSISTENT");
        if ((f & Notification.FLAG_BUBBLE) != 0) names.add("BUBBLE");
        if (Build.VERSION.SDK_INT >= 36 && (f & Notification.FLAG_PROMOTED_ONGOING) != 0) {
            names.add("PROMOTED_ONGOING (the system promoted this notification)");
        }
        if (names.isEmpty()) return s.toString();
        return s.append(" [").append(join(names)).append(']').toString();
    }

    private static String importance(int i) {
        switch (i) {
            case NotificationManager.IMPORTANCE_NONE: return "0 (NONE)";
            case NotificationManager.IMPORTANCE_MIN: return "1 (MIN)";
            case NotificationManager.IMPORTANCE_LOW: return "2 (LOW)";
            case NotificationManager.IMPORTANCE_DEFAULT: return "3 (DEFAULT)";
            case NotificationManager.IMPORTANCE_HIGH: return "4 (HIGH)";
            default: return String.valueOf(i);
        }
    }

    private static String priority(int p) {
        switch (p) {
            case Notification.PRIORITY_MIN: return "-2 (MIN)";
            case Notification.PRIORITY_LOW: return "-1 (LOW)";
            case Notification.PRIORITY_DEFAULT: return "0 (DEFAULT)";
            case Notification.PRIORITY_HIGH: return "1 (HIGH)";
            case Notification.PRIORITY_MAX: return "2 (MAX)";
            default: return String.valueOf(p);
        }
    }

    private static String visibility(int v) {
        switch (v) {
            case Notification.VISIBILITY_PUBLIC: return "1 (PUBLIC)";
            case Notification.VISIBILITY_PRIVATE: return "0 (PRIVATE)";
            case Notification.VISIBILITY_SECRET: return "-1 (SECRET)";
            default: return String.valueOf(v);
        }
    }

    private static void line(StringBuilder sb, String key, String value) {
        sb.append(key).append(": ").append(value).append('\n');
    }

    /** Only plain app-authored values are printed; anything else shows just its type. */
    private static String safeValue(Object o) {
        if (o instanceof CharSequence) return quote(o);
        if (o instanceof Integer || o instanceof Boolean || o instanceof Long) return String.valueOf(o);
        return o == null ? "(null)" : "(" + o.getClass().getSimpleName() + ", not printed)";
    }

    private static String quote(Object o) {
        return '"' + trim(o) + '"';
    }

    private static String trim(Object o) {
        if (o == null) return "(null)";
        String s = String.valueOf(o).replace('\n', ' ').replace('\r', ' ');
        return s.length() > 160 ? s.substring(0, 157) + "..." : s;
    }

    private static String join(List<String> items) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) s.append(", ");
            s.append(items.get(i));
        }
        return s.toString();
    }

    private static String err(Throwable e) {
        String m = e.getMessage();
        return e.getClass().getSimpleName() + (m == null ? "" : ": " + m);
    }
}
