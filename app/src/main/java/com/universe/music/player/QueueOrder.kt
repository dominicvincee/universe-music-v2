package com.universe.music.player

/**
 * Posisi sisip lagu antrean: setelah lagu sekarang dan setelah lagu antrean sebelumnya,
 * jadi diputar sebelum sisa playlist (seperti Spotify).
 */
fun queueInsertIndex(current: Int, queued: List<Boolean>): Int {
    var index = current + 1
    while (index < queued.size && queued[index]) index++
    return index.coerceAtMost(queued.size)
}
