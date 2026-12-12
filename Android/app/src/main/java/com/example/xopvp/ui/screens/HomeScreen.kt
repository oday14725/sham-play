package com.example.xopvp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.SportsEsports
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.R
import com.example.xopvp.ui.theme.AccentBlue
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.EmeraldDark
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

@Composable
fun HomeScreen(
    english: Boolean = false,
    onOpenGames: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenSupport: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF111B3D), Color(0xFF080D21))))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        WelcomeCard(english = english, onOpenGames = onOpenGames)

        SectionHeader(
            title = if (english) "Explore games" else "اكتشف الألعاب",
            subtitle = if (english) "Choose your next challenge" else "اختر التحدي القادم",
            action = if (english) "View all" else "عرض الكل",
            onAction = onOpenGames,
        )

        FeaturedGameCard(english = english, onClick = onOpenGames)

        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            FeaturePill(
                title = if (english) "Online play" else "مباريات أونلاين",
                icon = "1v1",
                accent = AccentBlue,
                modifier = Modifier.weight(1f),
            )
            FeaturePill(
                title = if (english) "Fair competition" else "منافسة عادلة",
                icon = "✓",
                accent = Emerald,
                modifier = Modifier.weight(1f),
            )
            FeaturePill(
                title = if (english) "More games" else "ألعاب قادمة",
                icon = "+",
                accent = AccentViolet,
                modifier = Modifier.weight(1f),
            )
        }

        WalletCard(english = english, onOpenWallet = onOpenWallet)
        SupportCard(english = english, onClick = onOpenSupport)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WelcomeCard(english: Boolean, onOpenGames: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(208.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF092447), Color(0xFF14527A), Color(0xFF51318A), Color(0xFF075F66))))
            .border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(28.dp)),
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.sham_play_trophy),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(174.dp)
                .height(156.dp)
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .height(208.dp)
                .align(Alignment.CenterStart)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF10254A), Color(0xDD10254A), Color.Transparent),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth(0.70f)
                .align(Alignment.CenterStart)
                .padding(start = 18.dp, end = 8.dp, top = 15.dp, bottom = 15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("SHAM PLAY", color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.8.sp)
            Text(
                if (english) "Play beyond the ordinary" else "العب خارج حدود المعتاد",
                color = TextPrimary,
                fontSize = 21.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                if (english) "Discover games. Challenge players. Enjoy every move."
                else "اكتشف ألعابًا جديدة، نافس لاعبين، واستمتع بكل لحظة.",
                color = TextPrimary.copy(alpha = 0.82f),
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Button(
                onClick = onOpenGames,
                modifier = Modifier.height(40.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            ) {
                Text(if (english) "Start playing" else "ابدأ اللعب", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(5.dp))
                Icon(Icons.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = TextMuted, fontSize = 11.sp)
        }
        Text(
            action,
            color = Gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onAction).padding(6.dp),
        )
    }
}

@Composable
private fun FeaturedGameCard(english: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = 0.96f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Brush.linearGradient(listOf(AccentBlue, AccentViolet)), RoundedCornerShape(22.dp)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameMarkBoard()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "Five in a Row" else "خمسة متتالية", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (english) "Practice or challenge another player online."
                    else "تدرّب أو تحدَّ لاعبًا آخر عبر الإنترنت.",
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Emerald))
                    Text(if (english) "Available now" else "متاحة الآن", color = Emerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Icon(Icons.Outlined.ArrowForward, contentDescription = null, tint = Gold)
        }
    }
}

@Composable
private fun GameMarkBoard() {
    val marks = listOf("", "X", "", "O", "", "X", "", "O", "", "", "O", "", "X", "", "")
    Column(
        modifier = Modifier
            .size(88.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(PanelRaised, Color(0xFF102644))))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        marks.chunked(5).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { mark ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Panel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mark,
                            color = if (mark == "X") AccentBlue else AccentPink,
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(
    title: String,
    icon: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(PanelRaised, Panel)))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(icon, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Text(title, color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WalletCard(english: Boolean, onOpenWallet: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(20.dp)),
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(Gold.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = Gold, modifier = Modifier.size(25.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (english) "Coins wallet" else "محفظة Coins", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(if (english) "Manage your balance securely" else "أدر رصيدك وطلباتك بسهولة", color = TextMuted, fontSize = 10.sp)
                }
            }
            OutlinedButton(
                onClick = onOpenWallet,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (english) "Open" else "فتح", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SupportCard(english: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(AccentViolet, AccentBlue, AccentCyan)), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.sham_play_support),
                contentDescription = null,
                modifier = Modifier.size(82.dp).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "We are here to help" else "نحن هنا لمساعدتك", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text(
                    if (english) "Questions or feedback? Talk to our support team."
                    else "لديك سؤال أو اقتراح؟ تواصل مباشرة مع فريق الدعم.",
                    color = TextMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.HeadsetMic, contentDescription = null, tint = Emerald, modifier = Modifier.size(15.dp))
                    Text(
                        if (english) "Contact us" else "تواصل مع الدعم",
                        color = AccentViolet,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
