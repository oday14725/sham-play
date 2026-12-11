package com.example.xopvp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.EmeraldDark
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun HomeScreen(
    english: Boolean = false,
    onOpenGames: () -> Unit,
    onOpenWallet: () -> Unit,
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        WelcomeCard(english = english, onOpenGames = onOpenGames)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(if (english) "Sham Play games" else "ألعاب Sham Play", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(if (english) "Choose a game and start the challenge" else "اختر لعبة وابدأ التحدي", color = TextMuted, fontSize = 13.sp)
            }
            Text(if (english) "View all" else "عرض الكل", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onOpenGames))
        }

        FeaturedGameCard(english = english, onClick = onOpenGames)
        WalletCard(english = english, onOpenWallet = onOpenWallet)

        Card(
            colors = CardDefaults.cardColors(containerColor = Panel),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Emerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Emerald))
                }
                Column {
                    Text(if (english) "Play online" else "اللعب أونلاين", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(if (english) "Join matchmaking from the game page." else "ادخل إلى طوابير المباريات من صفحة اللعبة.", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(english: Boolean, onOpenGames: () -> Unit) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = EmeraldDark),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Emerald.copy(alpha = 0.75f), RoundedCornerShape(26.dp)),
    ) {
        Box(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(EmeraldDark, Color(0xFF0F674E), PanelRaised)))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SHAM PLAY", color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text(if (english) "Welcome to the world of competition" else "مرحبًا بك في عالم التحدي", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (english) "Competitive games, new friends and fun experiences." else "ألعاب تنافسية، أصدقاء جدد، وتجارب لعب ممتعة.", color = TextPrimary.copy(alpha = 0.84f), fontSize = 13.sp)
                Button(
                    onClick = onOpenGames,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
                ) {
                    Text(if (english) "Explore games" else "استكشف الألعاب", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun FeaturedGameCard(english: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(22.dp)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameMarkBoard()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "Five in a Row" else "خمسة متتالية", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(if (english) "Play the computer or challenge another player." else "العب ضد الكمبيوتر أو نافس لاعبًا آخر.", color = TextMuted, fontSize = 12.sp)
                Text(if (english) "Available now • XO" else "متاحة الآن  •  XO", color = Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Outlined.ArrowForward, contentDescription = "فتح اللعبة", tint = Gold)
        }
    }
}

@Composable
private fun GameMarkBoard() {
    val marks = listOf("X", "", "O", "", "X", "", "", "O", "X")
    Column(
        modifier = Modifier
            .size(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PanelRaised)
            .padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        marks.chunked(3).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { mark ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Panel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mark,
                            color = if (mark == "X") GoldLight else Emerald,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletCard(english: Boolean, onOpenWallet: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Gold.copy(alpha = 0.25f), RoundedCornerShape(20.dp)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = Gold, modifier = Modifier.size(28.dp))
                Column {
                    Text(if (english) "Coins wallet" else "محفظة Coins", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(if (english) "View your balance and withdrawals" else "اعرض رصيدك وطلبات السحب", color = TextMuted, fontSize = 11.sp)
                }
            }
            OutlinedButton(onClick = onOpenWallet) {
                Text(if (english) "Open" else "فتح", color = Gold)
            }
        }
    }
}
