package com.sonoho.buffy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sonoho.buffy.R

enum class ThemeMode {
    AUTO,
    LIGHT,
    DARK
}

enum class ChildButtonTone {
    RED,
    GREEN,
    BLUE,
    YELLOW
}

@Immutable
data class ChildButtonColors(
    val bg: Color,
    val border: Color,
    val content: Color,
    val activeBg: Color,
    val activeBorder: Color,
    val activeContent: Color
)

fun childDockButtonColors(
    tone: ChildButtonTone,
    darkTheme: Boolean
): ChildButtonColors = when (tone) {
    ChildButtonTone.RED -> if (darkTheme) {
        ChildButtonColors(
            bg = Color(0xFF3E1F23),
            border = Color(0xFFF26368),
            content = Color(0xFFFFB4B7),
            activeBg = Color(0xFFE5484D),
            activeBorder = Color(0xFFF87171),
            activeContent = Color.White
        )
    } else {
        ChildButtonColors(
            bg = Color(0xFFFFE8E8),
            border = Color(0xFFE5484D),
            content = Color(0xFFB4232C),
            activeBg = Color(0xFFE5484D),
            activeBorder = Color(0xFFDC2626),
            activeContent = Color.White
        )
    }
    ChildButtonTone.GREEN -> if (darkTheme) {
        ChildButtonColors(
            bg = Color(0xFF183623),
            border = Color(0xFF4ADE80),
            content = Color(0xFF9AF0B7),
            activeBg = Color(0xFF2FA85B),
            activeBorder = Color(0xFF4ADE80),
            activeContent = Color.White
        )
    } else {
        ChildButtonColors(
            bg = Color(0xFFE6F7EC),
            border = Color(0xFF2FA85B),
            content = Color(0xFF166534),
            activeBg = Color(0xFF2FA85B),
            activeBorder = Color(0xFF22944B),
            activeContent = Color.White
        )
    }
    ChildButtonTone.BLUE -> if (darkTheme) {
        ChildButtonColors(
            bg = Color(0xFF1B2E4B),
            border = Color(0xFF60A5FA),
            content = Color(0xFFB3D4FF),
            activeBg = Color(0xFF3B82F6),
            activeBorder = Color(0xFF60A5FA),
            activeContent = Color.White
        )
    } else {
        ChildButtonColors(
            bg = Color(0xFFE7F1FF),
            border = Color(0xFF3B82F6),
            content = Color(0xFF1D4ED8),
            activeBg = Color(0xFF3B82F6),
            activeBorder = Color(0xFF2563EB),
            activeContent = Color.White
        )
    }
    ChildButtonTone.YELLOW -> if (darkTheme) {
        ChildButtonColors(
            bg = Color(0xFF3B3212),
            border = Color(0xFFFACC15),
            content = Color(0xFFFDE047),
            activeBg = Color(0xFFFACC15),
            activeBorder = Color(0xFFFDE047),
            activeContent = Color(0xFF111827)
        )
    } else {
        ChildButtonColors(
            bg = Color(0xFFFEF6D6),
            border = Color(0xFFEAB308),
            content = Color(0xFF854D0E),
            activeBg = Color(0xFFFACC15),
            activeBorder = Color(0xFFCA8A04),
            activeContent = Color(0xFF1F2937)
        )
    }
}

val NotoSansBengali = FontFamily(
    Font(R.font.noto_sans_bengali_regular, FontWeight.Normal),
    Font(R.font.noto_sans_bengali_regular, FontWeight.Medium),
    Font(R.font.noto_sans_bengali_regular, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali_bold, FontWeight.Bold)
)

@Immutable
data class BuffyPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHover: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val shadow: Color,
    val body: Color,
    val bodyHi: Color,
    val band: Color,
    val band2: Color,
    val face: Color,
    val hand: Color,
    val cheek: Color,
    val b2Body: Color,
    val b2Band: Color,
    val b2Band2: Color,
    val b2Hand: Color,
    val ribbon: Color,
    val ribbonHi: Color,
    val ribbonDk: Color,
    val listeningRed: Color,
    val ballStroke: Color,
    val ballGrad0: Color,
    val ballGrad1: Color,
    val ballGrad2: Color
)

val LightBuffyPalette = BuffyPalette(
    isDark = false,
    bg = Color(0xFFF5F7F3),
    surface = Color(0xFFFFFFFF),
    surfaceHover = Color(0xFFEDF3E8),
    ink = Color(0xFF1A2417),
    muted = Color(0xFF5C6B57),
    line = Color(0xFFDBE4D5),
    shadow = Color(0x0F1A2417),
    body = Color(0xFF639A48),
    bodyHi = Color(0xFF74AD58),
    band = Color(0xFF9BCB7E),
    band2 = Color(0xFF7EB061),
    face = Color(0xFF1D2F14),
    hand = Color(0xFFD4EBC1),
    cheek = Color(0xFFEB9191),
    b2Body = Color(0xFF4F9D87),
    b2Band = Color(0xFF85CFB9),
    b2Band2 = Color(0xFF65B59D),
    b2Hand = Color(0xFFCBEEE3),
    ribbon = Color(0xFFE86B7A),
    ribbonHi = Color(0xFFF79AA6),
    ribbonDk = Color(0xFFC44F5E),
    listeningRed = Color(0xFFD94B4B),
    ballStroke = Color(0xFF23311E),
    ballGrad0 = Color(0xFFFFFFFF),
    ballGrad1 = Color(0xFFF1F4EF),
    ballGrad2 = Color(0xFFC9D3C6)
)

val DarkBuffyPalette = LightBuffyPalette.copy(
    isDark = true,
    bg = Color(0xFF0F120F),
    surface = Color(0xFF181C18),
    surfaceHover = Color(0xFF222822),
    ink = Color(0xFFEDF2EA),
    muted = Color(0xFF9AA896),
    line = Color(0xFF2B332B),
    shadow = Color(0x59000000),
    face = Color(0xFF16260F),
    hand = Color(0xFFBDD9A8)
)

val LocalBuffyPalette = staticCompositionLocalOf { LightBuffyPalette }

private val BuffyTypography = Typography(
    bodyLarge = TextStyle(fontFamily = NotoSansBengali, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = NotoSansBengali, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(
        fontFamily = NotoSansBengali,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NotoSansBengali,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp
    ),
    titleSmall = TextStyle(
        fontFamily = NotoSansBengali,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
    )
)

fun resolveDarkThemeMode(
    themeMode: ThemeMode,
    systemDark: Boolean
): Boolean = when (themeMode) {
    ThemeMode.AUTO -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun resolveDarkTheme(
    themeMode: ThemeMode,
    systemDark: Boolean = isSystemInDarkTheme()
): Boolean = resolveDarkThemeMode(themeMode, systemDark)

@Composable
fun BuffyTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    darkTheme: Boolean = resolveDarkTheme(themeMode),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkBuffyPalette else LightBuffyPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.body,
            onPrimary = Color.White,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            outline = palette.line,
            surfaceVariant = palette.surfaceHover,
            onSurfaceVariant = palette.muted
        )
    } else {
        lightColorScheme(
            primary = palette.body,
            onPrimary = Color.White,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            outline = palette.line,
            surfaceVariant = palette.surfaceHover,
            onSurfaceVariant = palette.muted
        )
    }

    CompositionLocalProvider(LocalBuffyPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BuffyTypography,
            content = content
        )
    }
}
