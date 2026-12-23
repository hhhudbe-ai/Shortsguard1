package com.shortsguard.app.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortsguard.app.data.ShortApp
import com.shortsguard.app.data.SupportedApps
import com.shortsguard.app.ui.theme.Amber
import com.shortsguard.app.ui.theme.Coral
import com.shortsguard.app.ui.theme.Mint

private fun accentFor(app: ShortApp): Color = when (app.id) {
    "youtube" -> Color(0xFFFF4D4D)
    "instagram" -> Color(0xFFD65BFF)
    "facebook" -> Color(0xFF4C8DFF)
    "tiktok" -> Color(0xFF38E8E0)
    else -> Amber
}

@Composable
fun AppsScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Protected apps",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "These apps are always guarded and the switches are gone on purpose, so protection can't be turned off on impulse. Normal videos, search and comments keep working.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        items(SupportedApps.all, key = { it.id }) { app ->
            val installed = remember(app.id) {
                app.pkgs.any { pkg ->
                    try {
                        ctx.packageManager.getPackageInfo(pkg, 0)
                        true
                    } catch (_: PackageManager.NameNotFoundException) {
                        false
                    }
                }
            }
            AppRow(app, installed)
        }
    }
}

@Composable
private fun AppRow(app: ShortApp, installed: Boolean) {
    val accent = accentFor(app)
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp)
            .alpha(if (installed) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                app.label.first().toString(),
                color = accent,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                app.blocks,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!installed) {
                Text("Not installed", style = MaterialTheme.typography.labelSmall, color = Coral)
            } else if (app.experimental) {
                Text("Experimental", style = MaterialTheme.typography.labelSmall, color = Amber)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Rounded.Lock,
            contentDescription = "Always on",
            tint = Mint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "Always on",
            style = MaterialTheme.typography.labelMedium,
            color = Mint,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
