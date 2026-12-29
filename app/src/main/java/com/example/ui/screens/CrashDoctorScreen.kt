package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ScreenRoute
import com.example.launcher.CrashDiagnosis
import com.example.launcher.DiagnosticSeverity
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun CrashDoctorScreen(
    diagnoses: List<CrashDiagnosis>,
    liveLogs: List<String>,
    onBack: () -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    onClearLogs: () -> Unit
) {
    val c = LocalGopalColors.current
    val criticalCount = diagnoses.count { it.severity == DiagnosticSeverity.CRITICAL }
    val warnCount = diagnoses.count { it.severity == DiagnosticSeverity.WARNING }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Crash Doctor & Diagnostics",
            subtitle = "$criticalCount critical • $warnCount warning(s) • Real log analysis",
            onBack = onBack,
            trailing = {
                NeonOutlineButton("Clear Logs", tint = c.danger, onClick = onClearLogs)
            }
        )

        diagnoses.forEach { d ->
            val tint = when (d.severity) {
                DiagnosticSeverity.CRITICAL -> c.danger
                DiagnosticSeverity.WARNING -> c.warn
                DiagnosticSeverity.OK -> c.accent
            }
            val icon = when (d.severity) {
                DiagnosticSeverity.CRITICAL -> Icons.Filled.Error
                DiagnosticSeverity.WARNING -> Icons.Filled.Warning
                DiagnosticSeverity.OK -> Icons.Filled.CheckCircle
            }
            NeonCard(borderColor = tint, contentPadding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${d.category}: ${d.title}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(d.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (d.evidence.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = c.inputBg,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            d.evidence,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = tint,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Fix: ${d.suggestedFix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    if (d.targetRoute != null) {
                        Spacer(Modifier.width(8.dp))
                        NeonOutlineButton("Open", icon = Icons.Filled.Build, onClick = { onNavigate(d.targetRoute) })
                    }
                }
            }
        }

        NeonCard(contentPadding = PaddingValues(12.dp)) {
            Text("Latest Launch Log (${liveLogs.size})", style = MaterialTheme.typography.titleSmall, color = c.accent)
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = c.inputBg,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val lines = if (liveLogs.isEmpty()) listOf("No launch session log yet — open Game Surface to generate latest.log.") else liveLogs.takeLast(40)
                    lines.forEach { line ->
                        Text(
                            line,
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = when {
                                line.contains("[ERROR/") -> c.danger
                                line.contains("[WARN/") -> c.warn
                                else -> Color(0xFFCFDCD2)
                            }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
