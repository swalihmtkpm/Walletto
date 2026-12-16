package com.walletto.mt.presentation.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.auth.AuthManager
import com.walletto.mt.core.auth.GoogleSignInOutcome
import com.walletto.mt.core.auth.SignedInGoogleUser
import com.walletto.mt.core.auth.SigningDiagnostics
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoLogoMark
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import kotlinx.coroutines.launch

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthWelcomeScreen(
    onGoogleSignInSuccess: (SignedInGoogleUser) -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var signingDiag by remember { mutableStateOf<SigningDiagnostics?>(null) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A140E),
                        Color(0xFF101914),
                        Color(0xFF0D0D0D)
                    )
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            WallettoLogoMark(size = 88.dp)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Wallettoᵐᵗ",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = s.tagline,
                    style = MaterialTheme.typography.labelMedium,
                    color = WallettoColors.PrimaryGreenBright,
                    letterSpacing = 1.6.sp
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1F3026).copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color(0xFF293A30))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AuthFeatureBullet(
                        icon = Icons.Filled.OfflineBolt,
                        title = s.authOfflineTitle,
                        subtitle = s.authOfflineSub
                    )
                    AuthFeatureBullet(
                        icon = Icons.Filled.CloudDone,
                        title = s.authCloudTitle,
                        subtitle = s.authCloudSub
                    )
                    AuthFeatureBullet(
                        icon = Icons.Filled.Lock,
                        title = s.authIsolationTitle,
                        subtitle = s.authIsolationSub
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = WallettoColors.NegativeRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WallettoColors.NegativeRed.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4AB)
                        )
                        signingDiag?.let { diag ->
                            Text(
                                text = "Package: ${diag.packageName}\nSHA-1: ${diag.sha1}\nSHA-256: ${diag.sha256}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE0ECE5)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(diag.sha1))
                                        copiedLabel = "SHA-1 copied"
                                    },
                                    border = BorderStroke(1.dp, WallettoColors.PrimaryGreenBright.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("welcome_copy_sha1_btn")
                                ) {
                                    Text("Copy SHA-1", fontSize = 12.sp, color = WallettoColors.PrimaryGreenBright)
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(diag.sha256))
                                        copiedLabel = "SHA-256 copied"
                                    },
                                    border = BorderStroke(1.dp, WallettoColors.PrimaryGreenBright.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("welcome_copy_sha256_btn")
                                ) {
                                    Text("Copy SHA-256", fontSize = 12.sp, color = WallettoColors.PrimaryGreenBright)
                                }
                            }
                            if (copiedLabel != null) {
                                Text(
                                    text = "$copiedLabel — paste in Firebase Console -> Project Settings -> com.walletto.mt -> Add fingerprint.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WallettoColors.PrimaryGreenBright
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        errorMessage = "Unable to launch Google Sign-In from this context."
                        return@Button
                    }
                    isSigningIn = true
                    errorMessage = null
                    signingDiag = null
                    copiedLabel = null
                    scope.launch {
                        try {
                            when (val outcome = AuthManager.signInInteractive(activity)) {
                                is GoogleSignInOutcome.Success -> onGoogleSignInSuccess(outcome.user)
                                GoogleSignInOutcome.Cancelled -> {
                                    errorMessage = "Google Sign-In was cancelled. Tap \"Sign in with Google via Browser\" below if your device has no Google account signed in."
                                }
                                is GoogleSignInOutcome.Error -> {
                                    errorMessage = outcome.message
                                    signingDiag = outcome.signingDiagnostics
                                }
                            }
                        } finally {
                            isSigningIn = false
                        }
                    }
                },
                enabled = !isSigningIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WallettoColors.PrimaryGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("sign_in_google_btn")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(s.signingInWithGoogle, fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = s.signInWithGoogle)
                    Spacer(Modifier.width(10.dp))
                    Text(s.signInWithGoogle, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        errorMessage = "Unable to launch Google Sign-In from this context."
                        return@OutlinedButton
                    }
                    isSigningIn = true
                    errorMessage = null
                    signingDiag = null
                    copiedLabel = null
                    scope.launch {
                        try {
                            when (val outcome = AuthManager.signInWithGoogleProvider(activity)) {
                                is GoogleSignInOutcome.Success -> onGoogleSignInSuccess(outcome.user)
                                GoogleSignInOutcome.Cancelled -> {
                                    errorMessage = "Google Sign-In was cancelled. You can retry or continue as Guest."
                                }
                                is GoogleSignInOutcome.Error -> {
                                    errorMessage = outcome.message
                                    signingDiag = outcome.signingDiagnostics
                                }
                            }
                        } finally {
                            isSigningIn = false
                        }
                    }
                },
                enabled = !isSigningIn,
                border = BorderStroke(1.dp, WallettoColors.PrimaryGreen.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_in_google_browser_btn")
            ) {
                Text(
                    text = "Sign in with Google via Browser",
                    color = WallettoColors.PrimaryGreenBright,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onContinueAsGuest,
                enabled = !isSigningIn,
                border = BorderStroke(1.dp, Color(0xFF293A30)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("continue_guest_btn")
            ) {
                Icon(
                    Icons.Filled.PersonOutline,
                    contentDescription = s.continueAsGuest,
                    tint = Color(0xFFD5E2DA)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = s.continueAsGuest,
                    color = Color(0xFFD5E2DA),
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = s.guestModeNote,
                style = MaterialTheme.typography.bodySmall,
                color = WallettoThemeTokens.colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AuthFeatureBullet(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(WallettoColors.PrimaryGreen.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = WallettoColors.PrimaryGreenBright, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFAAB5AE))
        }
    }
}
