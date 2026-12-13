package app.sshnell.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sshnell.billing.Pro
import app.sshnell.billing.ProFeature
import app.sshnell.ui.theme.Brand

@Composable
fun ProBadgeIcon(size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Brand.Mint),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Bolt, null, tint = Brand.Ink, modifier = Modifier.size((size * 0.6f).dp)) }
}

@Composable
private fun ProFeatureList() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ProFeature.entries.forEach { f ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.CheckCircle, null, tint = Brand.Mint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(f.title, fontWeight = FontWeight.SemiBold)
                    Text(f.description, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.CheckCircle, null, tint = Brand.Mint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
            Spacer(Modifier.width(8.dp))
            Text("A small one-time fee. No subscription.", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Settings card: current tier, upgrade and restore. */
@Composable
fun ProCard() {
    val pro by Pro.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brand.Mint.copy(alpha = 0.10f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProBadgeIcon(36)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (pro.isPro) "SSHnell Pro" else "SSHnell Free", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (pro.isPro) "Thank you for supporting SSHnell! Every future Pro feature is yours."
                    else if (pro.pending) "Purchase pending. Pro unlocks when payment completes."
                    else "Everything is free: unlimited connections, split screen and widgets.",
                    color = Brand.Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (!pro.isPro) {
            ProFeatureList()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { activity?.let { Pro.purchase(it) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Mint, contentColor = Brand.Ink),
                ) { Text(pro.price?.let { "Get Pro · $it" } ?: "Get Pro") }
                TextButton(onClick = { Pro.refreshPurchases() }) { Text("Restore purchase") }
            }
        }
        pro.message?.let { Text(it, color = Brand.Amber, style = MaterialTheme.typography.bodySmall) }
    }
}
