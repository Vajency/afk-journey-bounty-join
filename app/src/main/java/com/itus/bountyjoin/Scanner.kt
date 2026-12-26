package com.itus.bountyjoin

import android.content.Context
import org.opencv.core.Mat
import org.opencv.core.Rect

/** A card whose tier label has been read: the tier, where its label is (small-frame pixels), and its cell. */
private data class Card(
    val tier: BountyTier,
    val label: Hit,
    val score: Double,
    val cell: String,
)

/**
 * The scanning loop. One look at the screen every [Config.CYCLE_MS]:
 *
 * 1. If the party lobby is open (green Ready button), tap Ready once and wait for the fight to start.
 * 2. Otherwise look at the Team Recruitment list: find label pills, read the tier of each, and for a
 *    ticked tier tap the Join button of that same card. Unticked tiers are never tapped.
 */
class Scanner(
    private val context: Context,
    private val capturer: Capturer,
    private val templates: Templates,
    private val prefs: Prefs,
    private val tapAt: (Int, Int) -> Boolean,
    private val report: (String, Boolean) -> Unit,
    private val stopped: () -> Boolean,
) {

    private enum class Mode { LIST, LOBBY }

    private var mode = Mode.LIST
    private var modeSince = 0L
    private var readyTaps = 0
    private var readyGoneChecks = 0

    /** card cell -> time of the last Join tap on that card */
    private val tappedAt = HashMap<String, Long>()
    private val tapsPerCell = HashMap<String, Int>()
    private val blockedCells = HashSet<String>()
    private var lastLine = ""

    fun run() {
        report("Scanning. Open the Team Recruitment list.", true)
        while (!stopped()) {
            val began = System.currentTimeMillis()
            try {
                step()
            } catch (e: Stop) {
                throw e
            } catch (e: Exception) {
                report("Stopped by an error: " + e.javaClass.simpleName + " " + (e.message ?: ""), false)
                return
            }
            val left = Config.CYCLE_MS - (System.currentTimeMillis() - began)
            if (left > 0) sleep(left)
        }
    }

    private fun step() {
        capturer.capture()
        val half = capturer.half()
        val full = capturer.full()
        if (Vision.isBlank(half)) {
            say("Screen looks blank. Open AFK Journey first.", false)
            return
        }
        if (lobbyStep(half)) return
        listStep(half, full)
    }

    // ------------------------------------------------------------------ party lobby

    /**
     * True when the app is busy with the lobby: it taps Ready, then leaves the bounty list alone until the
     * lobby closes. The fight plays itself; the app does not touch it.
     */
    private fun lobbyStep(half: Mat): Boolean {
        val ready = templates.ready()
        val now = System.currentTimeMillis()
        val hit = if (ready != null) Vision.best(half, Vision.full(half), ready, Config.READY_SCORE) else null

        if (mode == Mode.LOBBY) {
            if (hit == null) {
                readyGoneChecks++
                if (readyGoneChecks >= 2) {
                    mode = Mode.LIST
                    readyTaps = 0
                    say("Fight started. Watching the bounty list again.", true)
                }
            } else {
                readyGoneChecks = 0
                if (now - modeSince > Config.FIGHT_TIMEOUT_MS) {
                    mode = Mode.LIST
                    readyTaps = 0
                    say("Lobby stayed open. Watching the bounty list again.", false)
                } else if (readyTaps < Config.MAX_READY_TAPS && now - modeSince > Config.READY_RETRY_MS) {
                    tapReady(hit)
                } else {
                    say("In the party lobby. Waiting for the fight.", true)
                }
            }
            return true
        }

        if (hit != null) {
            tapReady(hit)
            return true
        }
        return false
    }

    private fun tapReady(hit: Hit) {
        val point = capturer.toScreen(hit.cx, hit.cy)
        if (!tapAt(point[0], point[1])) {
            say("Tap failed. Turn on the tap service in Android settings.", false)
            return
        }
        mode = Mode.LOBBY
        modeSince = System.currentTimeMillis()
        readyTaps++
        readyGoneChecks = 0
        say("Lobby found. Tapped Ready (" + score(hit.score) + ").", true)
    }

    // ------------------------------------------------------------------ bounty list

    private fun listStep(half: Mat, full: Mat) {
        val now = System.currentTimeMillis()
        val wanted = prefs.enabledTiers(context)
        if (wanted.isEmpty()) {
            say("No bounty ticked. Tick at least one in the panel.", false)
            return
        }

        // 1. places that might hold a tier label
        val area = Vision.listArea(half)
        val candidates = ArrayList<Hit>()
        for (tier in wanted) {
            val template = templates.labelHalf(tier.id) ?: continue
            candidates.addAll(Vision.all(half, area, template, Config.CANDIDATE_SCORE, Config.MAX_CARDS_PER_TIER))
        }

        if (candidates.isEmpty()) {
            blockedCells.clear()
            say("Watching the list. No wanted bounty yet.", false)
            return
        }

        val pills = distinctPills(candidates).sortedByDescending { it.score }.take(Config.MAX_CLASSIFY)
        val wantedIds = wanted.map { it.id }.toHashSet()
        val cards = ArrayList<Card>()
        for (pill in pills) {
            val card = readTier(full, pill) ?: continue
            cards.add(card)
        }

        if (cards.isEmpty()) {
            say("Watching the list. No wanted bounty yet.", false)
            return
        }

        val cells = cards.map { it.cell }.toHashSet()
        // A blocked card frees up again once it leaves the list.
        blockedCells.retainAll(cells)
        tappedAt.keys.retainAll(cells)
        tapsPerCell.keys.retainAll(cells)

        val joinImage = templates.join()
        if (joinImage == null) {
            say("Join button image is missing in assets/templates.", false)
            return
        }

        var sawSomething = false
        var sawTicked = ""
        var lastScore = 0.0

        for (card in cards) {
            if (!sawSomething) {
                sawSomething = true
                sawTicked = card.tier.label
                lastScore = card.score
            }
            if (card.tier.id !in wantedIds) continue

            val cell = card.cell
            if (cell in blockedCells) continue
            val last = tappedAt[cell] ?: 0L
            if (now - last < Config.TAP_COOLDOWN_MS) continue

            val join = findJoin(half, card.label) ?: continue
            val point = capturer.toScreen(join.cx, join.cy)
            if (!tapAt(point[0], point[1])) {
                say("Tap failed. Turn on the tap service in Android settings.", false)
                return
            }

            tappedAt[cell] = now
            val taps = (tapsPerCell[cell] ?: 0) + 1
            tapsPerCell[cell] = taps
            if (taps >= 2) blockedCells.add(cell)

            say("Tapped Join on " + card.tier.label + " (" + score(card.score) + ").", true)
            sleep(Config.JOIN_PAUSE_MS)
            return
        }

        if (!sawSomething) {
            say("Watching the list. No wanted bounty yet.", false)
        } else {
            say("Saw " + sawTicked + " (" + score(lastScore) + "). No Join to tap for it yet.", false)
        }
    }

    /**
     * Reads one label pill: every tier image is matched around [pill], the best score wins. Returns null
     * when nothing scores high enough, or when the best score is too close to the second best to be sure.
     */
    private fun readTier(full: Mat, pill: Hit): Card? {
        if (templates.widestLabel == 0) return null
        val halfWidth = Math.max(1, capturer.half().cols())
        val pillLeft = pill.cx - pill.w / 2
        val pillTop = pill.cy - pill.h / 2
        val left = pillLeft * Config.REF_WIDTH / halfWidth
        val top = pillTop * Config.REF_WIDTH / halfWidth
        val window = clamp(
            full,
            left - 40,
            top - 24,
            left + templates.widestLabel + 40,
            top + templates.tallestLabel + 24,
        )
        var bestTier: BountyTier? = null
        var bestHit: Hit? = null
        var second = 0.0
        for (tier in Tiers.all) {
            val image = templates.labelFull(tier.id) ?: continue
            val hit = Vision.best(full, window, image, Config.LABEL_SCORE) ?: continue
            val best = bestHit
            if (best == null || hit.score > best.score) {
                second = best?.score ?: 0.0
                bestTier = tier
                bestHit = hit
            } else if (hit.score > second) {
                second = hit.score
            }
        }
        val hit = bestHit ?: return null
        val tier = bestTier ?: return null
        if (hit.score - second < Config.LABEL_MARGIN) return null
        // full-frame label position -> small-frame label position
        val toHalf = capturer.half().cols().toDouble() / Math.max(1, full.cols())
        val label = Hit(
            hit.score,
            (hit.cx * toHalf).toInt(),
            (hit.cy * toHalf).toInt(),
            (hit.w * toHalf).toInt(),
            (hit.h * toHalf).toInt(),
        )
        return Card(tier, label, hit.score, cellOf(pillLeft, pillTop))
    }

    /**
     * The Join button of the same card: the topmost Join image inside the window under the label pill.
     * The next card's Join button is lower, so the topmost one belongs to this card.
     */
    private fun findJoin(half: Mat, label: Hit): Hit? {
        val join = templates.join() ?: return null
        val unit = label.h.toDouble()
        val left = label.cx - label.w / 2 + Config.JOIN_X_FROM * unit
        val top = label.cy - label.h / 2 + Config.JOIN_Y_FROM * unit
        val right = label.cx - label.w / 2 + Config.JOIN_X_TO * unit
        val bottom = label.cy - label.h / 2 + Config.JOIN_Y_TO * unit
        val listRight = (Config.LIST_X1 * half.cols())
        val window = clamp(half, left.toInt(), top.toInt(), minOf(right.toInt(), listRight.toInt()), bottom.toInt())
        val hits = Vision.all(half, window, join, Config.JOIN_SCORE, 6)
        if (hits.isEmpty()) return null
        val floor = label.cy - label.h / 2 + Config.JOIN_Y_FROM * unit
        return hits.filter { it.cy >= floor }.minByOrNull { it.cy }
    }

    private fun clamp(frame: Mat, left: Int, top: Int, right: Int, bottom: Int): Rect {
        val x0 = left.coerceIn(0, frame.cols() - 2)
        val y0 = top.coerceIn(0, frame.rows() - 2)
        val x1 = right.coerceIn(x0 + 1, frame.cols())
        val y1 = bottom.coerceIn(y0 + 1, frame.rows())
        return Rect(x0, y0, x1 - x0, y1 - y0)
    }

    /** Candidate hits from different tier images can point at the same pill. Keep the best of each spot. */
    private fun distinctPills(hits: List<Hit>): List<Hit> {
        val kept = ArrayList<Hit>()
        for (hit in hits.sortedByDescending { it.score }) {
            val left = hit.cx - hit.w / 2
            val top = hit.cy - hit.h / 2
            var close = false
            for (other in kept) {
                val otherLeft = other.cx - other.w / 2
                val otherTop = other.cy - other.h / 2
                // same left edge (labels are left aligned) and same row
                if (Math.abs(left - otherLeft) < 30 && Math.abs(top - otherTop) < 16) {
                    close = true
                    break
                }
            }
            if (!close) kept.add(hit)
        }
        return kept
    }

    /** Coarse position of a card, so a tap cooldown follows the card and not the whole list. */
    private fun cellOf(left: Int, top: Int): String = (left / 64).toString() + ":" + (top / 40)

    private fun score(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)

    private fun say(message: String, good: Boolean) {
        if (message == lastLine) return
        lastLine = message
        report(message, good)
    }

    private fun sleep(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            throw Stop("Stopped.")
        }
    }
}
