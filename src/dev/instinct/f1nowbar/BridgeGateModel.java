package dev.instinct.f1nowbar;

/**
 * Pure model of the LiveBridge mirror gate and chip precedence, read from the LiveBridge source
 * (github.com/Spottq/livebridge, commit 21d5475, liveupdate/LiveUpdateNotifier.kt).
 *
 * SOURCE-DERIVED: this is what that commit's code does. It is NOT proof that the LiveBridge
 * build installed on any phone matches that commit, and it is NOT device evidence. The on-phone
 * check is the in-app notification dump plus an actual Now Bar look.
 *
 * Gate (the big `when` at LiveUpdateNotifier.kt L1679-2113):
 *   media playback     -> mirrored as a media card (L1682)
 *   OTP match          -> mirrored as an OTP card (L1732); OTP detection requires !hasNativeProgress (L1615)
 *   text "N%" match    -> mirrored as a progress card (L1842); detection requires !hasNativeProgress (L1647)
 *   smart-rule match   -> mirrored as a smart card (L1885); with native progress every rule except
 *                         weather is skipped (L4558), and rules only match taxi / food / navigation /
 *                         weather / external-device / VPN package dictionaries
 *   hasNativeProgress  -> mirrored as a progress card (L2070); that means native
 *                         EXTRA_PROGRESS_MAX > 0 or indeterminate (L7451-7457), or Samsung progress
 *                         keys on the source (SamsungBridgePreprocessor.kt L28-29)
 *   else               -> any existing mirror is cancelled and the notification is not mirrored
 *                         (L2107-2113): NO Now Bar card and NO chip from LiveBridge
 *
 * Media and OTP do not apply to this app, so the model takes the three relevant inputs and the
 * caller states whether a smart rule or the "N%" text detector matched ITS notification. For this
 * app's package neither matches: it is in no smart-rule dictionary, and chip text like "9/69" or
 * "SC" contains no percent sign.
 *
 * Chip (buildMirroredNotification, L3959-3966 and L4179-4181): on a mirrored progress card the
 * minimised chip is smartShortTextOverride ?: "<percent>%", where percent =
 * round(100 * value / max) clamped to 0..100. A plain native-progress source has no
 * smartShortTextOverride, so its chip is ALWAYS "<percent>%": the source's own
 * setShortCriticalText is never read, and no custom chip text reaches the Now Bar through a
 * progress-carrying source with this LiveBridge build.
 */
public final class BridgeGateModel {
    private BridgeGateModel() {}

    /**
     * Would LiveBridge mirror this notification at all?
     *
     * @param hasProgress    source carries native progress extras or Samsung progress keys
     * @param smartRuleMatch a LiveBridge smart rule matched the source (only possible for its known
     *                       app kinds; with hasProgress only the weather rule can still match)
     * @param textPercent    the "N%"-in-text detector matched (never consulted when hasProgress)
     * @return false means the else branch runs: the mirror is cancelled and there is no card or
     *         chip from LiveBridge at all
     */
    public static boolean mirrored(boolean hasProgress, boolean smartRuleMatch, boolean textPercent) {
        return hasProgress || smartRuleMatch || textPercent;
    }

    /**
     * The minimised chip LiveBridge shows for a MIRRORED notification. Callers check mirrored()
     * first: when it is false the bridge posts nothing and this method's result is unused.
     *
     * Progress wins: with hasProgress the chip is "<percent>%" (percent clamped to 0..100) no
     * matter what chip text the source asked for. Without progress the bridge keeps the detected
     * text (the smart rule's short text or the matched "N%" text), modelled here as sourceChip,
     * which may be null when nothing was detected.
     */
    public static String chip(boolean hasProgress, int percent, String sourceChip) {
        if (hasProgress) {
            int p = Math.max(0, Math.min(100, percent));
            return p + "%";
        }
        return sourceChip;
    }
}
