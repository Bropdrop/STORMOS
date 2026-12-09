package com.stackbleedctrl.pollen.storm.ui

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.stackbleedctrl.pollen.R

private val Ink = Color(0xFF142E36)
private val Pine = Color(0xFF155653)
private val Sand = Color(0xFFFAF7EE)
private val Paper = Color(0xFFFFFDF7)
private val Slate = Color(0xFF425A5C)
private val Edge = Color(0xFFD4D8C9)
private val noticeColors = lightColorScheme(
    primary = Pine, onPrimary = Color.White, primaryContainer = Color(0xFFDCEDE4), onPrimaryContainer = Ink,
    secondary = Color(0xFF385C70), onSecondary = Color.White, secondaryContainer = Color(0xFFDDEAF0), onSecondaryContainer = Ink,
    tertiary = Color(0xFF795223), onTertiary = Color.White, tertiaryContainer = Color(0xFFF8E8C8), onTertiaryContainer = Ink,
    background = Sand, onBackground = Ink, surface = Paper, onSurface = Ink,
    surfaceVariant = Color(0xFFEBEEE4), onSurfaceVariant = Slate, outline = Color(0xFF6A7A76),
    outlineVariant = Edge, inverseSurface = Ink, inverseOnSurface = Paper
)
private val type = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 39.sp),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
        bodyLarge = bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp)
    )
}

@Composable internal fun NoticeboardTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousStatus = bars?.isAppearanceLightStatusBars
        val previousNav = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = true
        bars?.isAppearanceLightNavigationBars = true
        onDispose {
            if (bars != null && previousStatus != null && previousNav != null) {
                bars.isAppearanceLightStatusBars = previousStatus
                bars.isAppearanceLightNavigationBars = previousNav
            }
        }
    }
    MaterialTheme(colorScheme = noticeColors, typography = type, content = content)
}

@Composable internal fun Masthead() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(36.dp).background(Pine, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Home, null, tint = Paper, modifier = Modifier.size(25.dp))
        }
        Text(words(R.string.storm_title), style = MaterialTheme.typography.headlineLarge, color = Ink)
    }
}

@Composable internal fun HallPanorama(compact: Boolean) {
    Image(
        painterResource(R.drawable.storm_hall), null,
        Modifier.fillMaxWidth().heightIn(max = if (compact) 146.dp else 220.dp)
            .aspectRatio(if (compact) 3f else 1000f / 430f).clip(RoundedCornerShape(18.dp)),
        contentScale = ContentScale.Crop
    )
}

@Composable internal fun PageTitle(title: String) {
    Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

private data class QuickStyle(val icon: ImageVector, val bg: Color, val ink: Color, @StringRes val detail: Int)

@Composable internal fun QuickAction(labelId: Int, click: () -> Unit) {
    val style = when (labelId) {
        R.string.storm_need -> QuickStyle(Icons.Outlined.Notifications, Ink, Paper, R.string.storm_need_hint)
        R.string.storm_offer -> QuickStyle(Icons.Outlined.FavoriteBorder, Color(0xFFDCEDE5), Color(0xFF204C42), R.string.storm_offer_hint)
        else -> QuickStyle(Icons.Outlined.CheckCircle, Color(0xFFF8E8C9), Color(0xFF61431B), R.string.storm_okay_hint)
    }
    val shape = RoundedCornerShape(16.dp)
    Surface(shape = shape, color = style.bg, contentColor = style.ink) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(role = Role.Button, onClick = click)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(Modifier.size(40.dp).background(style.ink.copy(alpha = 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(style.icon, null, Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(words(labelId), style = MaterialTheme.typography.titleLarge)
                Text(words(style.detail), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(22.dp))
        }
    }
}

internal data class BoardLink(@StringRes val label: Int, val icon: ImageVector, val open: () -> Unit)

@Composable internal fun BoardLinks(links: List<BoardLink>) {
    Surface(shape = RoundedCornerShape(16.dp), color = Paper, border = BorderStroke(1.dp, Edge)) {
        Column {
            links.forEachIndexed { index, link ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 54.dp), color = Edge)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = link.open)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Icon(link.icon, null, tint = Pine, modifier = Modifier.size(23.dp))
                    Text(words(link.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Slate, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable internal fun SetUpGuide() {
    Surface(shape = RoundedCornerShape(16.dp), color = Paper, border = BorderStroke(1.dp, Edge)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Heading(words(R.string.storm_prepare))
            SetupStep(Icons.Outlined.Person, R.string.storm_setup_contact, R.string.storm_setup_contact_hint)
            HorizontalDivider(color = Edge)
            SetupStep(Icons.Outlined.Share, R.string.storm_setup_share, R.string.storm_setup_share_hint)
        }
    }
}

@Composable private fun SetupStep(icon: ImageVector, title: Int, detail: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = Pine, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(words(title), style = MaterialTheme.typography.titleMedium)
            Text(words(detail), style = MaterialTheme.typography.bodyMedium, color = Slate)
        }
    }
}

@Composable internal fun SafetyFootnote() {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Info, null, tint = Slate, modifier = Modifier.size(19.dp))
        Text(words(R.string.storm_no_dispatch), style = MaterialTheme.typography.bodyMedium, color = Slate)
    }
}
