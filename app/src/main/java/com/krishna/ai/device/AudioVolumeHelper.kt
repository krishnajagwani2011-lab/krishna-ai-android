package com.krishna.ai.device

import android.content.Context
import android.media.AudioManager

/**
 * Safe Android AudioManager voice controller for media & ring volume.
 */
object AudioVolumeHelper {

    data class VolumeActionResult(val handled: Boolean, val reply: String = "")

    fun handleVoiceCommand(context: Context, rawCommand: String): VolumeActionResult {
        val lower = rawCommand.lowercase().trim()
        if (!lower.contains("volume") && !lower.contains("awaaz") && !lower.contains("awaz") &&
            lower !in setOf("mute", "unmute", "silent")
        ) {
            return VolumeActionResult(false)
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return VolumeActionResult(true, "AudioManager unavailable.")
        val stream = if (lower.contains("ring") || lower.contains("call")) {
            AudioManager.STREAM_RING
        } else {
            AudioManager.STREAM_MUSIC
        }
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val current = am.getStreamVolume(stream)

        val percentMatch = Regex("(\\d{1,3})\\s*%?").find(lower)
        val targetVol = when {
            lower.contains("unmute") -> (max * 0.5f).toInt().coerceIn(1, max)
            lower.contains("mute") || lower.contains("zero") || lower.contains("band") -> 0
            lower.contains("full") || lower.contains("max") || lower.contains("100") -> max
            percentMatch != null && (lower.contains("set") || lower.contains("kar") || lower.contains("%")) -> {
                val pct = (percentMatch.groupValues[1].toIntOrNull() ?: 50).coerceIn(0, 100)
                ((pct * max) / 100f).toInt().coerceIn(0, max)
            }
            listOf("badhao", "badha", "up", "increase", "tez", "zyada", "jyada", "high").any { lower.contains(it) } -> {
                (current + (max / 5).coerceAtLeast(1)).coerceAtMost(max)
            }
            listOf("kam", "down", "decrease", "dheere", "dhire", "low").any { lower.contains(it) } -> {
                (current - (max / 5).coerceAtLeast(1)).coerceAtLeast(0)
            }
            else -> return VolumeActionResult(false)
        }

        return runCatching {
            am.setStreamVolume(stream, targetVol, AudioManager.FLAG_SHOW_UI)
            val pct = ((targetVol * 100f) / max).toInt()
            val label = if (stream == AudioManager.STREAM_RING) "Ring" else "Media"
            VolumeActionResult(true, "Done! $label volume ab $pct% ($targetVol/$max) set kar diya hai.")
        }.getOrElse {
            VolumeActionResult(true, "Volume change nahi ho paya (Do Not Disturb ya OEM restriction): ${it.message}")
        }
    }
}
