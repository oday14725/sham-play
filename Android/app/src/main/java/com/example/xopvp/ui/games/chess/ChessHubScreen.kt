package com.example.xopvp.ui.games.chess

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun ChessHubScreen(
    english: Boolean,
    onPlayLocal: () -> Unit,
    onPlayOnline: () -> Unit,
    onPlayPaid: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF171A42), Color(0xFF080D21))))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.32f), RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text("♜  ♞  ♝  ♛  ♚  ♝  ♞  ♜", color = Gold, fontSize = 25.sp)
                Text(
                    if (english) "SHAM PLAY • CHESS" else "شام بلاي • الشطرنج",
                    color = Gold, fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = 1.4.sp,
                )
                Text(
                    if (english) "Think. Plan. Checkmate." else "فكّر، خطّط، وحقق كش مات.",
                    color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp,
                )
                Text(
                    if (english) "Classic chess with a clean board and 25 seconds for every turn."
                    else "شطرنج كلاسيكي برقعة أنيقة ووقت تفكير قدره 25 ثانية لكل دور.",
                    color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp,
                )
            }
        }
        ChessModeCard(
            symbol = "♘",
            title = if (english) "Practice vs computer" else "تدرب ضد الكمبيوتر",
            subtitle = if (english) "Free practice with legal chess moves." else "مباراة مجانية للتدرب وتعلّم النقلات.",
            action = if (english) "Play" else "ابدأ",
            accent = AccentCyan,
            onClick = onPlayLocal,
        )
        ChessModeCard(
            symbol = "♟",
            title = if (english) "Online match" else "مباراة أونلاين",
            subtitle = if (english) "Find another player and play in real time." else "ابحث عن لاعب آخر وتنافس معه مباشرة.",
            action = if (english) "Find player" else "ابحث عن خصم",
            accent = AccentViolet,
            onClick = onPlayOnline,
        )
        ChessModeCard(
            symbol = "₵",
            title = if (english) "Coins tables" else "طاولات Coins",
            subtitle = if (english) "Use the same entry, prize and fee tables as Five in a Row." else "نافس على العملات بنفس رسوم الدخول والجوائز ونظام XO.",
            action = if (english) "View tables" else "عرض الطاولات",
            accent = Gold,
            onClick = onPlayPaid,
        )
        Spacer(Modifier.size(2.dp))
    }
}

@Composable
private fun ChessModeCard(
    symbol: String,
    title: String,
    subtitle: String,
    action: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.size(52.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(symbol, color = accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(subtitle, color = TextMuted, fontSize = 10.sp, lineHeight = 15.sp)
            }
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) { Text(action, fontWeight = FontWeight.Bold, fontSize = 10.sp) }
        }
    }
}
