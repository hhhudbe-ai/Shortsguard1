package com.shortsguard.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.data.Snapshot
import com.shortsguard.app.notify.Notifier
import com.shortsguard.app.util.humanSpan
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(snap: Snapshot, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val store = remember { GuardStore.get(ctx) }

    var free by remember { mutableFloatStateOf(store.freeMin.toFloat()) }
    var grace by remember { mutableFloatStateOf(store.graceMin.toFloat()) }
    var block by remember { mutableFloatStateOf(store.blockMin.toFloat()) }
    var strict by remember { mutableStateOf(store.strict) }
    var vibrate by remember { mutableStateOf(store.vibrate) }
    var demo by remember { mutableStateOf(store.demo) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        item {
            SoftCard {
                SectionTitle("Your limits")
                Spacer(Modifier.height(8.dp))
                SliderSetting(
                    title = "Free scrolling each round",
                    value = "${free.roundToInt()} min",
                    slider = free,
                    range = 1f..30f,
                    steps = 28,
                ) {
                    free = it
                    store.freeMin = it.roundToInt()
                }
                SliderSetting(
                    title = "Extra time after the warning",
                    value = "${grace.roundToInt()} min",
                    slider = grace,
                    range = 1f..30f,
                    steps = 28,
                ) {
                    grace = it
                    store.graceMin = it.roundToInt()
                }
                SliderSetting(
                    title = "Block length",
                    value = humanSpan(block.roundToInt() * 60),
                    slider = block,
                    range = 30f..360f,
                    steps = 10,
                ) {
                    block = (it / 30f).roundToInt() * 30f
                    store.blockMin = block.roundToInt()
                }
            }
        }

        item {
            SoftCard {
                SectionTitle("Behaviour")
                Spacer(Modifier.height(4.dp))
                SwitchSetting(
                    title = "Strict mode",
                    desc = "After a block, stay blocked until midnight instead of just the block length.",
                    checked = strict,
                ) {
                    strict = it
                    store.strict = it
                }
                SwitchSetting(
                    title = "Buzz on warning",
                    desc = "Vibrate with the \"Are you sure?\" notification and when the block starts.",
                    checked = vibrate,
                ) {
                    vibrate = it
                    store.vibrate = it
                }
            }
        }

        item {
            SoftCard {
                SectionTitle("Testing")
                Spacer(Modifier.height(4.dp))
                SwitchSetting(
                    title = "Demo timers",
                    desc = "Shrinks everything so you can try the whole flow in about a minute: 20 sec free, 30 sec warning, 2 min block.",
                    checked = demo,
                ) {
                    demo = it
                    store.demo = it
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { Notifier.warn(ctx, store) }) { Text("Test warning") }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Last short-video screen seen",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (snap.lastDetect.isBlank()) "Nothing yet - open Shorts or Reels once." else snap.lastDetect,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SliderSetting(
    title: String,
    value: String,
    slider: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(value = slider, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun SwitchSetting(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
