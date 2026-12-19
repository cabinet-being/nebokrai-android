package org.nebokrai.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R

/** Palette and fonts from branding/COLORS.md (same tokens as the PC launcher and the site). */
object Nb {
    val Red = Color(0xFFE5484D)
    val RedDeep = Color(0xFFA92F3A)
    val Gold = Color(0xFFF2C43C)
    val Sky = Color(0xFF7CD4FF)
    val Bg = Color(0xFF0F1222)
    val Panel = Color(0xFF181C30)
    val Panel2 = Color(0xFF20253C)
    val Panel3 = Color(0xFF2A3050)
    val Text = Color(0xFFF4F1EA)
    val Text2 = Color(0xFFCFD1E2)
    val Faint = Color(0xFF6D7494)
    val Line = Color(0x1AFFFFFF)
    val Error = Color(0xFFFF6B70)
    val Ok = Color(0xFF3ECF8E)

    val GlassTop = Color(0xA822274A)
    val GlassBottom = Color(0xBC111426)
    val GlassBorder = Color(0x1CFFFFFF)

    val Display = FontFamily(
        Font(R.font.unbounded_semibold, FontWeight.SemiBold),
        Font(R.font.unbounded_extrabold, FontWeight.ExtraBold),
    )
    val Body = FontFamily(
        Font(R.font.nunito_medium, FontWeight.Medium),
        Font(R.font.nunito_bold, FontWeight.Bold),
        Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
    )

    val glassBrush = Brush.verticalGradient(listOf(GlassTop, GlassBottom))
    val glassShape = RoundedCornerShape(18.dp)
    val glassBorder = BorderStroke(1.dp, GlassBorder)
}

private val scheme = darkColorScheme(
    primary = Nb.Red,
    onPrimary = Color.White,
    primaryContainer = Nb.RedDeep,
    onPrimaryContainer = Color(0xFFFFE3E3),
    secondary = Nb.Gold,
    onSecondary = Color(0xFF2A1B03),
    tertiary = Nb.Sky,
    onTertiary = Nb.Bg,
    background = Nb.Bg,
    onBackground = Nb.Text,
    surface = Nb.Panel,
    onSurface = Nb.Text,
    surfaceVariant = Nb.Panel2,
    onSurfaceVariant = Nb.Text2,
    surfaceContainer = Nb.Panel,
    surfaceContainerHigh = Nb.Panel2,
    surfaceContainerHighest = Nb.Panel3,
    outline = Nb.Faint,
    outlineVariant = Nb.Line,
    error = Nb.Error,
    onError = Color(0xFF2A0A0C),
)

private fun body(size: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Nb.Body, fontWeight = weight, fontSize = size.sp)

private fun display(size: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Nb.Display, fontWeight = weight, fontSize = size.sp)

private val typography = Typography(
    headlineLarge = display(28, FontWeight.ExtraBold),
    headlineMedium = display(22),
    headlineSmall = display(18),
    titleLarge = display(18),
    titleMedium = display(15),
    titleSmall = body(15, FontWeight.Bold),
    bodyLarge = body(15),
    bodyMedium = body(15),
    bodySmall = body(13),
    labelLarge = body(15, FontWeight.Bold),
    labelMedium = body(13, FontWeight.Bold),
    labelSmall = body(12, FontWeight.Bold),
)

@Composable
fun NebokraiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

/** Dark glass panel over the painted background. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(Nb.glassShape)
            .background(Nb.glassBrush)
            .border(Nb.glassBorder, Nb.glassShape),
    ) { content() }
}
