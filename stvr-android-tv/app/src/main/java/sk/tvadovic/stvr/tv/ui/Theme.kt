package sk.tvadovic.stvr.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** Farby aplikácie: tmavé pozadie, modrý akcent, červená pre „naživo“. */
object StvrColors {
    val Background = Color(0xFF0D0F14)
    val Surface = Color(0xFF181B23)
    val SurfaceVariant = Color(0xFF242936)
    val Primary = Color(0xFF4C8DFF)
    val Live = Color(0xFFE53935)
    val Favorite = Color(0xFFFFC94D)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFFAAB2C0)
    val TextMuted = Color(0xFF7A8394)
    val Focus = Color(0xFFFFFFFF)

    /** Farby dlaždíc žánrov a zástupných obrázkov. */
    val Accents = listOf(
        Color(0xFF3B5BDB), Color(0xFF0B7285), Color(0xFF2B8A3E), Color(0xFFE67700),
        Color(0xFFC2255C), Color(0xFF6741D9), Color(0xFF1864AB), Color(0xFF5C940D),
        Color(0xFFD9480F), Color(0xFF862E9C), Color(0xFF087F5B),
    )

    fun accentFor(key: String): Color = Accents[Math.floorMod(key.hashCode(), Accents.size)]
}

private val ColorScheme = darkColorScheme(
    primary = StvrColors.Primary,
    onPrimary = Color.White,
    background = StvrColors.Background,
    onBackground = StvrColors.TextPrimary,
    surface = StvrColors.Surface,
    onSurface = StvrColors.TextPrimary,
    surfaceVariant = StvrColors.SurfaceVariant,
    onSurfaceVariant = StvrColors.TextSecondary,
    inverseSurface = StvrColors.TextPrimary,
    inverseOnSurface = StvrColors.Background,
    border = StvrColors.SurfaceVariant,
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.Medium),
        labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.4.sp),
    )
}

@Composable
fun StvrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, typography = AppTypography, content = content)
}
