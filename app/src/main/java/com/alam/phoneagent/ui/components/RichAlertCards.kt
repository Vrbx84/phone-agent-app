package com.alam.phoneagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================
// RichAlertCard — Safety warnings, permission requests, integrity status
// ============================================================

// Inline color constants to avoid duplicate symbol conflicts across theme files
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_StopRed = Color(0xFFEF4444)
val AG_SafeGreen = Color(0xFF10B981)
val AG_InfoBlue = Color(0xFF3B82F6)
val AG_AccentViolet = Color(0xFF8B5CF6)
val AG_BgSurfaceSoft = Color(0x9916213C)
val AG_Border = Color(0xFF1E293B)
val AG_CardDark = Color(0xFF0F172A)
val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_TextOnAccent = Color.Black

@Composable
fun RichAlertCard(
    title: String,
    message: String,
    alertType: AlertType = AlertType.Info,
    primaryAction: (() -> Unit)? = null,
    secondaryAction: (() -> Unit)? = null,
    showDismiss: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = when (alertType) {
        AlertType.Warning -> AlertColors(AG_WarnAmber.copy(alpha = 0.15f), AG_WarnAmber, AG_WarnAmber, "⚠")
        AlertType.Error -> AlertColors(AG_StopRed.copy(alpha = 0.15f), AG_StopRed, AG_StopRed, "✕")
        AlertType.Success -> AlertColors(AG_SafeGreen.copy(alpha = 0.15f), AG_SafeGreen, AG_SafeGreen, "✓")
        AlertType.Info -> AlertColors(AG_InfoBlue.copy(alpha = 0.15f), AG_InfoBlue, AG_InfoBlue, "ℹ")
        AlertType.Security -> AlertColors(AG_AccentViolet.copy(alpha = 0.15f), AG_AccentViolet, AG_AccentViolet, "🔒")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AG_CardDark)
            .border(
                1.5.dp,
                colors.borderColor.copy(alpha = 0.72f),
                RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
        ) {
            // Header row with icon and title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = colors.iconText,
                        color = colors.iconColor,
                        fontSize = 20.sp
                    )
                    Text(
                        text = title,
                        color = AG_TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (showDismiss && onDismiss != null) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "✕", color = AG_TextMuted, fontSize = 14.sp)
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = message,
                color = AG_TextSecondary,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (secondaryAction != null) {
                    TextButton(
                        onClick = secondaryAction,
                        colors = androidx.compose.material3.TextButtonDefaults.textButtonColors(
                            contentColor = AG_TextMuted
                        )
                    ) {
                        Text(text = "Skip", color = AG_TextMuted, fontSize = 12.sp)
                    }
                }
                if (primaryAction != null) {
                    androidx.compose.material3.Button(
                        onClick = primaryAction,
                        shape = RoundedCornerShape(999.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = colors.borderColor,
                            contentColor = AG_TextOnAccent
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 16.dp, vertical = 8.dp
                        )
                    ) {
                        Text(text = "Allow", color = AG_TextOnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================
// CountdownAlertCard — Alert with auto-deny countdown (75s policy gate)
// ============================================================

@Composable
fun CountdownAlertCard(
    title: String,
    message: String,
    secondsLeft: Long,
    onAllow: (() -> Unit)? = null,
    onDeny: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AG_CardDark)
            .border(
                1.5.dp,
                AG_WarnAmber.copy(alpha = 0.72f),
                RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "⏳",
                        color = AG_WarnAmber,
                        fontSize = 20.sp
                    )
                    Column {
                        Text(
                            text = title,
                            color = AG_TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Auto-denies in ${secondsLeft}s",
                            color = AG_WarnAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = message,
                color = AG_TextSecondary,
                fontSize = 13.sp
            )

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = { onDeny?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = AG_BgSurfaceSoft,
                        contentColor = AG_TextMuted
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                ) {
                    Text(text = "Deny", color = AG_TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                androidx.compose.material3.Button(
                    onClick = { onAllow?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = AG_WarnAmber,
                        contentColor = AG_TextOnAccent
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 8.dp
                    )
                ) {
                    Text(text = "Allow", color = AG_TextOnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================
// IntegrityStatusCard — Device/app integrity status like Play Integrity
// ============================================================

@Composable
fun IntegrityStatusCard(
    deviceIntegrity: Boolean,
    appIntegrity: Boolean,
    accountIntegrity: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AG_CardDark)
            .border(
                1.dp,
                AG_AccentViolet.copy(alpha = 0.72f),
                RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
        ) {
            Text(
                text = "Integrity Status",
                color = AG_TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))

            IntegrityRow(
                label = "Device Integrity",
                passed = deviceIntegrity,
                detail = if (deviceIntegrity) "Bootloader locked, no root detected" else "Root or unlocked bootloader detected"
            )
            IntegrityRow(
                label = "App Integrity",
                passed = appIntegrity,
                detail = if (appIntegrity) "APK signature verified" else "APK signature mismatch"
            )
            IntegrityRow(
                label = "Account Integrity",
                passed = accountIntegrity,
                detail = if (accountIntegrity) "Valid Google account" else "Account verification failed"
            )

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            val allPassed = deviceIntegrity && appIntegrity && accountIntegrity
            StatusPill(
                text = if (allPassed) "ALL CHECKS PASSED" else "INTEGRITY ISSUES DETECTED",
                color = if (allPassed) AG_SafeGreen else AG_WarnAmber
            )
        }
    }
}

@Composable
private fun IntegrityRow(label: String, passed: Boolean, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = label,
                color = AG_TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = detail,
                color = AG_TextMuted,
                fontSize = 11.sp
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (passed) AG_SafeGreen else AG_StopRed)
        )
    }
}

// ============================================================
// AlertType enum
// ============================================================

enum class AlertType {
    Info, Warning, Error, Success, Security
}

// ============================================================
// AlertColors data class (replaces Pair destructuring)
// ============================================================

data class AlertColors(
    val bgColor: Color,
    val borderColor: Color,
    val iconColor: Color,
    val iconText: String
)
