import dev.instinct.f1nowbar.*;
import java.nio.file.*;
import java.time.OffsetDateTime;
import java.util.*;
import org.json.*;

/** usage: java -cp out:json.jar ReplayTest [dataDir] [stepSeconds]. Exits non-zero on any failed check. */
public class ReplayTest {
  static int fails = 0;
  static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
  static String rd(String dir, String p, String k) throws Exception { return new String(Files.readAllBytes(Paths.get(dir, p + k + ".json"))); }
  static long ms(String iso) { return OffsetDateTime.parse(iso).toInstant().toEpochMilli(); }

  /** Replays at the given step and returns the ordered list of distinct flags plus every snapshot. */
  static List<Object[]> run(ReplayEngine e, int step) {
    e.reset(); List<Object[]> out = new ArrayList<>();
    for (long t = e.startTime(); t <= e.endTime() + 1000; t += step * 1000L) {
      e.advanceTo(t); out.add(new Object[]{t, e.snapshot()}); e.clearPeak();
    }
    return out;
  }
  static List<String> flagSeq(List<Object[]> l) {
    List<String> s = new ArrayList<>();
    for (Object[] o : l) { String f = ((Snapshot) o[1]).flag.name(); if (s.isEmpty() || !s.get(s.size() - 1).equals(f)) s.add(f); }
    return s;
  }
  static Snapshot at(List<Object[]> l, long t) { Snapshot r = null; for (Object[] o : l) { if ((Long) o[0] <= t) r = (Snapshot) o[1]; } return r; }

  /** Independent reference: last reported driver per position <= tEnd, straight from the JSON. */
  static String[] refTop3(String dir, String k, long tEnd) throws Exception {
    Map<Integer, String> code = new HashMap<>();
    JSONArray d = new JSONArray(rd(dir, "dr", k));
    for (int i = 0; i < d.length(); i++) code.put(d.getJSONObject(i).getInt("driver_number"), d.getJSONObject(i).getString("name_acronym"));
    JSONArray p = new JSONArray(rd(dir, "pos", k));
    Map<Integer, Long> lastT = new HashMap<>(); Map<Integer, Integer> lastP = new HashMap<>();
    for (int i = 0; i < p.length(); i++) {
      JSONObject o = p.getJSONObject(i); long t = ms(o.getString("date"));
      if (t > tEnd) continue; int n = o.getInt("driver_number");
      if (!lastT.containsKey(n) || t >= lastT.get(n)) { lastT.put(n, t); lastP.put(n, o.getInt("position")); }
    }
    String[] top = {"---", "---", "---"}; long[] bt = new long[3];
    for (int n : lastP.keySet()) { int q = lastP.get(n); if (q >= 1 && q <= 3 && (top[q - 1].equals("---") || lastT.get(n) > bt[q - 1])) { top[q - 1] = code.get(n); bt[q - 1] = lastT.get(n); } }
    return top;
  }

  public static void main(String[] a) throws Exception {
    String dir = a.length > 0 ? a[0] : "test/data"; int step = a.length > 1 ? Integer.parseInt(a[1]) : 1;
    for (String k : new String[]{"9636", "9488", "9523", "9617"}) {
      ReplayEngine e = OpenF1.build(rd(dir, "dr", k), rd(dir, "rc", k), rd(dir, "pos", k));
      List<Object[]> l = run(e, step);
      List<String> seq = flagSeq(l);
      System.out.println("== " + k + " flags: " + seq);
      long fin = e.endTime();
      Snapshot last = (Snapshot) l.get(l.size() - 1)[1];
      check(last.flag == FlagState.CHEQUERED, k + " ends CHEQUERED (precedence at actual end), got " + last.flag);
      check(Arrays.equals(last.top3, refTop3(dir, k, e.endTime())), k + " final top3 " + last.title() + " equals independent reference " + Arrays.toString(refTop3(dir, k, e.endTime())));
      boolean dup = false, hole = false;
      for (Object[] o : l) { Snapshot s = (Snapshot) o[1]; Set<String> u = new HashSet<>(Arrays.asList(s.top3)); if (u.size() < 3) dup = true; if (Arrays.asList(s.top3).contains("---") && (Long) o[0] > e.startTime() + 5000) hole = true; }
      check(!dup, k + " top3 never has duplicates"); check(!hole, k + " top3 has no gaps after start");
      check(!seq.subList(1, seq.size()).contains("CHEQUERED") || seq.get(seq.size() - 1).equals("CHEQUERED"), k + " nothing after chequered");
      // every sampled top3 equals the independent reference at that time (when unambiguous: step 1s means exact)
      int mism = 0; for (int i = 0; i < l.size(); i += 15) { long t = (Long) l.get(i)[0]; if (!Arrays.equals(((Snapshot) l.get(i)[1]).top3, refTop3(dir, k, t))) mism++; }
      check(mism == 0, k + " top3 matches independent reference at every 15th sample (mismatches " + mism + ")");
    }
    // Brazil: pre-race yellows ignored, VSC -> SC -> RED -> restart -> SC -> chequered, red not cleared by TRACK CLEAR before restart
    ReplayEngine br = OpenF1.build(rd(dir, "dr", "9636"), rd(dir, "rc", "9636"), rd(dir, "pos", "9636"));
    List<Object[]> bl = run(br, 1);
    long tz = ms("2024-11-03T15:49:57+00:00");
    check(at(bl, tz - 30000).flag == FlagState.GREEN, "Brazil pre-start sector yellows (15:31-15:36Z) not shown");
    check(at(bl, ms("2024-11-03T16:28:40+00:00")).flag == FlagState.VSC, "Brazil VSC outranks a sector yellow (16:28:40Z)");
    check(at(bl, ms("2024-11-03T16:30:10+00:00")).flag == FlagState.GREEN, "Brazil green after VSC ending + TRACK CLEAR");
    check(at(bl, ms("2024-11-03T16:34:00+00:00")).flag == FlagState.SC, "Brazil SC 16:34Z");
    check(at(bl, ms("2024-11-03T16:50:00+00:00")).flag == FlagState.RED, "Brazil RED during suspension");
    check(at(bl, ms("2024-11-03T17:01:30+00:00")).flag == FlagState.RED, "Brazil still RED after TRACK CLEAR 17:01:15Z until SESSION STARTED 17:02:00Z");
    check(at(bl, ms("2024-11-03T17:03:00+00:00")).flag == FlagState.GREEN, "Brazil green after restart");
    check(at(bl, ms("2024-11-03T17:15:00+00:00")).flag == FlagState.SC, "Brazil second SC 17:15Z");
    check(at(bl, ms("2024-11-03T17:18:30+00:00")).flag == FlagState.SC && at(bl, ms("2024-11-03T17:18:30+00:00")).detail.contains("coming in"), "Brazil SC 'in this lap' still SC, labelled coming in");
    check(at(bl, ms("2024-11-03T17:19:40+00:00")).flag == FlagState.GREEN, "Brazil green after SC TRACK CLEAR 17:19:29Z");
    Snapshot y = at(bl, ms("2024-11-03T17:08:47+00:00"));
    check(y.flag == FlagState.YELLOW && y.detail.contains("marshal sectors"), "Brazil two simultaneous marshal-sector yellows (7+8) -> " + y.text());
    // Monaco: first start red-flagged, RED until second SESSION STARTED, not green at TRACK CLEAR
    ReplayEngine mo = OpenF1.build(rd(dir, "dr", "9523"), rd(dir, "rc", "9523"), rd(dir, "pos", "9523"));
    List<Object[]> ml = run(mo, 1);
    String d = "2024-05-26T";
    check(at(ml, ms(d + "13:40:00+00:00")).flag == FlagState.RED, "Monaco RED between TRACK CLEAR (13:35Z) and restart (13:44Z)");
    check(at(ml, ms(d + "13:45:00+00:00")).flag == FlagState.GREEN, "Monaco green after restart");
    // Australia: race ends under VSC, chequered wins; late TRACK CLEAR does not undo it
    ReplayEngine au = OpenF1.build(rd(dir, "dr", "9488"), rd(dir, "rc", "9488"), rd(dir, "pos", "9488"));
    List<Object[]> al = run(au, 1);
    check(at(al, ms("2024-03-24T05:22:30+00:00")).flag == FlagState.VSC, "Australia VSC before the finish");
    check(at(al, ms("2024-03-24T05:23:40+00:00")).flag == FlagState.CHEQUERED, "Australia CHEQUERED overrides VSC at the end");
    // fast replay (120x = 120 s steps): short yellows must still be seen via peak hold
    ReplayEngine fast = OpenF1.build(rd(dir, "dr", "9636"), rd(dir, "rc", "9636"), rd(dir, "pos", "9636"));
    List<String> fs = new ArrayList<>(); fast.reset(); String lastF = "";
    int tick = 0;
    for (long t = fast.startTime(); t <= fast.endTime() + 1000; t += 120_000L) { fast.advanceTo(t); String f = fast.snapshot().flag.name(); if (!f.equals(lastF)) { fs.add(f); lastF = f; } if (++tick % 3 == 0) fast.clearPeak(); }
    check(fs.contains("YELLOW") && fs.contains("VSC") && fs.contains("SC") && fs.contains("RED"), "120x replay still shows YELLOW,VSC,SC,RED: " + fs);
    // demo
    ReplayEngine dm = Demo.build(); List<Object[]> dl = run(dm, 1); List<String> ds = flagSeq(dl);
    System.out.println("== demo flags: " + ds);
    check(ds.containsAll(Arrays.asList("GREEN", "YELLOW", "VSC", "SC", "RED", "CHEQUERED")), "demo covers all six states");
    check(((Snapshot) dl.get(dl.size() - 1)[1]).text().contains("DEMO"), "demo text is labelled DEMO (scripted)");
    check(!ds.get(ds.size() - 1).equals("RED"), "demo red clears at restart");
    System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
