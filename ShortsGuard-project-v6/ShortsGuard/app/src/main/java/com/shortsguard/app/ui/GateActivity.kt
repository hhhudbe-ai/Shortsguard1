package com.shortsguard.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shortsguard.app.data.GateQuestions
import com.shortsguard.app.data.GateRules
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.ui.theme.Amber
import com.shortsguard.app.ui.theme.Coral
import com.shortsguard.app.ui.theme.Mint
import com.shortsguard.app.ui.theme.ShortsGuardTheme
import com.shortsguard.app.util.clock
import kotlinx.coroutines.delay

/**
 * Shown whenever someone opens a screen that could uninstall or switch off ShortsGuard.
 * Completing the "why" question plus 15 answers unlocks those screens for 10 minutes.
 */
class GateActivity : ComponentActivity() {

    companion object {
        fun launch(ctx: Context) {
            ctx.startActivity(
                Intent(ctx, GateActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            ShortsGuardTheme(darkTheme = true) {
                GateScreen(
                    onLeave = { goHome() },
                    onAppInfo = {
                        openThenClose(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(Uri.fromParts("package", packageName, null))
                        )
                    },
                    onAccessibility = { openThenClose(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                )
            }
        }
    }

    private fun openThenClose(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Throwable) {
        }
        finish()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
}

private fun firstIncomplete(store: GuardStore): Int {
    val all = GateQuestions.items.indices.map { store.gateAnswer(it) }
    for (i in all.indices) {
        val others = all.filterIndexed { j, _ -> j != i }
        if (GateRules.problem(all[i], others) != null) return i
    }
    return all.size - 1
}

@Composable
fun GateScreen(onLeave: () -> Unit, onAppInfo: () -> Unit, onAccessibility: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { GuardStore.get(ctx) }
    var unlocked by remember { mutableStateOf(store.gateOpen()) }

    BackHandler(onBack = onLeave)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1630), Color(0xFF0E1116))))
            .systemBarsPadding()
            .imePadding()
            .padding(24.dp)
    ) {
        if (unlocked) {
            UnlockedPane(
                store = store,
                onAppInfo = onAppInfo,
                onAccessibility = onAccessibility,
                onKeep = {
                    store.lockGate()
                    onLeave()
                },
                onRelocked = { unlocked = false },
            )
        } else {
            QuestionPane(
                store = store,
                onLeave = onLeave,
                onDone = {
                    store.clearGateAnswers()
                    store.openGate()
                    unlocked = true
                },
            )
        }
    }
}

@Composable
private fun QuestionPane(store: GuardStore, onLeave: () -> Unit, onDone: () -> Unit) {
    val total = GateQuestions.items.size
    var index by rememberSaveable { mutableStateOf(firstIncomplete(store)) }
    var text by remember(index) { mutableStateOf(store.gateAnswer(index)) }

    val others = (0 until total).filter { it != index }.map { store.gateAnswer(it) }
    val problem = GateRules.problem(text, others)
    val len = GateRules.cleanLength(text)
    val ok = problem == null
    val tone = if (ok) Mint else if (len >= GateRules.MIN_CHARS) Amber else Coral
    val isLast = index == total - 1

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        StatusPill(
            if (index == 0) "BEFORE YOU GO" else "QUESTION $index OF ${total - 1}",
            Amber,
        )
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { index.toFloat() / total },
            modifier = Modifier.fillMaxWidth(),
            color = Mint,
            trackColor = Color.White.copy(alpha = 0.1f),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            GateQuestions.items[index],
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Answer honestly in your own words. At least ${GateRules.MIN_CHARS} characters. Pasting is not possible.",
            color = Color(0xFF9AA4B2),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                // Typing adds a few characters at a time. A big jump means something was pasted.
                if (new.length - text.length <= 40) {
                    text = new
                    store.setGateAnswer(index, new)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
            placeholder = { Text("Write here...") },
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                problem ?: "Good. You can continue.",
                color = tone,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "$len / ${GateRules.MIN_CHARS}",
                color = tone,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (index > 0) {
                OutlinedButton(
                    onClick = { index -= 1 },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Back") }
            }
            Button(
                onClick = { if (isLast) onDone() else index += 1 },
                enabled = ok,
                modifier = Modifier
                    .weight(2f)
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Mint,
                    contentColor = Color(0xFF0E1116),
                ),
            ) {
                Text(
                    if (isLast) "Unlock for 10 minutes" else "Next",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
            Text("Never mind - keep ShortsGuard", color = Color(0xFFD7DDE5))
        }
    }
}

@Composable
private fun UnlockedPane(
    store: GuardStore,
    onAppInfo: () -> Unit,
    onAccessibility: () -> Unit,
    onKeep: () -> Unit,
    onRelocked: () -> Unit,
) {
    var remaining by remember { mutableLongStateOf(store.gateRemainingMs()) }
    LaunchedEffect(Unit) {
        while (true) {
            remaining = store.gateRemainingMs()
            if (remaining <= 0L) {
                onRelocked()
                break
            }
            delay(1000L)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(
            Icons.Rounded.LockOpen,
            contentDescription = null,
            tint = Amber,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Unlocked for ${clock(remaining / 1000)}",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "You answered everything. For the next few minutes you can uninstall ShortsGuard or switch it off. After that it locks again.",
            color = Color(0xFFB4BCC8),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onAppInfo,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color(0xFF0E1116)),
        ) { Text("Open app info (to uninstall)", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAccessibility,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) { Text("Open Accessibility settings (to switch off)", color = Color(0xFFD7DDE5)) }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onKeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF0E1116)),
        ) { Text("Actually, keep ShortsGuard", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
    }
}
