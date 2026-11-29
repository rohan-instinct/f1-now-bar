package dev.instinct.f1nowbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Pure-Java timeline. Feed it events, then call advanceTo(timeMs) in increasing order. */
public final class ReplayEngine {
    private static final class Ev {
        final long t;
        final int kind; // 0 = position, 1 = race control
        final String driver;   // position
        final int position;    // position
        final String category, flag, scope, message; // race control
        final int lap;
        final int seq;
        Ev(long t, int kind, String driver, int position, String category, String flag,
           String scope, String message, int lap, int seq) {
            this.t = t; this.kind = kind; this.driver = driver; this.position = position;
            this.category = category; this.flag = flag; this.scope = scope; this.message = message;
            this.lap = lap; this.seq = seq;
        }
    }

    private final List<Ev> events = new ArrayList<>();
    private boolean sorted = false;
    private int cursor = 0;
    private int seq = 0;

    // live state
    private final Map<String, Integer> pos = new HashMap<>();
    private final TreeSet<String> yellowSectors = new TreeSet<>();
    private String base = "GREEN"; // GREEN, VSC, SC, RED, CHEQ
    private boolean vscEnding = false;
    private int lap = 0;
    private long first = Long.MAX_VALUE, last = Long.MIN_VALUE, startAt = -1;

    public void addPosition(long t, String driverCode, int position) {
        events.add(new Ev(t, 0, driverCode, position, null, null, null, null, 0, seq++));
        touch(t);
    }

    public void addRaceControl(long t, int lapNo, String category, String flag, String scope, String message) {
        events.add(new Ev(t, 1, null, 0, category, flag, scope, message == null ? "" : message, lapNo, seq++));
        touch(t);
        if (message != null && message.contains("SESSION STARTED") && startAt < 0) startAt = t;
    }

    private void touch(long t) {
        if (t < first) first = t;
        if (t > last) last = t;
        sorted = false;
    }

    /** Time the replay should begin: just before the first race-start status, else the first event. */
    public long startTime() {
        return startAt >= 0 ? Math.max(first, startAt - 60_000) : first;
    }

    public long endTime() { return last; }

    public void reset() {
        cursor = 0; pos.clear(); yellowSectors.clear(); base = "GREEN"; vscEnding = false; lap = 0;
    }

    private void sortIfNeeded() {
        if (sorted) return;
        Collections.sort(events, new Comparator<Ev>() {
            @Override public int compare(Ev a, Ev b) {
                if (a.t != b.t) return a.t < b.t ? -1 : 1;
                return Integer.compare(a.seq, b.seq);
            }
        });
        sorted = true;
    }

    public void advanceTo(long timeMs) {
        sortIfNeeded();
        while (cursor < events.size() && events.get(cursor).t <= timeMs) {
            apply(events.get(cursor++));
        }
    }

    // Short flags (a yellow can last a few seconds) would be skipped at high replay speed,
    // so the most severe state seen since the last clearPeak() is kept on screen.
    private Snapshot peak;

    public void clearPeak() { peak = null; }

    private void apply(Ev e) {
        applyInner(e);
        if (e.kind == 1) {
            Snapshot cur = current();
            if (peak == null || (cur.flag != FlagState.CHEQUERED && cur.flag.ordinal() > peak.flag.ordinal())) {
                peak = new Snapshot(cur.top3, cur.flag, cur.detail, cur.lap);
            }
        }
    }

    private void applyInner(Ev e) {
        if (e.kind == 0) {
            pos.put(e.driver, e.position);
            return;
        }
        if (e.lap > lap) lap = e.lap;
        String msg = e.message.toUpperCase();
        String cat = e.category == null ? "" : e.category;
        String flag = e.flag == null ? "" : e.flag;
        String scope = e.scope == null ? "" : e.scope;
        if (cat.equals("SafetyCar")) {
            if (msg.contains("VIRTUAL SAFETY CAR DEPLOYED")) { base = "VSC"; vscEnding = false; }
            else if (msg.contains("VIRTUAL SAFETY CAR ENDING")) { vscEnding = true; }
            else if (msg.contains("SAFETY CAR DEPLOYED")) { base = "SC"; }
            else if (msg.contains("SAFETY CAR IN THIS LAP")) { /* still SC until green */ }
            return;
        }
        if (cat.equals("Flag")) {
            if (flag.equals("RED")) { base = "RED"; yellowSectors.clear(); }
            else if (flag.equals("CHEQUERED")) { base = "CHEQ"; }
            else if (flag.equals("GREEN") && scope.equals("Track")) {
                // pit exit open green lights are also GREEN/Track; only clears a stop state
                if (!base.equals("CHEQ")) { base = "GREEN"; vscEnding = false; }
            }
            else if (flag.equals("CLEAR")) {
                if (scope.equals("Track")) {
                    if (!base.equals("CHEQ")) { base = "GREEN"; vscEnding = false; }
                    yellowSectors.clear();
                } else if (scope.equals("Sector")) {
                    yellowSectors.remove(sectorOf(e));
                }
            }
            else if (flag.equals("YELLOW") || flag.equals("DOUBLE YELLOW")) {
                if (scope.equals("Track")) { /* whole-track yellow treated as sector set marker */ yellowSectors.add("track"); }
                else if (scope.equals("Sector")) yellowSectors.add(sectorOf(e));
            }
        }
    }

    private static String sectorOf(Ev e) {
        // "DOUBLE YELLOW IN TRACK SECTOR 7" / "CLEAR IN TRACK SECTOR 7"
        String m = e.message.toUpperCase();
        int i = m.lastIndexOf("SECTOR ");
        return i >= 0 ? m.substring(i + 7).trim() : "?";
    }

    public Snapshot snapshot() {
        Snapshot cur = current();
        if (peak != null && cur.flag != FlagState.CHEQUERED && peak.flag.ordinal() > cur.flag.ordinal()) {
            return new Snapshot(cur.top3, peak.flag, peak.detail, cur.lap);
        }
        return cur;
    }

    private Snapshot current() {
        String[] top;
        List<Map.Entry<String, Integer>> list = new ArrayList<>(pos.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return Integer.compare(a.getValue(), b.getValue());
            }
        });
        top = new String[]{"---", "---", "---"};
        for (Map.Entry<String, Integer> en : list) {
            int p = en.getValue();
            if (p >= 1 && p <= 3) top[p - 1] = en.getKey();
        }
        FlagState f; String detail = "";
        switch (base) {
            case "RED": f = FlagState.RED; break;
            case "SC": f = FlagState.SC; break;
            case "VSC": f = FlagState.VSC; detail = vscEnding ? "ending" : ""; break;
            case "CHEQ": f = FlagState.CHEQUERED; break;
            default:
                if (!yellowSectors.isEmpty()) {
                    f = FlagState.YELLOW;
                    if (yellowSectors.size() == 1) {
                        String s = yellowSectors.first();
                        detail = s.equals("track") ? "" : "Sector " + s;
                    } else detail = yellowSectors.size() + " sectors";
                } else f = FlagState.GREEN;
        }
        return new Snapshot(top, f, detail, lap);
    }
}
