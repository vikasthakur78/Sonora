package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.compose.material3.TextButton
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.switchGoogleAccount
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.GlassSurface
import com.example.ui.components.RealGlassBackdropContainer
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet

@Composable
fun AuthScreen(
    suppressAutoSignIn: Boolean = false,
    onAuthSuccess: () -> Unit,
    onContinueLocal: () -> Unit = {}
) {
    val glass = SonoraTheme.glassColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(suppressAutoSignIn) {
        kotlinx.coroutines.delay(300L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            suppressAutoSignIn = suppressAutoSignIn,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { }
        )
    }

    RealGlassBackdropContainer(
        primaryColor = SonoraCrimson,
        secondaryColor = SonoraViolet
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        tintAlpha = 0.12f,
                        borderHighlight = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        val monoFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                painter = painterResource(id = R.drawable.img_hero_spatial_sound),
                                contentDescription = "Sonora spatial studio art",
                                contentScale = ContentScale.Crop,
                                colorFilter = monoFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                            ArtworkReadabilityScrim(
                                topAlpha = 0.24f,
                                midAlpha = 0.62f,
                                bottomAlpha = 0.96f
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.displaySmall.copy(
                                            fontFamily = SonoraTheme.fonts.display,
                                            fontSize = 42.sp,
                                            lineHeight = 44.sp
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = stringResource(R.string.tagline_spatial).uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = SonoraTheme.fonts.body,
                                            letterSpacing = 1.4.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.08f,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            FeatureHighlightRow(
                                icon = Icons.Rounded.LibraryMusic,
                                tint = SonoraCrimson,
                                title = "Curated Playlists & Local Music",
                                subtitle = "Build playlists, favorite tracks, and play folders directly from your phone."
                            )
                            FeatureHighlightRow(
                                icon = Icons.Rounded.SmartDisplay,
                                tint = OfflineTeal,
                                title = "YouTube Music Streaming",
                                subtitle = "Stream full songs and music videos on YouTube Music with custom Studio Equalizer."
                            )
                            FeatureHighlightRow(
                                icon = Icons.Rounded.GraphicEq,
                                tint = SonoraViolet,
                                title = "Luminous Glass Player",
                                subtitle = "Adaptive ambient gradients and spring-fluid transitions."
                            )
                        }
                    }
                }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (errorMessage != null) {
                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        tintAlpha = 0.14f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFF8A98),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.sign_in_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                )

                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        val launcher = if (suppressAutoSignIn) ::switchGoogleAccount else ::onGoogleSignInClicked
                        launcher(
                            context,
                            credentialManager,
                            scope,
                            {
                                isLoading = false
                                onAuthSuccess()
                            },
                            { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = if (suppressAutoSignIn) {
                                "Choose Google Account"
                            } else {
                                stringResource(R.string.sign_in_with_google)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = onContinueLocal,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("continue_local_button")
                ) {
                    Text(
                        text = "Continue without Sign In",
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    val glass = SonoraTheme.glassColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = glass.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
        }
    }
}
