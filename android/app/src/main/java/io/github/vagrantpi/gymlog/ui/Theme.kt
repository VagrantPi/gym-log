package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import io.github.vagrantpi.gymlog.R

/**
 * 「Chalk & Iron」：石墨黑底、單一熔鐵橘。數字是畫面骨架，用窄體海報字；倒數和資料用等寬字，跳秒時不晃。
 * 中文沒有內嵌字體，交給系統的 Noto Sans CJK。
 */
private val GymColors = darkColorScheme(
    primary = Color(0xFFF97316), onPrimary = Color(0xFF1F0A00),
    primaryContainer = Color(0xFF5C2300), onPrimaryContainer = Color(0xFFFFDCC8),
    inversePrimary = Color(0xFF9A4500),
    secondary = Color(0xFFE2C0AE), onSecondary = Color(0xFF3A2A20),
    secondaryContainer = Color(0xFF3A2E27), onSecondaryContainer = Color(0xFFF3DDD0),
    tertiary = Color(0xFF8BE36B), onTertiary = Color(0xFF0B2A02),
    tertiaryContainer = Color(0xFF233D16), onTertiaryContainer = Color(0xFFC6F4A6),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F0E0D), onBackground = Color(0xFFF2EDEA),
    surface = Color(0xFF0F0E0D), onSurface = Color(0xFFF2EDEA),
    surfaceVariant = Color(0xFF2A2624), onSurfaceVariant = Color(0xFFBDB4AE),
    surfaceTint = Color(0xFFF97316),
    inverseSurface = Color(0xFFEAE1DC), inverseOnSurface = Color(0xFF322F2D),
    outline = Color(0xFF877E78), outlineVariant = Color(0xFF3A3532),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF363230), surfaceDim = Color(0xFF0F0E0D),
    surfaceContainerLowest = Color(0xFF0A0908), surfaceContainerLow = Color(0xFF171514),
    surfaceContainer = Color(0xFF1C1A18), surfaceContainerHigh = Color(0xFF262321),
    surfaceContainerHighest = Color(0xFF312D2B),
)

private fun variable(font: Int, weight: Int) =
    Font(font, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** 窄體海報字（Big Shoulders Display），只用在大標題和大數字 */
val Poster = FontFamily(
    variable(R.font.big_shoulders_display, 300),
    variable(R.font.big_shoulders_display, 700),
    variable(R.font.big_shoulders_display, 800),
    variable(R.font.big_shoulders_display, 900),
)

/** 等寬字（Google Sans Code），倒數、組數、日期 */
val Mono = FontFamily(
    variable(R.font.google_sans_code, 400),
    variable(R.font.google_sans_code, 500),
    variable(R.font.google_sans_code, 700),
)

private val tight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)

private fun TextStyle.poster(weight: Int = 800) =
    copy(fontFamily = Poster, fontWeight = FontWeight(weight), letterSpacing = 0.01.em, lineHeightStyle = tight)

private val base = Typography()
private val GymTypography = base.copy(
    displayLarge = base.displayLarge.poster(), displayMedium = base.displayMedium.poster(), displaySmall = base.displaySmall.poster(),
    headlineLarge = base.headlineLarge.poster(), headlineMedium = base.headlineMedium.poster(), headlineSmall = base.headlineSmall.poster(),
    titleLarge = base.titleLarge.poster(700),
    displayLargeEmphasized = base.displayLargeEmphasized.poster(900),
    displayMediumEmphasized = base.displayMediumEmphasized.poster(900),
    displaySmallEmphasized = base.displaySmallEmphasized.poster(900),
    headlineLargeEmphasized = base.headlineLargeEmphasized.poster(900),
    headlineMediumEmphasized = base.headlineMediumEmphasized.poster(900),
    headlineSmallEmphasized = base.headlineSmallEmphasized.poster(900),
    titleLargeEmphasized = base.titleLargeEmphasized.poster(800),
)

/** 巨大數字：重量、次數、月份 */
fun numeral(size: TextUnit, weight: Int = 900) = TextStyle(
    fontFamily = Poster, fontWeight = FontWeight(weight), fontSize = size, lineHeight = 1.em, lineHeightStyle = tight,
)

/** 等寬資料字 */
fun mono(size: TextUnit, weight: Int = 500) = TextStyle(fontFamily = Mono, fontWeight = FontWeight(weight), fontSize = size)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GymTheme(content: @Composable () -> Unit) = MaterialExpressiveTheme(
    colorScheme = GymColors, motionScheme = MotionScheme.expressive(), typography = GymTypography,
) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content) }
