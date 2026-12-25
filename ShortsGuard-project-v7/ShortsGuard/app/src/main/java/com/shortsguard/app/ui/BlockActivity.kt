package com.shortsguard.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.ui.theme.Coral
import com.shortsguard.app.ui.theme.Mint
import com.shortsguard.app.ui.theme.ShortsGuardTheme
import com.shortsguard.app.util.clock
import com.shortsguard.app.util.humanSpan
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

private const val GAME_PKG = "com.kamagames.blackjack" // Blackjack 21 by Kama Games

private val BOOK_PKGS = listOf(
    "com.google.android.apps.books",
    "com.amazon.kindle",
    "com.kobobooks.android",
    "com.flyersoft.moonreader",
    "com.foobnix.pdf.reader",
    "org.readera",
)

/** The full-screen "Shorts are blocked" window. */
class BlockActivity : ComponentActivity() {

    companion object {
        fun launch(ctx: Context) {
            val i = Intent(ctx, BlockActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            ctx.startActivity(i)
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
                BlockScreen(
                    onHome = { goHome() },
                    onOpenApp = {
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    },
                    onBook = { readBook() },
                    onGame = { playGame() },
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

    private fun launchFirstInstalled(pkgs: List<String>): Boolean {
        for (p in pkgs) {
            val i = packageManager.getLaunchIntentForPackage(p) ?: continue
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(i)
                return true
            } catch (_: Throwable) {
            }
        }
        return false
    }

    private fun openStore(market: String, web: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(market)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
            }
        }
    }

    private fun playGame() {
        if (!launchFirstInstalled(listOf(GAME_PKG))) {
            openStore(
                "market://details?id=$GAME_PKG",
                "https://play.google.com/store/apps/details?id=$GAME_PKG",
            )
        }
        finish()
    }

    private fun readBook() {
        if (!launchFirstInstalled(BOOK_PKGS)) {
            openStore(
                "market://search?q=ebook%20reader&c=apps",
                "https://play.google.com/store/search?q=ebook%20reader&c=apps",
            )
        }
        finish()
    }
}

private val kindWords = listOf(
    "Boredom is where your best ideas start.",
    "You came for one video. That was a while ago.",
    "Look up. The real world is still there.",
    "Text a friend. Stretch. Drink some water.",
    "Future you will thank you for this pause.",
)

private fun appIcon(ctx: Context, pkgs: List<String>): ImageBitmap? {
    for (p in pkgs) {
        try {
            return ctx.packageManager.getApplicationIcon(p).toBitmap(160, 160).asImageBitmap()
        } catch (_: Throwable) {
        }
    }
    return null
}

private fun isInstalled(ctx: Context, pkgs: List<String>): Boolean =
    pkgs.any { ctx.packageManager.getLaunchIntentForPackage(it) != null }

@Composable
fun BlockScreen(onHome: () -> Unit, onOpenApp: () -> Unit, onBook: () -> Unit, onGame: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { GuardStore.get(ctx) }
    val ticker = remember {
        flow {
            while (true) {
                emit(store.snapshot())
                delay(500L)
            }
        }
    }
    val snap by ticker.collectAsStateWithLifecycle(initialValue = store.snapshot())
    val words = remember { kindWords.random() }
    val gameIcon = remember { appIcon(ctx, listOf(GAME_PKG)) }
    val gameInstalled = remember { isInstalled(ctx, listOf(GAME_PKG)) }
    val bookIcon = remember { appIcon(ctx, BOOK_PKGS) }
    val bookInstalled = remember { isInstalled(ctx, BOOK_PKGS) }

    BackHandler(onBack = onHome)

    val blocked = snap.blocked
    val accent = if (blocked) Coral else Mint

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (blocked) Color(0xFF2A1219) else Color(0xFF0F2A24),
                        Color(0xFF0E1116),
                    )
                )
            )
            .systemBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            StatusPill(if (blocked) "SHORTS BLOCKED" else "UNLOCKED", accent)
            Spacer(Modifier.height(20.dp))

            RingGauge(
                progress = if (blocked) snap.blockRemainingMs.toFloat() / snap.blockTotalMs else 1f,
                color = accent,
                modifier = Modifier.size(230.dp),
                strokeWidth = 14.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        if (blocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (blocked) clock(snap.blockRemainingMs / 1000) else "Free",
                        color = Color.White,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 40.sp,
                        ),
                    )
                    Text(
                        if (blocked) "until unlock" else "fresh round",
                        color = Color(0xFF9AA4B2),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                if (blocked) "Time's up for short videos" else "You're good to go",
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (blocked) {
                    "Shorts, Reels and similar feeds are locked for ${humanSpan(snap.blockTotalMs / 1000)}. " +
                        "Tap a Shorts icon and ShortsGuard will walk you back out."
                } else {
                    "The block is over and a new round has started with ${humanSpan(snap.freeSec)} of free time. Use it wisely."
                },
                color = Color(0xFFB4BCC8),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            if (blocked) {
                Spacer(Modifier.height(22.dp))
                Text(
                    "Spend the time better:",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OptionCard(
                        title = "Read a book",
                        sub = if (bookInstalled) "Open your reader" else "Get a reader app",
                        icon = bookIcon,
                        fallback = Icons.Rounded.Book,
                        modifier = Modifier.weight(1f),
                        onClick = onBook,
                    )
                    OptionCard(
                        title = "Play Blackjack",
                        sub = if (gameInstalled) "Kama Games" else "Get it on Play Store",
                        icon = gameIcon,
                        fallback = Icons.Rounded.SportsEsports,
                        modifier = Modifier.weight(1f),
                        onClick = onGame,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(14.dp)
            ) {
                Text(
                    words,
                    color = Color(0xFFD7DDE5),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color(0xFF0E1116),
                ),
            ) {
                Text(
                    if (blocked) "Take me home" else "Close",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenApp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("See my stats", color = Color(0xFFD7DDE5))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun OptionCard(
    title: String,
    sub: String,
    icon: ImageBitmap?,
    fallback: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = title,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
        } else {
            Box(
                Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Mint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(fallback, contentDescription = title, tint = Mint, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            sub,
            color = Color(0xFF9AA4B2),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}
