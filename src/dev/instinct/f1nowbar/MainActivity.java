package dev.instinct.f1nowbar;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String[] RACE_NAMES = {
            "Offline demo (about 2.5 min at 1x, no internet)",
            "Brazil 2024 (VSC, safety car, red flag)",
            "Australia 2024 (yellows, VSC, safety car)",
            "Monaco 2024 (red flag, yellows)",
            "USA 2024 (yellows, safety car)"};
    private static final String[] RACE_SRC = {"demo", "race:9636", "race:9488", "race:9523", "race:9617"};
    private static final String[] SPEED_NAMES = {"1x", "10x", "30x", "60x", "120x"};
    private static final double[] SPEEDS = {1, 10, 30, 60, 120};
    private static final int REQ_NOTIFICATIONS = 1;

    private Spinner race, speed;
    private TextView permHint, liveHint;

    private void openPromotionSettings() {
        Intent i = new Intent(Build.VERSION.SDK_INT >= 36 ? Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS
                : Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        try { startActivity(i); }
        catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void refreshLiveHint() {
        if (Build.VERSION.SDK_INT < 36) {
            liveHint.setText("This Android version is below 16: Live Updates are not available, so you get an ordinary ongoing notification with a progress bar.");
        } else if (getSystemService(NotificationManager.class).canPostPromotedNotifications()) {
            liveHint.setText("Live Updates are allowed for this app. Tap to review the setting.");
        } else {
            liveHint.setText("Live Updates are OFF for this app. Tap here and allow Live updates, otherwise it stays a normal notification.");
        }
    }

    private boolean notificationsGranted() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        add(root, text("F1 Now Bar replay test", 22));
        add(root, text("Replays a finished race from OpenF1's free historical data as an Android Live Update: top three as the title, flag and lap as the text, a lap progress bar with markers where yellow, safety car or red periods began, and a status chip. On Android 16 / One UI 8 it should appear in the Now Bar if Live Updates are allowed for this app (see below). Below Android 16 it is an ordinary ongoing notification with a plain progress bar.", 14));

        liveHint = text("", 14);
        liveHint.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPromotionSettings(); }
        });
        add(root, liveHint);
        add(root, text("Route: this app posts a native Android Live Update, and LiveBridge converts it for the Now Bar. Turn this app on in LiveBridge and leave its per-app colour unset. Diagnostic only, if you want to see the native Live Update without LiveBridge: on One UI 8 some people report Developer options > \"Live notifications for all apps\" is needed (not verified on every model). Not verified on a device by the builder.", 13));
        Button dev = button("Open Developer options");
        dev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }
        });
        add(root, dev);

        permHint = text("Notifications are off, so the status card cannot appear. Tap here to allow them.", 14);
        permHint.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
                } else {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    startActivity(i);
                }
            }
        });
        add(root, permHint);

        add(root, text("Race", 16));
        race = new Spinner(this);
        race.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, RACE_NAMES));
        add(root, race);
        add(root, text("Replay speed", 16));
        speed = new Spinner(this);
        speed.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, SPEED_NAMES));
        speed.setSelection(2);
        add(root, speed);

        Button start = button("Start replay");
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!notificationsGranted() && Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
                    return;
                }
                Intent i = new Intent(MainActivity.this, ReplayService.class).setAction(ReplayService.ACTION_START)
                        .putExtra(ReplayService.EXTRA_SOURCE, RACE_SRC[race.getSelectedItemPosition()])
                        .putExtra(ReplayService.EXTRA_SPEED, SPEEDS[speed.getSelectedItemPosition()]);
                startForegroundService(i);
            }
        });
        add(root, start);
        Button stop = button("Stop and remove notification");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startService(new Intent(MainActivity.this, ReplayService.class).setAction(ReplayService.ACTION_STOP));
            }
        });
        add(root, stop);

        add(root, text("Manual colour test (works without internet)", 16));
        for (final FlagState f : FlagState.values()) {
            Button fb = button(f.label);
            fb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { force(f.name()); }
            });
            add(root, fb);
        }
        Button clear = button("Back to replay / clear manual flag");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { force(""); }
        });
        add(root, clear);
        add(root, text("Data: OpenF1 (unofficial, free historical tier). Not affiliated with Formula 1.", 12));

        if (!notificationsGranted() && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        permHint.setVisibility(notificationsGranted() ? View.GONE : View.VISIBLE);
        refreshLiveHint();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        permHint.setVisibility(notificationsGranted() ? View.GONE : View.VISIBLE);
    }

    private void force(String flag) {
        startForegroundService(new Intent(this, ReplayService.class).setAction(ReplayService.ACTION_FORCE)
                .putExtra(ReplayService.EXTRA_FLAG, flag));
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, sp > 15 ? 24 : 8, 0, 8);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private void add(LinearLayout l, View v) { l.addView(v); }
}
