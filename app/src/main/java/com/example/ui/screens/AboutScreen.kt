package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DeviceTelemetry
import com.example.ui.components.BrandFooterBanner
import com.example.ui.components.NeonCard
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun AboutScreen(
    telemetry: DeviceTelemetry,
    onBack: () -> Unit
) {
    val c = LocalGopalColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "About & Credits",
            subtitle = "GOPAL GAME'S v1.0.0 — Play Beyond Limits",
            onBack = onBack
        )

        BrandFooterBanner(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )

        NeonCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_gopal_logo_1798360469085),
                    contentDescription = "GOPAL GAME'S Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.5.dp, c.accent, RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("GOPAL GAME'S", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Version 1.0.0 • Android Java Edition Launcher", style = MaterialTheme.typography.bodySmall, color = c.accent)
                    Text("Engineered for smooth 4GB+ RAM performance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        NeonCard(contentPadding = PaddingValues(14.dp)) {
            Text("Upstream Open-Source Foundations & Licenses", style = MaterialTheme.typography.titleMedium, color = c.accent)
            Spacer(Modifier.height(6.dp))
            CreditLine("PojavLauncher", "LGPL-3.0 • github.com/PojavLauncherTeam/PojavLauncher")
            CreditLine("Amethyst-Android", "LGPL-3.0 • github.com/AngelAuraMC/Amethyst-Android")
            CreditLine("Mojang Version Manifest", "Official public metadata (piston-meta.mojang.com)")
            CreditLine("Modrinth API v2", "Open catalog for mods, modpacks, textures & shaders")
            CreditLine("Fabric & Quilt Meta", "Official loader metadata APIs")
            Spacer(Modifier.height(6.dp))
            Text(
                "GOPAL GAME'S does not distribute copyrighted Minecraft game binaries or assets. Users obtain game files legitimately via official Mojang/Microsoft channels.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        NeonCard(contentPadding = PaddingValues(14.dp)) {
            Text("Device Snapshot", style = MaterialTheme.typography.titleMedium, color = c.accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "${telemetry.deviceModel} • ${telemetry.androidVersionLabel}\nABI: ${telemetry.primaryAbi} • RAM: ${telemetry.totalRamMb} MB • GLES: ${telemetry.glEsVersion} • Vulkan: ${telemetry.vulkanVersion}",
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun CreditLine(name: String, detail: String) {
    Column(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(detail, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
