package com.example.xopvp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.R
import com.example.xopvp.domain.games.GameAccent
import com.example.xopvp.domain.games.GameAvailability
import com.example.xopvp.domain.games.GameCatalog
import com.example.xopvp.ui.theme.AccentBlue
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun GamesScreen(english: Boolean = false, onOpenXo: () -> Unit, onOpenChess: () -> Unit, onOpenTrix: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF171A42), Color(0xFF080D21)))).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (english) "Game center" else "مركز الألعاب", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (english) "A growing collection of games and challenges."
                else "مجموعة ألعاب وتحديات تتوسع باستمرار.",
                color = TextMuted,
                fontSize = 12.sp,
            )
        }
        GamesIntroCard(english)
        Text(if (english) "Available games" else "الألعاب المتاحة", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        GameCatalog.games.forEach { game ->
            val isAvailable = game.availability == GameAvailability.AVAILABLE
            val accent = when (game.accent) {
                GameAccent.CYAN -> AccentCyan
                GameAccent.VIOLET -> AccentViolet
                GameAccent.GOLD -> Gold
            }
            GameCatalogCard(
                symbol = game.symbol,
                title = game.title(english),
                description = game.description(english),
                state = game.availabilityLabel(english),
                enabled = isAvailable,
                accent = accent,
                onClick = {
                    when (game.id) {
                        GameCatalog.FIVE_IN_A_ROW_ID -> onOpenXo()
                        GameCatalog.CHESS_ID -> onOpenChess()
                        GameCatalog.TRIX_ID -> onOpenTrix()
                    }
                },
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth().border(1.dp, AccentPink.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Panel),
        ) {
            Row(
                modifier = Modifier.padding(15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(AccentBlue.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text("+", color = AccentBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (english) "More genres and multiplayer games will appear here."
                    else "ستظهر هنا ألعاب وأنواع جديدة عند إضافتها إلى المنصة.",
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GamesIntroCard(english: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth().height(132.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF10275A), Color(0xFF174E78), Color(0xFF59348D), Color(0xFF08736F))))
            .border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(22.dp)),
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.sham_play_trophy),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).width(142.dp).height(110.dp).clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(
            modifier = Modifier.fillMaxWidth(0.66f).align(Alignment.CenterStart).padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(if (english) "YOUR NEXT CHALLENGE" else "تحديك القادم بانتظارك", color = Gold, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(
                if (english) "Find your game. Make your move."
                else "اختر لعبتك وابدأ المنافسة.",
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 22.sp,
            )
            Text(if (english) "New experiences are on the way." else "تجارب جديدة قادمة قريبًا.", color = TextMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun GameCatalogCard(
    symbol: String,
    title: String,
    description: String,
    state: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = if (enabled) 6.dp else 1.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = if (enabled) 0.38f else 0.18f), RoundedCornerShape(22.dp)),
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Box(
                modifier = Modifier.size(78.dp).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.42f), AccentViolet.copy(alpha = 0.18f), PanelRaised))),
                contentAlignment = Alignment.Center,
            ) {
                Text(symbol, color = accent, fontSize = 27.sp, fontWeight = FontWeight.Black)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text(description, color = TextMuted, fontSize = 10.sp, lineHeight = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (enabled) accent else Gold))
                    Text(state, color = if (enabled) accent else Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Icon(
                if (enabled) Icons.Outlined.ArrowForward else Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (enabled) Gold else TextMuted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
fun GameHubScreen(
    english: Boolean = false,
    onPlayLocal: () -> Unit,
    onPlayOnline: () -> Unit,
    onPlayPaid: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF171A42), Color(0xFF080D21)))).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.30f), RoundedCornerShape(24.dp)),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SHAM PLAY • XO", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    Text(if (english) "Five in a Row" else "خمسة متتالية", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp)
                    Text(
                        if (english) "Choose how you want to play."
                        else "اختر طريقة اللعب التي تناسبك.",
                        color = TextMuted,
                        fontSize = 11.sp,
                    )
                }
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.sham_play_trophy),
                    contentDescription = null,
                    modifier = Modifier.size(98.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        ModeCard(
            icon = "AI",
            title = if (english) "Play vs computer" else "العب ضد الكمبيوتر",
            subtitle = if (english) "A free practice match" else "مباراة مجانية للتدرب",
            action = if (english) "Start" else "ابدأ",
            accent = AccentCyan,
            onClick = onPlayLocal,
        )
        ModeCard(
            icon = "1v1",
            title = if (english) "Play online" else "العب أونلاين ضد لاعب",
            subtitle = if (english) "Find an opponent online" else "ابحث عن خصم عبر الإنترنت",
            action = if (english) "Play online" else "العب أونلاين",
            accent = AccentViolet,
            onClick = onPlayOnline,
        )
        ModeCard(
            icon = "₵",
            title = if (english) "Coin matches" else "مباريات Coins",
            subtitle = if (english) "Choose a table and compete" else "اختر طاولة ونافس لاعبًا آخر",
            action = if (english) "View tables" else "عرض الطاولات",
            accent = Gold,
            onClick = onPlayPaid,
        )
    }
}

@Composable
private fun ModeCard(
    icon: String,
    title: String,
    subtitle: String,
    action: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(19.dp)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(15.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(icon, color = accent, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, color = TextMuted, fontSize = 10.sp)
            }
            Button(
                onClick = onClick,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink),
            ) {
                Text(action, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
        }
    }
}
