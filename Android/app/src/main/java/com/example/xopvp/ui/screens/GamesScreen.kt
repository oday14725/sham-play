package com.example.xopvp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun GamesScreen(english: Boolean = false, onOpenXo: () -> Unit) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (english) "Games" else "مركز الألعاب", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (english) "Each game has its own experience, rules and matches." else "كل لعبة لها تجربة وقواعد ومباريات خاصة بها.", color = TextMuted, fontSize = 13.sp)
        GameCatalogCard(
            symbol = "X O",
            title = if (english) "Five in a Row" else "خمسة متتالية",
            description = if (english) "The current Sham Play game. Play locally, online or for Coins." else "لعبة Sham Play الحالية. العب محليًا أو أونلاين أو على Coins.",
            state = if (english) "Available now" else "متاحة الآن",
            enabled = true,
            onClick = onOpenXo,
        )
        GameCatalogCard(
            symbol = "♟",
            title = if (english) "Chess" else "الشطرنج",
            description = if (english) "Planned with a real rules engine, matches and move history." else "مخطط لها بمحرك قواعد حقيقي، مباريات، وسجل نقلات.",
            state = if (english) "In development" else "قيد التطوير",
            enabled = false,
            onClick = {},
        )
        Text(
            if (english) "New games will appear here as they are added to Sham Play." else "سيظهر هنا كل عنوان جديد تتم إضافته إلى منصة Sham Play.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun GameCatalogCard(
    symbol: String,
    title: String,
    description: String,
    state: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (enabled) Gold.copy(alpha = 0.5f) else PanelRaised, RoundedCornerShape(22.dp)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(PanelRaised),
                contentAlignment = Alignment.Center,
            ) {
                Text(symbol, color = Gold, fontSize = 29.sp, fontWeight = FontWeight.Black)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(description, color = TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                Text(state, color = if (enabled) Emerald else Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Icon(
                if (enabled) Icons.Outlined.ArrowForward else Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (enabled) Gold else TextMuted,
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
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(24.dp)),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SHAM PLAY • XO", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(if (english) "Five in a Row" else "خمسة متتالية", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
                Text(if (english) "Choose a game mode to play." else "اختر طريقة اللعب. ستُفتح اللعبة الحالية مع الاحتفاظ بنظامها وقواعدها.", color = TextMuted, fontSize = 12.sp)
            }
        }
        ModeCard(if (english) "Play vs computer" else "العب ضد الكمبيوتر", if (english) "A free practice match" else "مباراة مجانية للتدرب", if (english) "Start" else "ابدأ", onPlayLocal)
        ModeCard(if (english) "Play online" else "العب أونلاين ضد لاعب", if (english) "Find an opponent online" else "ابحث عن خصم عبر الإنترنت", if (english) "Play online" else "العب أونلاين", onPlayOnline)
        ModeCard(if (english) "Coin matches" else "مباريات Coins", if (english) "Choose a table and compete" else "اختر طاولة ونافس لاعبًا آخر", if (english) "View tables" else "عرض الطاولات", onPlayPaid)
    }
}

@Composable
private fun ModeCard(title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Gold.copy(alpha = 0.3f), RoundedCornerShape(18.dp)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(subtitle, color = TextMuted, fontSize = 12.sp)
            }
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
            ) {
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}
