package app.pulse.data

import android.content.SharedPreferences

/** Everything the user can tweak about how it sounds. Band values are in dB. */
data class SoundState(
    val enabled: Boolean = true,
    val preset: String = "Normal",
    val bands: List<Float> = List(5) { 0f },
    val bass: Int = 0,        // 0..100
    val surround: Int = 0,    // 0..100
    val boost: Int = 0,       // 0..100 (volume gain, up to +8 dB)
)

data class EqInfo(
    val available: Boolean = false,
    val bands: Int = 5,
    val freqs: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val minDb: Float = -12f,
    val maxDb: Float = 12f,
)

object Presets {
    /** 5-point curves (≈60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz) in dB, resampled for any band count. */
    val all: LinkedHashMap<String, List<Float>> = linkedMapOf(
        "Normal" to listOf(0f, 0f, 0f, 0f, 0f),
        "Basses +" to listOf(7f, 5f, 1f, 0f, 0f),
        "Voix" to listOf(-3f, -1f, 3f, 4f, 1f),
        "Aigus +" to listOf(0f, 0f, 1f, 4f, 7f),
        "Rock" to listOf(5f, 3f, -2f, 3f, 5f),
        "Pop" to listOf(-1f, 3f, 5f, 2f, -1f),
        "Jazz" to listOf(3f, 2f, -2f, 2f, 5f),
        "Classique" to listOf(4f, 3f, -1f, 3f, 4f),
        "Électro" to listOf(6f, 4f, 0f, 3f, 5f),
        "Podcast" to listOf(-5f, -1f, 4f, 4f, 0f),
        "Nuit" to listOf(3f, 2f, 0f, -2f, -4f),
    )

    fun resample(src: List<Float>, n: Int): List<Float> {
        if (src.size == n) return src
        if (src.isEmpty()) return List(n) { 0f }
        if (n == 1) return listOf(src.average().toFloat())
        return List(n) { i ->
            val pos = i * (src.size - 1) / (n - 1f)
            val lo = pos.toInt().coerceAtMost(src.size - 1)
            val hi = (lo + 1).coerceAtMost(src.size - 1)
            src[lo] + (src[hi] - src[lo]) * (pos - lo)
        }
    }

    fun curve(name: String, n: Int) = resample(all[name] ?: all.getValue("Normal"), n)
}

fun SharedPreferences.loadSound(): SoundState = SoundState(
    enabled = getBoolean("snd_on", true),
    preset = getString("snd_preset", "Normal") ?: "Normal",
    bands = (getString("snd_bands", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.isNotEmpty() }) ?: List(5) { 0f },
    bass = getInt("snd_bass", 0), surround = getInt("snd_surround", 0), boost = getInt("snd_boost", 0),
)

fun SharedPreferences.saveSound(s: SoundState) {
    edit().putBoolean("snd_on", s.enabled).putString("snd_preset", s.preset)
        .putString("snd_bands", s.bands.joinToString(",")).putInt("snd_bass", s.bass)
        .putInt("snd_surround", s.surround).putInt("snd_boost", s.boost).apply()
}
