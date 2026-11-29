package dev.instinct.f1nowbar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class ReplayService extends Service {
    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String ACTION_FORCE = "force";   // manual flag test
    public static final String EXTRA_SOURCE = "source";  // "demo" or "race:<key>"
    public static final String EXTRA_SPEED = "speed";
    public static final String EXTRA_FLAG = "flag";
    static final String CHANNEL = "f1_status";
    static final int ID = 1;
    private static final int REQ_OPEN = 0;
    private static final int REQ_STOP = 1;

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile ReplayEngine engine;
    private volatile int gen = 0;
    private double speed = 30;
    private long simStart, realStart;
    private Snapshot lastPosted;
    private FlagState forced;
    private String status = "";
    private int ticks = 0;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ReplayEngine e = engine;
            if (e == null) return;
            long sim = simStart + (long) ((System.currentTimeMillis() - realStart) * speed);
            e.advanceTo(sim);
            if (++ticks % 3 == 0) e.clearPeak();
            if (sim < e.endTime() + 5000) {
                post(e.snapshot());
                main.postDelayed(this, 1000);
            } else {
                finishReplay(e);
            }
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public void onDestroy() {
        main.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? ACTION_STOP : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            gen++; main.removeCallbacks(tick); engine = null;
            forced = null; status = "";
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_FORCE.equals(a)) {
            String f = intent.getStringExtra(EXTRA_FLAG);
            forced = f == null || f.isEmpty() ? null : FlagState.valueOf(f);
            if (engine == null) {
                if (forced == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
                    return START_NOT_STICKY;
                }
                status = "Manual flag test";
                lastPosted = null;
                // demo=true: this placeholder is synthetic, never a recorded race fact
                startForeground(ID, build(new Snapshot(new String[]{"VER", "NOR", "LEC"}, FlagState.GREEN, "", 0, true), status, true));
                post(new Snapshot(new String[]{"VER", "NOR", "LEC"}, FlagState.GREEN, "", 0, true));
            } else {
                post(engine.snapshot());
            }
            return START_NOT_STICKY;
        }
        // start
        createChannel();
        startForeground(ID, build(new Snapshot(new String[]{"---", "---", "---"}, FlagState.GREEN, "", 0), "Loading...", true));
        final String src = intent.getStringExtra(EXTRA_SOURCE);
        speed = intent.getDoubleExtra(EXTRA_SPEED, 30);
        final int myGen = ++gen;
        main.removeCallbacks(tick);
        engine = null; lastPosted = null;
        forced = null;              // a fresh replay must not inherit a manual test flag
        status = "";
        ticks = 0;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final ReplayEngine e = "demo".equals(src) ? Demo.build()
                            : OpenF1.load(Integer.parseInt(src.substring(5)));
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (myGen != gen) return;
                            simStart = e.startTime();
                            realStart = System.currentTimeMillis();
                            e.reset();
                            engine = e;
                            main.post(tick);
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (myGen != gen) return;
                            status = "Load failed: " + ex.getMessage();
                            post(new Snapshot(new String[]{"---", "---", "---"}, FlagState.RED, "", 0));
                        }
                    });
                }
            }
        }).start();
        return START_NOT_STICKY;
    }

    /** End of replay: leave the result on screen but dismissible, and let the service stop. */
    private void finishReplay(ReplayEngine e) {
        status = "Replay finished";
        forced = null;
        lastPosted = null; // force the final post even if the snapshot is unchanged
        Notification n = build(e.snapshot(), status, false);
        getSystemService(NotificationManager.class).notify(ID, n);
        stopForeground(STOP_FOREGROUND_DETACH);
        stopSelf();
    }

    private void createChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "F1 status", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            nm.createNotificationChannel(c);
        }
    }

    private void post(Snapshot s) {
        if (forced != null) s = new Snapshot(s.top3, forced, "manual test", s.lap, s.demo);
        if (s.equals(lastPosted) && status.isEmpty()) return;
        lastPosted = s;
        getSystemService(NotificationManager.class).notify(ID, build(s, status, true));
    }

    private Notification build(Snapshot s, String note, boolean ongoing) {
        createChannel();
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, REQ_OPEN, open, PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, ReplayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, REQ_STOP, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String text = s.text();
        if (note != null && !note.isEmpty()) text = text + " \u00B7 " + note;
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_f1)
                .setContentTitle(s.title())
                .setContentText(text)
                .setColor(s.flag.color)
                .setColorized(true)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(pi);
        if (ongoing) b.addAction(new Notification.Action.Builder(null, "Stop", stopPi).build());
        return b.build();
    }
}
