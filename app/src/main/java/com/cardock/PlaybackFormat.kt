package com.cardock

object PlaybackFormat {

    fun formatTime(ms: Long): String {
        val total = if (ms > 0) ms / 1000 else 0
        val seconds = total % 60
        val minutes = (total / 60) % 60
        val hours = total / 3600

        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
