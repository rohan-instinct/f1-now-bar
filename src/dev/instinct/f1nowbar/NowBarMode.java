package dev.instinct.f1nowbar;

/** How the notification feeds LiveBridge. FROZEN INTERFACE (0.2.1, wording updated 0.2.2). */
public enum NowBarMode {
    /** Bridged card has a progress bar; LiveBridge forces the minimised chip to "NN%". Same as 0.2.0.
     *  This is the mode the phone actually showed working (0.2.0 screenshots: bridged card, "10%" chip). */
    BAR,
    /** Experimental. Chip is meant to show "9/69" or SC/VSC/YEL/RED/FIN via the native Live Update.
     *  No EXTRA_PROGRESS/EXTRA_PROGRESS_MAX on the source, and the inspected LiveBridge build
     *  (github.com/Spottq/livebridge commit 21d5475) mirrors only notifications with progress, media,
     *  an OTP, a percent text, or a known app category, so in this mode LiveBridge posts no card and
     *  no chip at all. Only useful to test whether One UI 8 promotes the native Live Update by itself. */
    TEXT;

    public static final String PREF_FILE = "f1nowbar";
    public static final String PREF_KEY = "now_bar_mode";
    /** Default for a fresh install and for 0.2.0 -> 0.2.1 upgrades without a stored value.
     *  A stored value is always kept; the default never overwrites the user's saved choice. */
    public static final NowBarMode DEFAULT = TEXT;

    public static NowBarMode fromString(String s) {
        if (s == null) return DEFAULT;
        try { return valueOf(s); } catch (IllegalArgumentException e) { return DEFAULT; }
    }
}
