package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppFontStyle

val PinyonScriptFontFamily = FontFamily(
    Font(R.font.pinyon_script, FontWeight.Normal),
    Font(R.font.pinyon_script, FontWeight.Bold)
)

val EBGaramondFontFamily = FontFamily(
    Font(R.font.eb_garamond, FontWeight.Normal),
    Font(R.font.eb_garamond, FontWeight.Medium),
    Font(R.font.eb_garamond, FontWeight.SemiBold),
    Font(R.font.eb_garamond, FontWeight.Bold),
    Font(R.font.eb_garamond, FontWeight.ExtraBold)
)

val MontserratFontFamily = FontFamily(
    Font(R.font.montserrat, FontWeight.Normal),
    Font(R.font.montserrat, FontWeight.Medium),
    Font(R.font.montserrat, FontWeight.SemiBold),
    Font(R.font.montserrat, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val OrbitronFontFamily = FontFamily(
    Font(R.font.orbitron, FontWeight.Normal),
    Font(R.font.orbitron, FontWeight.Medium),
    Font(R.font.orbitron, FontWeight.SemiBold),
    Font(R.font.orbitron, FontWeight.Bold)
)

val ShareTechMonoFontFamily = FontFamily(
    Font(R.font.share_tech_mono, FontWeight.Normal),
    Font(R.font.share_tech_mono, FontWeight.Medium),
    Font(R.font.share_tech_mono, FontWeight.SemiBold),
    Font(R.font.share_tech_mono, FontWeight.Bold)
)

val RobotoFontFamily = FontFamily(
    Font(R.font.roboto, FontWeight.Normal),
    Font(R.font.roboto, FontWeight.Medium),
    Font(R.font.roboto, FontWeight.SemiBold),
    Font(R.font.roboto, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val OutfitDisplayFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

// Compatibility aliases mapped directly to Sonora's default editorial typefaces
val CaveatFontFamily = PinyonScriptFontFamily
val PlayfairFontFamily = EBGaramondFontFamily
val OutfitFontFamily = EBGaramondFontFamily
val JakartaFontFamily = MontserratFontFamily

@Immutable
data class SonoraFontSet(
    val style: AppFontStyle,
    val display: FontFamily,
    val headline: FontFamily,
    val body: FontFamily,
    val mono: FontFamily
) {
    val heroDisplayFontSizeSp: Float
        get() = when (style) {
            AppFontStyle.EDITORIAL -> 50f
            AppFontStyle.NORMAL -> 38f
            AppFontStyle.ROBOTICS -> 34f
            AppFontStyle.MODERN -> 40f
        }

    val heroDisplayFontWeight: FontWeight
        get() = when (style) {
            AppFontStyle.EDITORIAL -> FontWeight.Normal
            AppFontStyle.NORMAL -> FontWeight.Bold
            AppFontStyle.ROBOTICS -> FontWeight.Bold
            AppFontStyle.MODERN -> FontWeight.Bold
        }
}

val DefaultSonoraFontSet = SonoraFontSet(
    style = AppFontStyle.EDITORIAL,
    display = PinyonScriptFontFamily,
    headline = EBGaramondFontFamily,
    body = MontserratFontFamily,
    mono = JetBrainsMonoFontFamily
)

fun sonoraFontSetFor(style: AppFontStyle): SonoraFontSet = when (style) {
    AppFontStyle.EDITORIAL -> DefaultSonoraFontSet
    AppFontStyle.NORMAL -> SonoraFontSet(
        style = AppFontStyle.NORMAL,
        display = InterFontFamily,
        headline = RobotoFontFamily,
        body = InterFontFamily,
        mono = RobotoFontFamily
    )
    AppFontStyle.ROBOTICS -> SonoraFontSet(
        style = AppFontStyle.ROBOTICS,
        display = OrbitronFontFamily,
        headline = OrbitronFontFamily,
        body = ShareTechMonoFontFamily,
        mono = ShareTechMonoFontFamily
    )
    AppFontStyle.MODERN -> SonoraFontSet(
        style = AppFontStyle.MODERN,
        display = OutfitDisplayFontFamily,
        headline = OutfitDisplayFontFamily,
        body = PlusJakartaFontFamily,
        mono = JetBrainsMonoFontFamily
    )
}

fun sonoraTypographyFor(fontSet: SonoraFontSet): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = fontSet.display,
        fontWeight = fontSet.heroDisplayFontWeight,
        fontSize = fontSet.heroDisplayFontSizeSp.sp,
        lineHeight = (fontSet.heroDisplayFontSizeSp + 6f).sp,
        letterSpacing = if (fontSet.style == AppFontStyle.ROBOTICS) 1.2.sp else 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = fontSet.headline,
        fontWeight = FontWeight.Bold,
        fontSize = if (fontSet.style == AppFontStyle.ROBOTICS) 25.sp else 30.sp,
        lineHeight = if (fontSet.style == AppFontStyle.ROBOTICS) 31.sp else 36.sp,
        letterSpacing = if (fontSet.style == AppFontStyle.ROBOTICS) 0.6.sp else (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = fontSet.headline,
        fontWeight = FontWeight.SemiBold,
        fontSize = if (fontSet.style == AppFontStyle.ROBOTICS) 21.sp else 24.sp,
        lineHeight = if (fontSet.style == AppFontStyle.ROBOTICS) 27.sp else 30.sp,
        letterSpacing = if (fontSet.style == AppFontStyle.ROBOTICS) 0.4.sp else (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = fontSet.headline,
        fontWeight = FontWeight.Bold,
        fontSize = if (fontSet.style == AppFontStyle.ROBOTICS) 19.sp else 21.sp,
        lineHeight = if (fontSet.style == AppFontStyle.ROBOTICS) 24.sp else 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.8.sp
    ),
    labelMedium = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.9.sp
    ),
    labelSmall = TextStyle(
        fontFamily = fontSet.body,
        fontWeight = FontWeight.Medium,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        letterSpacing = 1.1.sp
    )
)

val SonoraTypography = sonoraTypographyFor(DefaultSonoraFontSet)

