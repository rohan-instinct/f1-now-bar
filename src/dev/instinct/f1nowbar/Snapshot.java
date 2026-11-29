package dev.instinct.f1nowbar;

/** What the notification shows at one moment. */
public final class Snapshot {
    public final String[] top3;      // e.g. "VER"
    public final FlagState flag;
    public final String detail;      // e.g. "Sector 7", may be empty
    public final int lap;            // 0 if unknown
    public final boolean demo;       // true for the offline scripted demo, shown in the text

    public Snapshot(String[] top3, FlagState flag, String detail, int lap) { this(top3, flag, detail, lap, false); }

    public Snapshot(String[] top3, FlagState flag, String detail, int lap, boolean demo) {
        this.demo = demo;
        this.top3 = top3;
        this.flag = flag;
        this.detail = detail;
        this.lap = lap;
    }

    public String title() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (i > 0) sb.append("  ");
            sb.append('P').append(i + 1).append(' ').append(i < top3.length ? top3[i] : "---");
        }
        return sb.toString();
    }

    public String text() {
        StringBuilder sb = new StringBuilder(flag.label);
        if (detail != null && !detail.isEmpty()) sb.append(" \u00B7 ").append(detail);
        if (lap > 0) sb.append(" \u00B7 Lap ").append(lap);
        if (demo) sb.append(" \u00B7 DEMO (scripted)");
        return sb.toString();
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Snapshot)) return false;
        Snapshot s = (Snapshot) o;
        return title().equals(s.title()) && text().equals(s.text()) && flag == s.flag;
    }

    @Override public int hashCode() { return title().hashCode() * 31 + text().hashCode(); }
}
