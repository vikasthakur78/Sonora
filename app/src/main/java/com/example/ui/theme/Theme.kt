package com.example.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.model.AppFontStyle
import com.example.model.GlassStyle

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

@Immutable
data class SonoraGlassColors(
    val isDark: Boolean,
    val isLiquid: Boolean,
    val canvas: Color,
    val surface: Color,
    val elevated: Color,
    val glassContainer: Color,
    val glassBorderBright: Color,
    val glassBorderSoft: Color,
    val chipFill: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val overlayScrim: Color,
    val navIndicator: Color,
    val artworkScrimTop: Color,
    val artworkScrimMid: Color,
    val artworkScrimBottom: Color,
    val artworkBadgeBackdrop: Color,
    val liquidTrackFill: Color,
    val liquidThumbFill: Color,
    val liquidThumbGlow: Color
) {
    fun sheenTop(tintAlpha: Float): Color = when {
        isDark && isLiquid -> Color.White.copy(alpha = (tintAlpha * 0.65f + 0.06f).coerceIn(0.04f, 0.28f))
        isDark -> Color.White.copy(alpha = (tintAlpha * 0.85f + 0.03f).coerceIn(0.02f, 0.34f))
        isLiquid -> Color.White.copy(alpha = (0.76f + tintAlpha * 0.65f).coerceIn(0.62f, 0.98f))
        else -> Color.White.copy(alpha = (0.70f + tintAlpha * 0.75f).coerceIn(0.55f, 0.96f))
    }

    fun sheenBottom(tintAlpha: Float): Color = when {
        isDark && isLiquid -> Color.White.copy(alpha = (tintAlpha * 0.16f).coerceIn(0f, 0.10f))
        isDark -> Color.White.copy(alpha = (tintAlpha * 0.38f).coerceIn(0f, 0.22f))
        isLiquid -> Color.White.copy(alpha = (0.52f + tintAlpha * 0.30f).coerceIn(0.40f, 0.86f))
        else -> Color.White.copy(alpha = (0.48f + tintAlpha * 0.40f).coerceIn(0.35f, 0.86f))
    }
}

private val SimpleDarkGlassColors = SonoraGlassColors(
    isDark = true,
    isLiquid = false,
    canvas = ObsidianCanvas,
    surface = ObsidianSurface,
    elevated = ObsidianElevated,
    glassContainer = Color(0xDE1B1C2B),
    glassBorderBright = Color(0x66FFFFFF),
    glassBorderSoft = Color(0x3DFFFFFF),
    chipFill = Color(0x32FFFFFF),
    divider = Color(0x22FFFFFF),
    textPrimary = TextPrimary,
    textSecondary = Color(0xFFD6D8E8),
    textTertiary = Color(0xFF9EA2B8),
    overlayScrim = Color(0xB804040A),
    navIndicator = Color(0x47FA243C),
    artworkScrimTop = Color(0x3306060C),
    artworkScrimMid = Color(0xAD07070E),
    artworkScrimBottom = Color(0xF406060C),
    artworkBadgeBackdrop = Color(0xDE0A0A14),
    liquidTrackFill = Color(0xFF222436),
    liquidThumbFill = Color(0xFF404460),
    liquidThumbGlow = Color(0x78FFFFFF)
)

private val LiquidDarkGlassColors = SonoraGlassColors(
    isDark = true,
    isLiquid = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF060608),
    elevated = Color(0xCC111117),
    glassContainer = Color(0x4712131A),
    glassBorderBright = Color(0xD9FFFFFF),
    glassBorderSoft = Color(0x66FFFFFF),
    chipFill = Color(0x2BFFFFFF),
    divider = Color(0x26FFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE2E3EA),
    textTertiary = Color(0xFFA6A8B6),
    overlayScrim = Color(0xCC000000),
    navIndicator = Color(0x4DFFFFFF),
    artworkScrimTop = Color(0x2B000000),
    artworkScrimMid = Color(0xA8030305),
    artworkScrimBottom = Color(0xF5000000),
    artworkBadgeBackdrop = Color(0xE0060608),
    liquidTrackFill = Color(0x9E14151C),
    liquidThumbFill = Color(0xCC353744),
    liquidThumbGlow = Color(0xE0FFFFFF)
)

private val SimpleLightGlassColors = SonoraGlassColors(
    isDark = false,
    isLiquid = false,
    canvas = PearlCanvas,
    surface = PearlSurface,
    elevated = PearlElevated,
    glassContainer = Color(0xDEFFFFFF),
    glassBorderBright = Color(0xF2FFFFFF),
    glassBorderSoft = Color(0x2E0F172A),
    chipFill = Color(0x160F172A),
    divider = Color(0x1C0F172A),
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    overlayScrim = Color(0x7A12131D),
    navIndicator = Color(0x22FA243C),
    artworkScrimTop = Color(0x2E06060C),
    artworkScrimMid = Color(0xA607070E),
    artworkScrimBottom = Color(0xF206060C),
    artworkBadgeBackdrop = Color(0xDE0A0A14),
    liquidTrackFill = Color(0xFFE2E6F2),
    liquidThumbFill = Color(0xFFFFFFFF),
    liquidThumbGlow = Color(0xFFFFFFFF)
)

private val LiquidLightGlassColors = SonoraGlassColors(
    isDark = false,
    isLiquid = true,
    canvas = Color(0xFFEEF1F9),
    surface = Color(0xFFFDFEFF),
    elevated = Color(0xDDF7F9FE),
    glassContainer = Color(0x5CEAF0FC),
    glassBorderBright = Color(0xFFFFFFFF),
    glassBorderSoft = Color(0x521E293B),
    chipFill = Color(0x1A0F172A),
    divider = Color(0x220F172A),
    textPrimary = Color(0xFF0E111C),
    textSecondary = Color(0xFF474C63),
    textTertiary = Color(0xFF757B92),
    overlayScrim = Color(0x88101320),
    navIndicator = Color(0x260F172A),
    artworkScrimTop = Color(0x2B06060C),
    artworkScrimMid = Color(0xA307070E),
    artworkScrimBottom = Color(0xF206060C),
    artworkBadgeBackdrop = Color(0xDE0A0A14),
    liquidTrackFill = Color(0xA8DCE3F5),
    liquidThumbFill = Color(0xE8FFFFFF),
    liquidThumbGlow = Color(0xFFFFFFFF)
)

val LocalSonoraGlassColors = staticCompositionLocalOf { LiquidDarkGlassColors }
val LocalSonoraHapticsEnabled = staticCompositionLocalOf { true }
val LocalSonoraReduceMotion = staticCompositionLocalOf { false }
val LocalSonoraArtistAlbumArtEnabled = staticCompositionLocalOf { true }
val LocalSonoraFontSet = staticCompositionLocalOf { DefaultSonoraFontSet }

object SonoraTheme {
    val glassColors: SonoraGlassColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSonoraGlassColors.current

    val fonts: SonoraFontSet
        @Composable
        @ReadOnlyComposable
        get() = LocalSonoraFontSet.current
}

private val SonoraDarkColorScheme = darkColorScheme(
    primary = SonoraCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C0A18),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = SonoraViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2D1B5E),
    onSecondaryContainer = Color(0xFFE5DEFF),
    tertiary = SonoraCyan,
    onTertiary = Color(0xFF002730),
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianCard,
    outline = GlassBorderSoft,
    outlineVariant = Color(0x14FFFFFF)
)

private val SonoraLightColorScheme = lightColorScheme(
    primary = SonoraCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9DE),
    onPrimaryContainer = Color(0xFF40000D),
    secondary = SonoraViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E2FF),
    onSecondaryContainer = Color(0xFF230F54),
    tertiary = SonoraCyan,
    onTertiary = Color.White,
    background = PearlCanvas,
    onBackground = LightTextPrimary,
    surface = PearlSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = PearlElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PearlElevated,
    surfaceContainer = PearlCard,
    surfaceContainerHigh = Color(0xFFE2E6F3),
    outline = Color(0x280F172A),
    outlineVariant = Color(0x140F172A)
)

val SonoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SonoraTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    glassStyle: GlassStyle = GlassStyle.LIQUID,
    fontStyle: AppFontStyle = AppFontStyle.EDITORIAL,
    hapticsEnabled: Boolean = true,
    reduceMotion: Boolean = false,
    artistAndAlbumArtEnabled: Boolean = true,
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val osAnimatorScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    val effectiveReduceMotion = reduceMotion || osAnimatorScale == 0f

    val colorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) {
            dynamicDarkColorScheme(context).copy(
                primary = SonoraCrimson,
                background = if (glassStyle == GlassStyle.LIQUID) Color(0xFF040407) else ObsidianCanvas,
                surface = ObsidianSurface
            )
        } else {
            dynamicLightColorScheme(context).copy(
                primary = SonoraCrimson,
                background = PearlCanvas,
                surface = PearlSurface
            )
        }
    } else {
        if (useDark) SonoraDarkColorScheme else SonoraLightColorScheme
    }

    val glassColors = when {
        useDark && glassStyle == GlassStyle.LIQUID -> LiquidDarkGlassColors
        useDark -> SimpleDarkGlassColors
        glassStyle == GlassStyle.LIQUID -> LiquidLightGlassColors
        else -> SimpleLightGlassColors
    }

    val fontSet = sonoraFontSetFor(fontStyle)
    val typography = sonoraTypographyFor(fontSet)

    CompositionLocalProvider(
        LocalSonoraGlassColors provides glassColors,
        LocalSonoraHapticsEnabled provides hapticsEnabled,
        LocalSonoraReduceMotion provides effectiveReduceMotion,
        LocalSonoraArtistAlbumArtEnabled provides artistAndAlbumArtEnabled,
        LocalSonoraFontSet provides fontSet
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SonoraShapes,
            content = content
        )
    }
}

