package app.iduanju.ui.detail

import app.iduanju.core.hongguo.HGEpisode

/** Same as iOS/spec: groups of 30 (≤300), 50 (≤600), 60; tablet portrait uses 50 per tab so 10-col grids fill naturally. */
object EpisodeGroups {
    fun size(total: Int, groupLimit: Int = 30) = when {
        total <= groupLimit -> maxOf(total, 1)
        total <= 300 -> groupLimit
        total <= 600 -> maxOf(groupLimit, 50)
        else -> 60
    }
    fun ranges(total: Int, groupLimit: Int = 30): List<IntRange> {
        if (total <= 0) return emptyList()
        val g = size(total, groupLimit)
        if (total <= g) return listOf(0 until total)
        return (0 until total step g).map { it..minOf(it + g - 1, total - 1) }
    }
    fun label(r: IntRange, eps: List<HGEpisode>): String {
        val a = eps.getOrNull(r.first)?.ep ?: (r.first + 1); val b = eps.getOrNull(r.last)?.ep ?: (r.last + 1)
        return if (a == b) "$a" else "$a-$b"
    }
}
