package com.example.xopvp.ui.games.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun ChessHubScreen(
    english: Boolean,
    onBack: () -> Unit,
    onLocalPlayers: () -> Unit,
    onComputer: () -> Unit,
    onOnlineFree: () -> Unit,
    onOnlinePaid: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF080F1D), Color(0xFF142139), Color(0xFF080D1C))))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().border(
                1.dp,
                Brush.linearGradient(listOf(Gold, AccentCyan.copy(alpha = .45f), AccentViolet)),
                RoundedCornerShape(22.dp),
            ),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("♚", color = GoldLight, fontSize = 48.sp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SHAM PLAY  •  CHESS", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Text(if (english) "Choose your match" else "اختر نمط المباراة", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (english) "25 seconds per turn. If time runs out, the computer makes one move for you."
                        else "25 ثانية لكل دور. عند انتهاء الوقت ينفّذ الكمبيوتر نقلة واحدة نيابةً عنك.",
                        color = TextMuted, fontSize = 11.sp,
                    )
                }
            }
        }

        ModeCard(
            symbol = "♟",
            title = if (english) "Two players · Same device" else "لاعبان · نفس الجهاز",
            description = if (english) "Play locally with a friend and take turns on one board." else "العب محلياً مع صديق وتناوبا على نفس الرقعة.",
            action = if (english) "Local match" else "مباراة محلية",
            accent = AccentCyan,
            onClick = onLocalPlayers,
            english = english,
        )
        ModeCard(
            symbol = "♞",
            title = if (english) "Play against the computer" else "العب ضد الكمبيوتر",
            description = if (english) "Medium difficulty with material, position and short tactical search." else "مستوى متوسط يقيّم القطع والتمركز والتكتيك القريب.",
            action = if (english) "Start vs computer" else "ابدأ ضد الكمبيوتر",
            accent = Gold,
            onClick = onComputer,
            english = english,
        )
        ModeCard(
            symbol = "♜",
            title = if (english) "Online · Free matchmaking" else "أونلاين · مطابقة مجانية",
            description = if (english) "Find another player automatically. No Coins entry fee." else "ابحث تلقائياً عن لاعب آخر دون رسوم دخول Coins.",
            action = if (english) "Find a free match" else "ابحث عن مباراة مجانية",
            accent = AccentCyan,
            onClick = onOnlineFree,
            english = english,
        )
        ModeCard(
            symbol = "♛",
            title = if (english) "Coins tables" else "طاولات Coins",
            description = if (english) "Join a paid table. Entry is reserved securely and the winner receives the prize." else "ادخل طاولة مدفوعة؛ يُحجز مبلغ الدخول بأمان ويحصل الفائز على الجائزة.",
            action = if (english) "View Coins tables" else "عرض طاولات Coins",
            accent = AccentViolet,
            onClick = onOnlinePaid,
            english = english,
        )
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(if (english) "Back to games" else "العودة للألعاب", color = Gold, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ModeCard(
    symbol: String,
    title: String,
    description: String,
    action: String,
    accent: Color,
    onClick: () -> Unit,
    english: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = .35f), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(symbol, color = accent, fontSize = 34.sp)
                Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Text(description, color = TextMuted, fontSize = 12.sp)
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF101827)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(action, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
