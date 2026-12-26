package com.itus.bountyjoin

/**
 * The numbers that steer scanning.
 *
 * "Reference pixels" are pixels on the screenshots the templates were cut from. Those screenshots are
 * 2048 px wide. A phone screen is a different width, so the app shrinks every captured frame to
 * [MATCH_WIDTH] px wide and shrinks each template by the same factor ([MATCH_SCALE]). Both then have
 * the same size, and one matching scale fits every phone. Tap points are mapped back to real screen
 * pixels with the same factor, so nothing here depends on the phone model.
 */
object Config {

    /** Width the captured frame is resized to before matching. */
    const val MATCH_WIDTH = 1024

    /** Width of the screenshots the template images were cut from. */
    const val REF_WIDTH = 2048

    /** Template scale: 1024 / 2048 = 0.5. Templates are shrunk by this at start-up. */
    val MATCH_SCALE = MATCH_WIDTH.toDouble() / REF_WIDTH

    /** One look at the screen takes about this long (0.2 s). */
    const val CYCLE_MS = 200L

    /** Do not tap the same card twice inside this time. */
    const val TAP_COOLDOWN_MS = 4_000L

    /** After a Join tap the game opens the party lobby; leave the list alone for this long. */
    const val JOIN_PAUSE_MS = 1_200L

    /** The lobby is still up this long after a Ready tap, so the tap was missed: tap Ready again. */
    const val READY_RETRY_MS = 2_500L

    /** Ready is tapped at most this many times per lobby. */
    const val MAX_READY_TAPS = 3

    /** Safety net: leave the "lobby / fight" state after this time even if Ready never goes away. */
    const val FIGHT_TIMEOUT_MS = 120_000L

    // The Team Recruitment list sits on the left half of the screen. Values are fractions of the frame.
    // Y starts below the orange "Filter Opened" banner, so the banner is never mistaken for a card.
    const val LIST_X0 = 0.11
    const val LIST_Y0 = 0.13
    const val LIST_X1 = 0.50
    const val LIST_Y1 = 1.0

    /**
     * All tier labels look almost the same ("D Bounty", "S Bounty", "SS Bounty"), so a plain score is not
     * enough to tell them apart. The app therefore works in two steps:
     *
     *  1. find places that might hold a label pill ([CANDIDATE_SCORE], a low bar)
     *  2. read the pill there by matching EVERY tier image and keeping the best one ([LABEL_SCORE] plus a
     *     lead of [LABEL_MARGIN] over the second best)
     *
     * Higher = fewer false hits. Every status line shows the score it got, so these can be tuned on the
     * real phone. See README "Tuning".
     */
    const val CANDIDATE_SCORE = 0.68
    const val LABEL_SCORE = 0.78
    const val LABEL_MARGIN = 0.02
    const val JOIN_SCORE = 0.72
    const val READY_SCORE = 0.70

    /**
     * Where the Join button of the same card sits, in "label heights" from the label's top left corner.
     * A card shows its Join button 1 to 5 label heights below the tier label and 4 to 7 label heights to the
     * right, depending on whether the card has a Traits row. A fixed pixel offset would break on other
     * screens, so the app looks inside this window for the Join image and taps the topmost button it finds
     * (the next card's Join button is always lower).
     */
    const val JOIN_X_FROM = -1.0
    const val JOIN_X_TO = 12.0
    const val JOIN_Y_FROM = 0.5
    const val JOIN_Y_TO = 9.0

    /** Most cards of one tier that can be read in a single look. */
    const val MAX_CARDS_PER_TIER = 4

    /** Most label pills read in one look (each read costs a few template matches). */
    const val MAX_CLASSIFY = 5
}
