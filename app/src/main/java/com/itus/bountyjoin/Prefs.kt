package com.itus.bountyjoin

import android.content.Context

/** The ticked tiers, saved between app starts. */
class Prefs(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences("bounty_join", Context.MODE_PRIVATE)
    private val on = HashMap<String, Boolean>()

    init {
        for (tier in Tiers.all) on[tier.id] = sp.getBoolean("tier_" + tier.id, tier.id in DEFAULT_ON)
    }

    fun isOn(id: String): Boolean = on[id] ?: false

    fun setOn(id: String, value: Boolean) {
        on[id] = value
        sp.edit().putBoolean("tier_" + id, value).apply()
    }

    /** Tiers the user ticked and that have an image to match with. */
    fun enabledTiers(context: Context): List<BountyTier> =
        Tiers.all.filter { isOn(it.id) && Tiers.hasImage(context, it) }

    companion object {
        /** The rare bounties, ticked on first start. */
        val DEFAULT_ON = setOf("s_plus", "ss", "ss_plus", "a_revenge", "s_revenge")
    }
}
