package com.example.data

import com.example.R

object CoverArtworkCatalog {
    val coverOptions: List<Pair<String, Int>> = listOf(
        "midnight_bloom" to R.drawable.img_cover_midnight_bloom,
        "velvet_horizon" to R.drawable.img_cover_velvet_horizon,
        "cyber_echo" to R.drawable.img_cover_cyber_echo,
        "hero_spatial" to R.drawable.img_hero_spatial_sound
    )

    fun artworkForKey(coverKey: String): Int =
        coverOptions.firstOrNull { it.first == coverKey }?.second
            ?: R.drawable.img_cover_midnight_bloom
}
