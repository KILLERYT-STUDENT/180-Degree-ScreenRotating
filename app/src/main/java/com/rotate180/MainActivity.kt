package com.rotate180

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.rotate180.ui.theme.*

class MainActivity : ComponentActivity() {

    // Request notification permission on Android 13+ (needed for foreground service notification)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* no-op: service works regardless, notification just might be hidden */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ask for notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            Rotate180Theme {
                RotateScreen()
            }
        }
    }
}

@Composable
fun RotateScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isRotated by remember { mutableStateOf(
        RotationManager.isRotated180(context) || RotationService.isActive
    ) }
    var hasWritePermission by remember { mutableStateOf(RotationManager.hasWriteSettingsPermission(context)) }
    var hasOverlayPermission by remember { mutableStateOf(RotationManager.hasOverlayPermission(context)) }

    // Re-check permission and state when app resumes (user may return from settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasWritePermission = RotationManager.hasWriteSettingsPermission(context)
                hasOverlayPermission = RotationManager.hasOverlayPermission(context)
                isRotated = RotationManager.isRotated180(context) || RotationService.isActive
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Animate the button rotation icon
    val rotationAngle by animateFloatAsState(
        targetValue = if (isRotated) 180f else 0f,
        animationSpec = tween(durationMillis = 600, easing = EaseInOutCubic),
        label = "rotation"
    )

    // Animate glow color
    val glowColor by animateColorAsState(
        targetValue = if (isRotated) GlowGreen else GlowPurple,
        animationSpec = tween(durationMillis = 400),
        label = "glow"
    )

    // Pulsing animation for the ring
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkBackground, DarkSurface, DarkBackground)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            // App Title
            Text(
                text = "180°",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Black,
                    brush = Brush.linearGradient(
                        colors = listOf(PrimaryPurple, PrimaryBlue)
                    )
                )
            )

            Text(
                text = "ROTATE",
                style = MaterialTheme.typography.headlineMedium.copy(
                    letterSpacing = 8.sp,
                    color = TextSecondary
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Flip your screen upside down\nfor comfortable charging & scrolling",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(48.dp))

            // Permission warning card (only if no permission)
            if (!hasWritePermission || !hasOverlayPermission) {
                PermissionCard(
                    title = if (!hasWritePermission) "⚠️ Write Settings Required" else "⚠️ Display Over Other Apps Required",
                    description = if (!hasWritePermission) {
                        "This app needs permission to modify system settings to change screen rotation."
                    } else {
                        "This app needs overlay permission to force 180° rotation when you are in other apps like YouTube."
                    },
                    onGrantClick = {
                        if (!hasWritePermission) {
                            RotationManager.requestWriteSettingsPermission(context)
                        } else {
                            RotationManager.requestOverlayPermission(context)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(32.dp))
            }

            // The Big Toggle Button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(220.dp)
            ) {
                // Outer pulsing ring
                Canvas(
                    modifier = Modifier
                        .size((220 * pulseScale).dp)
                ) {
                    drawCircle(
                        color = glowColor,
                        radius = size.minDimension / 2,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Inner glow circle
                Canvas(
                    modifier = Modifier.size(200.dp)
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.3f),
                                Color.Transparent
                            )
                        ),
                        radius = size.minDimension / 2
                    )
                }

                // Main circular button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(180.dp)
                        .shadow(
                            elevation = 20.dp,
                            shape = CircleShape,
                            ambientColor = if (isRotated) AccentGreen else PrimaryPurple,
                            spotColor = if (isRotated) AccentGreen else PrimaryPurple
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = if (isRotated) {
                                    listOf(AccentGreen.copy(alpha = 0.8f), AccentGreen.copy(alpha = 0.4f))
                                } else {
                                    listOf(PrimaryPurple.copy(alpha = 0.8f), PrimaryBlue.copy(alpha = 0.6f))
                                }
                            )
                        )
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                colors = if (isRotated) {
                                    listOf(AccentGreen, AccentGreen.copy(alpha = 0.3f))
                                } else {
                                    listOf(PrimaryPurple, PrimaryBlue.copy(alpha = 0.3f))
                                }
                            ),
                            shape = CircleShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (hasWritePermission && hasOverlayPermission) {
                                if (isRotated) {
                                    // Stop the service → it will reset rotation in onDestroy
                                    RotationService.stop(context)
                                    RotationManager.resetRotation(context)
                                    isRotated = false
                                } else {
                                    // Start the foreground service to keep rotation alive
                                    RotationService.start(context)
                                    isRotated = true
                                }
                            } else {
                                if (!hasWritePermission) {
                                    RotationManager.requestWriteSettingsPermission(context)
                                } else {
                                    RotationManager.requestOverlayPermission(context)
                                }
                            }
                        }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Rotating arrow icon (text-based)
                        Text(
                            text = "⟳",
                            fontSize = 48.sp,
                            color = TextPrimary,
                            modifier = Modifier.rotate(rotationAngle)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = if (isRotated) "RESET" else "ROTATE",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                letterSpacing = 3.sp
                            ),
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Status indicator
            StatusChip(isRotated = isRotated)

            Spacer(modifier = Modifier.height(48.dp))

            // Footer hint
            Text(
                text = if (isRotated) {
                    "🔌 Now flip your phone & charge!"
                } else {
                    "Tap the button to rotate 180°"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isRotated) AccentGreen else TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun StatusChip(isRotated: Boolean) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isRotated) AccentGreen.copy(alpha = 0.15f) else DarkCard,
        animationSpec = tween(400),
        label = "chipBg"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isRotated) AccentGreen.copy(alpha = 0.5f) else PrimaryPurple.copy(alpha = 0.3f),
        animationSpec = tween(400),
        label = "chipBorder"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(50)
            )
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        // Status dot
        Canvas(modifier = Modifier.size(10.dp)) {
            drawCircle(
                color = if (isRotated) AccentGreen else TextMuted
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = if (isRotated) "Rotated 180°" else "Normal",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold,
                color = if (isRotated) AccentGreen else TextSecondary
            )
        )
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    onGrantClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = AccentAmber.copy(alpha = 0.1f)
        ),
        border = CardDefaults.outlinedCardBorder().let {
            androidx.compose.foundation.BorderStroke(1.dp, AccentAmber.copy(alpha = 0.3f))
        }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = AccentAmber,
                    fontSize = 16.sp
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentAmber,
                    contentColor = DarkBackground
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Grant Permission",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
