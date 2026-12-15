package com.example.xopvp.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val SearchGold = Color(0xFFEAC36C)
private val SearchCyan = Color(0xFF62D8E8)
private val SearchPurple = Color(0xFF9276EE)
private val SearchPanel = Color(0xFF111C31)

@Composable
fun MatchmakingOverlay(
    english: Boolean,
    title: String,
    subtitle: String,
    leftGlyph: String,
    rightGlyph: String,
    secondsRemaining: Int,
    totalSeconds: Int = 180,
    seatCount: Int = 2,
    seatLabels: List<String?> = emptyList(),
    waitingCount: Int = 0,
    onCancel: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "matchmaking-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val remaining = secondsRemaining.coerceIn(0, totalSeconds)
    val elapsed = (totalSeconds - remaining).coerceIn(0, totalSeconds)
    val progress = elapsed.toFloat() / totalSeconds.toFloat()
    val minutes = remaining / 60
    val seconds = remaining % 60

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0xE8081020)).padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().border(
                    1.dp,
                    Brush.linearGradient(listOf(SearchGold, SearchCyan, SearchPurple)),
                    RoundedCornerShape(28.dp),
                ),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = SearchPanel),
                elevation = CardDefaults.cardElevation(defaultElevation = 18.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        if (english) "SHAM PLAY  •  MATCHMAKING" else "شام بلاي  •  البحث عن مباراة",
                        color = SearchGold,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.3.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        subtitle,
                        color = Color(0xFFADBBD0),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(2.dp))
                    if (seatCount == 4) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                repeat(4) { index ->
                                    val username = seatLabels.getOrNull(index)?.takeIf { it.isNotBlank() }
                                    MatchmakingSeat(
                                        modifier = Modifier.weight(1f),
                                        index = index,
                                        username = username,
                                        english = english,
                                        pulse = pulse,
                                    )
                                }
                            }
                            Text(
                                if (english) "$waitingCount / 4 players found" else "تم العثور على $waitingCount من 4 لاعبين",
                                color = SearchGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SearchPlayer(
                                glyph = leftGlyph,
                                caption = if (english) "YOU" else "أنت",
                                color = SearchGold,
                                pulse = pulse,
                                searching = false,
                            )
                            Box(
                                Modifier.padding(horizontal = 10.dp).size(54.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(SearchPurple, Color(0xFF4A3F85))))
                                    .border(1.dp, Color.White.copy(alpha = .35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("VS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            }
                            SearchPlayer(
                                glyph = rightGlyph,
                                caption = if (english) "SEARCHING" else "جارٍ البحث",
                                color = SearchCyan,
                                pulse = pulse,
                                searching = true,
                            )
                        }
                    }

                    Text(
                        if (english) "Searching for a worthy opponent" else "نبحث لك عن خصم مناسب",
                        color = Color(0xFFDCE6F3),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        String.format("%02d:%02d", minutes, seconds),
                        color = if (remaining <= 15) Color(0xFFFF9185) else SearchGold,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                            .background(Color(0xFF26334B)),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(SearchGold, SearchCyan, SearchPurple))),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = SearchCyan,
                            strokeWidth = 2.dp,
                        )
                        Text(
                            if (english) "Match will start as soon as a player is found" else "ستبدأ المباراة فور العثور على لاعب",
                            color = Color(0xFF98A9C0),
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            if (english) "Cancel search" else "إلغاء البحث",
                            color = SearchGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
@Composable
private fun MatchmakingSeat(
    modifier: Modifier,
    index: Int,
    username: String?,
    english: Boolean,
    pulse: Float,
) {
    val filled = !username.isNullOrBlank()
    val color = if (filled) SearchGold else SearchCyan.copy(alpha = 0.75f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
            if (!filled) {
                Box(
                    Modifier.size(56.dp).graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = 1.2f - pulse * .45f
                    }.border(1.dp, color.copy(alpha = .55f), CircleShape),
                )
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(
                        if (filled) Brush.verticalGradient(listOf(Color(0xFF7C6330), Color(0xFF30291C)))
                        else Brush.verticalGradient(listOf(Color(0xFF244050), Color(0xFF172839))),
                    )
                    .border(1.5.dp, color.copy(alpha = if (filled) 1f else .65f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (filled) username!!.first().uppercase() else "…",
                    color = color,
                    fontSize = if (filled) 19.sp else 24.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        Text(
            username?.take(8) ?: if (english) "Waiting" else "بانتظار",
            color = if (filled) SearchGold else Color(0xFF91A4BA),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

private fun SearchPlayer(
    glyph: String,
    caption: String,
    color: Color,
    pulse: Float,
    searching: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(82.dp).graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    alpha = 1.2f - pulse * .45f
                }.border(1.5.dp, color.copy(alpha = .65f), CircleShape),
            )
            Box(
                Modifier.size(68.dp).clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(color.copy(alpha = .35f), color.copy(alpha = .08f))))
                    .border(2.dp, color.copy(alpha = .9f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(glyph, color = color, fontSize = 31.sp, fontWeight = FontWeight.Black)
                if (searching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(76.dp),
                        color = color.copy(alpha = .75f),
                        strokeWidth = 1.5.dp,
                    )
                }
            }
        }
        Text(caption, color = color, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = .7.sp)
    }
}
