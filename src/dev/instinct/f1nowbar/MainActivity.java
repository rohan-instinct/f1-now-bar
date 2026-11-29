package dev.instinct.f1nowbar;

import android.Manifest;
import android.app.Activity;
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
    private TextView permHint;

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
        add(root, text("Replays a finished race from OpenF1's free historical data as one ongoing notification: top three as the title, flag state and lap as the text, colour set per flag. Turn on this app inside LiveBridge to see it in the Now Bar. Leave LiveBridge's per-app colour unset.", 14));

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
