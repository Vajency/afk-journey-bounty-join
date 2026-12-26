package com.itus.bountyjoin

import android.content.Context

/**
 * One bounty tier as the game labels it.
 *
 * @param id short name used for saved settings
 * @param label text shown in the app, same wording as the game
 * @param templateFile image in assets/templates that is matched on screen
 */
data class BountyTier(val id: String, val label: String, val templateFile: String)

object Tiers {

    /** Every tier in the game's order. */
    val all: List<BountyTier> = listOf(
        BountyTier("d", "D Bounty", "tier_d.png"),
        BountyTier("c", "C Bounty", "tier_c.png"),
        BountyTier("b", "B Bounty", "tier_b.png"),
        BountyTier("a", "A Bounty", "tier_a.png"),
        BountyTier("a_plus", "A+ Bounty", "tier_a_plus.png"),
        BountyTier("s", "S Bounty", "tier_s.png"),
        BountyTier("s_plus", "S+ Bounty", "tier_s_plus.png"),
        BountyTier("ss", "SS Bounty", "tier_ss.png"),
        BountyTier("ss_plus", "SS+ Bounty", "tier_ss_plus.png"),
        BountyTier("a_revenge", "A Revenge Bounty", "tier_a_revenge.png"),
        BountyTier("s_revenge", "S Revenge Bounty", "tier_s_revenge.png"),
        BountyTier("ss_plus_revenge", "SS+ Revenge Bounty", "tier_ss_plus_revenge.png"),
    )

    fun byId(id: String): BountyTier? = all.firstOrNull { it.id == id }

    /**
     * True when this tier's template image is in the APK. SS+ Revenge has no screenshot yet, so its image
     * is missing and the tier is listed in the app but never detected.
     */
    fun hasImage(context: Context, tier: BountyTier): Boolean = try {
        context.assets.open("templates/" + tier.templateFile).close()
        true
    } catch (e: Exception) {
        false
    }
}
