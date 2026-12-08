package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainVM
import app.pulse.data.Presets
import kotlin.math.roundToInt

@Composable
fun SoundScreen(vm: MainVM, onClose: () -> Unit) {
    val s by vm.sound.collectAsState()
    val info by vm.eqInfo.collectAsState()
    val bands = remember(s.bands, info.bands) { Presets.resample(s.bands, info.bands) }

    Box(Modifier.fillMaxSize().background(Brand.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Fermer", Modifier.size(32.dp)) }
                Text("Son", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                Switch(s.enabled, { vm.setEqEnabled(it) })
            }
            Text(
                if (s.enabled) "Choisis un style ou règle chaque fréquence à ton goût." else "Effets désactivés : son d'origine.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp),
            )
            if (!info.available) Text(
                "Le moteur d'effets s'active dès qu'un titre est lancé.", fontSize = 12.sp, color = Brand.cyan,
                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
            )

            Text("STYLE", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Presets.all.keys.forEach { name ->
                    val sel = s.preset == name
                    val shape = RoundedCornerShape(50)
                    Box(
                        Modifier.clip(shape).then(if (sel) Modifier.background(Brand.accent, shape) else Modifier.glass(shape, 0.07f))
                            .pointerInput(name) { detectTapGestures { vm.setPreset(name) } }.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) { Text(name, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = Color.White) }
                }
                if (s.preset == "Perso") {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Brand.cool, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Perso", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), 0.05f).padding(16.dp)) {
                Text("ÉGALISEUR", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().height(210.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (i in 0 until info.bands) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%+.0f".format(bands[i]), fontSize = 11.sp, color = if (bands[i] != 0f) Brand.violet else MaterialTheme.colorScheme.onSurfaceVariant)
                            BandSlider(bands[i], info.minDb, info.maxDb, s.enabled, { vm.setBand(i, it) }, Modifier.weight(1f).width(44.dp).padding(vertical = 6.dp))
                            val f = info.freqs.getOrElse(i) { 0 }
                            Text(if (f >= 1000) "${"%.1f".format(f / 1000f).removeSuffix(".0")}k" else "$f", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Hz  ·  ${info.minDb.roundToInt()} à +${info.maxDb.roundToInt()} dB", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
            }

            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), 0.05f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PUISSANCE & AMBIANCE", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FxSlider(Icons.Rounded.GraphicEq, "Basses profondes", s.bass, s.enabled) { vm.setBass(it) }
                FxSlider(Icons.Rounded.Headphones, "Son spatial 3D", s.surround, s.enabled) { vm.setSurround(it) }
                FxSlider(Icons.Rounded.VolumeUp, "Volume boost (jusqu'à +8 dB)", s.boost, s.enabled) { vm.setBoost(it) }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton({ vm.resetSound() }, Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Réinitialiser")
            }
            Text(
                "Les effets passent par le moteur audio d'Android et s'appliquent à la musique comme aux podcasts. " +
                    "La qualité de base dépend aussi du fichier (un MP3 128 kbps sonnera moins bien qu'un 320 kbps ou un FLAC) et de ton casque.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun FxSlider(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = Brand.violet)
            Spacer(Modifier.width(8.dp))
            Text(label, Modifier.weight(1f), fontSize = 14.sp)
            Text("$value %", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value.toFloat(), { onChange(it.roundToInt()) }, valueRange = 0f..100f, enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Brand.violet, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
        )
    }
}

/** Vertical EQ band: tap or drag anywhere on the groove. */
@Composable
fun BandSlider(value: Float, min: Float, max: Float, enabled: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val cb by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(min, max, enabled) {
            if (!enabled) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull() ?: continue
                    if (ch.pressed) {
                        val frac = 1f - (ch.position.y / size.height).coerceIn(0f, 1f)
                        cb(((min + frac * (max - min)) * 2).roundToInt() / 2f)
                        ch.consume()
                    }
                }
            }
        }
    ) {
        val w = 8.dp.toPx(); val x = (size.width - w) / 2f
        val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
        val y = size.height * (1f - frac)
        val zeroY = size.height * (1f - ((0f - min) / (max - min)))
        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2))
        val top = minOf(y, zeroY); val bottom = maxOf(y, zeroY)
        val col = if (enabled) Brand.violet else Color.Gray
        drawRoundRect(col, Offset(x, top), Size(w, (bottom - top).coerceAtLeast(2f)), CornerRadius(w / 2))
        drawLine(Color.White.copy(alpha = 0.25f), Offset(x - 6.dp.toPx(), zeroY), Offset(x + w + 6.dp.toPx(), zeroY), 1.dp.toPx())
        drawCircle(Color.White, 10.dp.toPx(), Offset(size.width / 2f, y))
        drawCircle(col, 5.dp.toPx(), Offset(size.width / 2f, y))
    }
}
