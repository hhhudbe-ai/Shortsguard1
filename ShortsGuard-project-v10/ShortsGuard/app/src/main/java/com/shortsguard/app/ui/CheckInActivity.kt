package com.shortsguard.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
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
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.data.PopupRules
import com.shortsguard.app.ui.theme.Amber
import com.shortsguard.app.ui.theme.Coral
import com.shortsguard.app.ui.theme.Mint
import com.shortsguard.app.ui.theme.ShortsGuardTheme
import com.shortsguard.app.util.humanSpan
import kotlinx.coroutines.delay

/** Change this one line if you ever want the question worded differently. */
private const val CHECKIN_QUESTION = "What the fuck are we doing right now?"

/** Full-screen popup that appears after every block of active phone use. */
class CheckInActivity : ComponentActivity() {

    companion object {
        @Volatile
        var visible = false

        fun launch(ctx: Context) {
            ctx.startActivity(
                Intent(ctx, CheckInActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            )
        }
    }

    override fun onResume() {
        super.onResume()
        visible = true
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    private fun answered(choice: PopupRules.Choice) {
        GuardStore.get(this).answerCheckin(choice)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            ShortsGuardTheme(darkTheme = true) {
                CheckInScreen(
                    onMatters = { answered(PopupRules.Choice.MATTERS); finish() },
                    onResting = { answered(PopupRules.Choice.RESTING); finish() },
                    onWasting = { answered(PopupRules.Choice.WASTING); goHome() },
                )
            }
        }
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

@Composable
fun CheckInScreen(onMatters: () -> Unit, onResting: () -> Unit, onWasting: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { GuardStore.get(ctx) }
    var wait by remember { mutableIntStateOf(5) }

    var doing by rememberSaveable { mutableStateOf("") }
    val canAnswer = wait == 0 && doing.isNotBlank()

    LaunchedEffect(Unit) {
        while (wait > 0) {
            delay(1000L)
            wait -= 1
        }
    }

    // Back does nothing: write what you are doing, then pick a button.
    BackHandler { }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2B1F0E), Color(0xFF0E1116))))
            .systemBarsPadding()
            .imePadding()
            .padding(24.dp)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(24.dp))
            StatusPill("CHECK-IN", Amber)
            Spacer(Modifier.height(28.dp))
            Text(
                CHECKIN_QUESTION,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 40.sp),
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "You've been on your phone for ${humanSpan(store.checkinSec)}. Stop for a second and answer honestly.",
                color = Color(0xFFB4BCC8),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (wait > 0) "Take a breath... $wait" else "Okay. Which one is it?",
                color = Amber,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = doing,
                onValueChange = { doing = it },
                label = { Text("Write what you are doing") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onMatters,
                enabled = canAnswer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF0E1116)),
            ) { Text("Something that matters", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onResting,
                enabled = canAnswer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Resting - on purpose", color = Color(0xFFD7DDE5)) }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onWasting,
                enabled = canAnswer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Color(0xFF0E1116)),
            ) { Text("Honestly? Wasting time", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
}
