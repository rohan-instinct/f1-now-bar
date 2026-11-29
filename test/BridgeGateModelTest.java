import dev.instinct.f1nowbar.*;

/**
 * Pins BridgeGateModel against the LiveBridge gate and chip precedence read from
 * github.com/Spottq/livebridge commit 21d5475, liveupdate/LiveUpdateNotifier.kt.
 * SOURCE-DERIVED, not proof of the installed LiveBridge binary and not device evidence.
 * Pure Java, no Android, no jar. Exits non-zero on any failed check.
 */
public class BridgeGateModelTest {
  static int fails = 0, total = 0;
  static void check(boolean ok, String what) { total++; System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
  static void eq(Object got, Object want, String what) { check(java.util.Objects.equals(got, want), what + " -> " + got); }

  public static void main(String[] a) {
    // ---- Gate: without a match the else branch cancels the mirror (LiveUpdateNotifier.kt L2107-2113) ----
    check(!BridgeGateModel.mirrored(false, false, false),
        "0.2.1 TEXT shape (no progress, no smart rule, no % text): NOT mirrored, mirror cancelled (else L2107-2113)");
    check(BridgeGateModel.mirrored(true, false, false),
        "BAR shape (native progress extras): mirrored as progress card (L2070)");
    check(BridgeGateModel.mirrored(false, true, false),
        "smart-rule match without progress: mirrored as smart card (L1885)");
    check(BridgeGateModel.mirrored(false, false, true),
        "text N% match without progress: mirrored as progress card (L1842)");
    check(BridgeGateModel.mirrored(true, true, true),
        "progress plus any other match: still mirrored (progress branch L2070)");

    // ---- Chip precedence on a mirrored card: progress forces "<percent>%" (L3959-3966, L4179-4181) ----
    eq(BridgeGateModel.chip(true, 13, "9/69"), "13%",
        "BAR lap 9/69: chip is 13%, never the lap/total text");
    eq(BridgeGateModel.chip(true, 75, "SC"), "75%",
        "even during SC a progress source shows the percent, not SC");
    eq(BridgeGateModel.chip(true, 0, "GREEN"), "0%", "0 percent");
    eq(BridgeGateModel.chip(true, 100, "FIN"), "100%", "100 percent");
    eq(BridgeGateModel.chip(true, 130, "x"), "100%",
        "percent above 100 clamped (coerceIn 0..100, L3963-3964)");
    eq(BridgeGateModel.chip(true, -5, "x"), "0%", "negative percent clamped to 0");

    // ---- Without progress the bridge keeps the detected text (only reachable when mirrored) ----
    eq(BridgeGateModel.chip(false, 13, "SC"), "SC",
        "no progress: detected/smart text kept as the chip");
    eq(BridgeGateModel.chip(false, 0, null), null,
        "no progress and no detected text: no chip text; callers check mirrored() first");

    // ---- Consequence pinned for this app (source-derived, not device-verified) ----
    check(!BridgeGateModel.mirrored(false, false, false)
            && BridgeGateModel.chip(true, 13, "9/69").equals("13%"),
        "with this LiveBridge build TEXT mode yields no card at all, and BAR mode yields a percent chip: a custom chip is impossible through the bridge");

    System.out.println(total + " checks, " + fails + " failed");
    if (fails > 0) System.exit(1);
  }
}
