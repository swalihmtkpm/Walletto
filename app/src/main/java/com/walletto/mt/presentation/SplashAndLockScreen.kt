package com.walletto.mt.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoLogoMark
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.security.SecurityManager
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.82f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, animationSpec = tween(420))
        delay(650)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A2D22),
                        WallettoColors.MainBackgroundDark,
                        Color(0xFF0A100D)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WallettoLogoMark(
                size = 104.dp,
                modifier = Modifier.scale(scale.value)
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Wallettoᵐᵗ",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alpha(alpha.value)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = LocalAppStrings.current.tagline,
                style = MaterialTheme.typography.labelMedium,
                color = WallettoColors.PrimaryGreenBright,
                letterSpacing = 2.2.sp,
                modifier = Modifier.alpha(alpha.value)
            )
        }
    }
}

@Composable
fun PinLockScreen(
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        if (SecurityManager.canUseBiometric(context)) {
            SecurityManager.authenticateBiometric(
                activity = activity,
                onSuccess = onBiometricUnlocked,
                onError = { errorMsg = it }
            )
        }
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) triggerBiometric()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(36.dp))
            WallettoLogoMark(size = 64.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = s.unlockWalletto,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorMsg ?: s.enterPinPrompt,
                style = MaterialTheme.typography.bodyMedium,
                color = if (errorMsg != null) WallettoColors.NegativeRed else WallettoThemeTokens.colors.secondaryText
            )
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { idx ->
                    val filled = idx < entered.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) WallettoColors.PrimaryGreen else Color.Transparent)
                            .border(2.dp, WallettoColors.PrimaryGreen, CircleShape)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BIO", "0", "DEL")
            )
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    row.forEach { key ->
                        PinKeyButton(
                            key = key,
                            showBiometric = biometricEnabled,
                            onClick = {
                                when (key) {
                                    "BIO" -> if (biometricEnabled) triggerBiometric()
                                    "DEL" -> if (entered.isNotEmpty()) {
                                        entered = entered.dropLast(1)
                                        errorMsg = null
                                    }
                                    else -> {
                                        if (entered.length < 4) {
                                            entered += key
                                            errorMsg = null
                                            if (entered.length == 4) {
                                                if (!onVerifyPin(entered)) {
                                                    errorMsg = s.incorrectPin
                                                    entered = ""
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
            if (biometricEnabled) {
                TextButton(onClick = { triggerBiometric() }) {
                    Text(s.useBiometrics, color = WallettoColors.PrimaryGreen)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PinKeyButton(
    key: String,
    showBiometric: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(
                if (key == "BIO" && !showBiometric) Color.Transparent
                else WallettoThemeTokens.colors.cardBackground
            )
            .border(
                width = if (key == "BIO" && !showBiometric) 0.dp else 1.dp,
                color = WallettoThemeTokens.colors.border,
                shape = CircleShape
            )
            .clickable(enabled = !(key == "BIO" && !showBiometric), onClick = onClick)
            .testTag("pin_key_$key"),
        contentAlignment = Alignment.Center
    ) {
        when (key) {
            "DEL" -> Icon(
                Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Backspace",
                tint = MaterialTheme.colorScheme.onSurface
            )
            "BIO" -> if (showBiometric) {
                Icon(
                    Icons.Filled.Fingerprint,
                    contentDescription = "Biometric unlock",
                    tint = WallettoColors.PrimaryGreen,
                    modifier = Modifier.size(30.dp)
                )
            }
            else -> Text(
                text = key,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
