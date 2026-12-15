package com.example.xopvp.ui.games.trix

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.trix.TrixCard
import com.example.xopvp.domain.games.trix.TrixContract
import com.example.xopvp.domain.games.trix.TrixEngine
import com.example.xopvp.domain.games.trix.TrixPlay
import com.example.xopvp.domain.games.trix.TrixState
import com.example.xopvp.domain.games.trix.TrixTrick
import com.example.xopvp.domain.games.trix.TrixStatus
import com.example.xopvp.domain.games.trix.TrixSuit
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import kotlin.random.Random

private val TrixBackground = Brush.verticalGradient(
    listOf(Color(0xFF07172D), Color(0xFF102B3A), Color(0xFF080D21)),
)
private val FeltBrush = Brush.radialGradient(
    listOf(Color(0xFF277A5D), Color(0xFF12543F), Color(0xFF0A382E)),
)

private fun trixContractRule(contract: TrixContract, english: Boolean): String = when (contract) {
    TrixContract.KING_HEARTS -> if (english) "−75 points for taking the King of Hearts." else "−75 نقطة لمن يأخذ شيخ الكبة."
    TrixContract.QUEENS -> if (english) "−25 points for each Queen taken." else "−25 نقطة عن كل بنت تؤخذ."
    TrixContract.DIAMONDS -> if (english) "−10 points for each Diamond taken." else "−10 نقاط عن كل ديناري يؤخذ."
    TrixContract.TRICKS -> if (english) "−15 points for every trick won." else "−15 نقطة عن كل لمّة تفوز بها."
    TrixContract.TRIX -> if (english) "Open each suit with its Jack; finish 1st–4th for +200 / +150 / +100 / +50." else "افتح كل نوع بالولد؛ نقاط ترتيب الخروج: 200 ثم 150 ثم 100 ثم 50."
}

@Composable
fun TrixHubScreen(
    english: Boolean,
    onBack: () -> Unit,
    onPractice: () -> Unit,
    onOnline: () -> Unit,
    onPaid: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().background(TrixBackground).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("SHAM PLAY  •  TRIX", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Text(if (english) "Trix" else "تركس", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (english) "Four players · 20 contracts · 15 seconds per turn"
                    else "أربعة لاعبين · أربع ممالك · 15 ثانية لكل دور",
                    color = TextMuted, fontSize = 11.sp,
                )
            }
            Box(
                Modifier.size(66.dp).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1F765B), Color(0xFF123C38)))),
                contentAlignment = Alignment.Center,
            ) {
                Text("♠ ♥\n♣ ♦", color = TextPrimary, fontSize = 20.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
            }
        }
        TrixModeCard(
            icon = "AI",
            title = if (english) "Practice table" else "طاولة تدريب مجانية",
            subtitle = if (english) "Play a full Trix game against three players controlled by the device."
            else "العب جولة تركس كاملة ضد ثلاثة لاعبين يتحكم بهم الجهاز.",
            accent = AccentCyan,
            action = if (english) "Start" else "ابدأ",
            onClick = onPractice,
        )
        TrixModeCard(
            icon = "4P",
            title = if (english) "Free online table" else "مطابقة أونلاين مجانية",
            subtitle = if (english) "Find three other players. No Coins are required."
            else "ابحث عن ثلاثة لاعبين آخرين دون رسوم دخول.",
            accent = AccentViolet,
            action = if (english) "Find players" else "ابحث عن لاعبين",
            onClick = onOnline,
        )
        TrixModeCard(
            icon = "₵",
            title = if (english) "Coins tables" else "طاولات Coins",
            subtitle = if (english) "Four players enter the same table; the winner receives the table prize."
            else "يدخل أربعة لاعبين الطاولة نفسها، ويحصل الفائز على جائزتها.",
            accent = Gold,
            action = if (english) "View tables" else "عرض الطاولات",
            onClick = onPaid,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = Panel),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Emerald.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "Five contracts in every kingdom" else "الطلبات الخمسة في كل مملكة", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                TrixContract.entries.forEach { contract ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            if (english) contract.english else contract.arabic,
                            color = TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(94.dp),
                        )
                        Text(
                            trixContractRule(contract, english),
                            color = TextMuted,
                            fontSize = 9.sp,
                            lineHeight = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    if (english) "The kingdom owner chooses one unused contract. The first king holds the 7 of Hearts; the king rotates between the four kingdoms."
                    else "يختار صاحب المملكة طلبة لم تُلعب بعد. صاحب المملكة الأولى هو حامل 7 الكبة، ثم ينتقل الدور بين الممالك الأربع.",
                    color = TextMuted, fontSize = 9.sp, lineHeight = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun TrixModeCard(
    icon: String,
    title: String,
    subtitle: String,
    accent: Color,
    action: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(icon, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = TextMuted, fontSize = 10.sp, lineHeight = 15.sp)
            }
            Text(action, color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun TrixPaidTableSetup(
    english: Boolean,
    checkingBalance: Boolean,
    onBack: () -> Unit,
    onChoose: (Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(TrixBackground).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (english) "TRIX · COINS TABLES" else "تركس · طاولات Coins", color = Gold, fontWeight = FontWeight.Black, fontSize = 11.sp)
        Text(
            if (english) "A table starts only when four players have joined. Each player pays the entry amount; the displayed prize is the total winner payout."
            else "تبدأ الطاولة عند اكتمال أربعة لاعبين. يدفع كل لاعب مبلغ الدخول، والجائزة المعروضة هي مجموع ما يحصل عليه الفائز.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp,
        )
        listOf(Triple(2, 6, 2), Triple(3, 10, 2), Triple(5, 16, 4)).forEach { (entry, prize, fee) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = PanelRaised),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.32f), RoundedCornerShape(18.dp)),
            ) {
                Row(
                    Modifier.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$entry Coins", color = Gold, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (english) "Winner prize $prize · Platform fee $fee" else "جائزة الفائز $prize · رسم المنصة $fee",
                            color = TextMuted, fontSize = 11.sp,
                        )
                    }
                    Button(
                        onClick = { onChoose(entry) },
                        enabled = !checkingBalance,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    ) {
                        Text(
                            if (checkingBalance) {
                                if (english) "Checking..." else "جارٍ التحقق..."
                            } else if (english) "Enter table" else "دخول الطاولة",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Text(
            if (english) "Coins are reserved only after all four seats are filled. If matchmaking expires, no entry is charged."
            else "لا يتم حجز Coins إلا بعد اكتمال المقاعد الأربعة. عند انتهاء البحث لا يتم خصم أي مبلغ.",
            color = Emerald, fontSize = 11.sp, lineHeight = 17.sp,
        )
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(if (english) "Back" else "رجوع", color = Gold)
        }
    }
}

@Composable
fun TrixLocalScreen(
    english: Boolean,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var state by remember { mutableStateOf(TrixEngine.newGame(random = Random.Default)) }
    val currentState by rememberUpdatedState(state)
    var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(
        state.kingdom, state.contract, state.currentTurn, state.status,
        state.doublePending, state.players.map { it.hand.size },
    ) {
        val snapshot = currentState
        if (snapshot.status == TrixStatus.GAME_OVER) return@LaunchedEffect
        delay(500)
        val fresh = currentState
        if (fresh.status == TrixStatus.DOUBLING) {
            val botSeat = fresh.doublePending.firstOrNull { it != 0 }
            if (botSeat != null) {
                state = TrixEngine.resolveDoubling(
                    fresh, botSeat, TrixEngine.eligibleDoubleCards(fresh, botSeat),
                )
            }
            return@LaunchedEffect
        }
        if (fresh.currentTurn == 0) return@LaunchedEffect
        if (fresh.status == TrixStatus.SELECTING) {
            val nextContract = TrixEngine.contracts.firstOrNull { it !in fresh.usedContracts }
            if (nextContract != null) state = TrixEngine.selectContract(fresh, fresh.kingIndex, nextContract)
        } else if (fresh.status == TrixStatus.PLAYING) {
            val legal = TrixEngine.legalCards(fresh, fresh.currentTurn)
            if (legal.isEmpty() && fresh.contract == TrixContract.TRIX) {
                state = TrixEngine.pass(fresh, fresh.currentTurn)
            } else if (fresh.currentTurn != 0) {
                val chosen = legal.minWithOrNull(
                    compareByDescending<TrixCard> { it.rank }.thenBy { it.suit.ordinal },
                )
                if (chosen != null) state = TrixEngine.playCard(fresh, fresh.currentTurn, chosen)
            }
        }
    }

    LaunchedEffect(state.deadlineAt, state.currentTurn, state.status, state.doublePending) {
        while (currentState.status != TrixStatus.GAME_OVER &&
            (currentState.status == TrixStatus.TRICK_REVEAL ||
                currentState.status == TrixStatus.DOUBLING && 0 in currentState.doublePending ||
                currentState.status == TrixStatus.PLAYING && currentState.currentTurn == 0) &&
            currentState.deadlineAt > System.currentTimeMillis()
        ) {
            clockNow = System.currentTimeMillis()
            delay(250)
        }
        val fresh = currentState
        if (fresh.status != TrixStatus.GAME_OVER && fresh.deadlineAt > 0 &&
            System.currentTimeMillis() >= fresh.deadlineAt &&
            (fresh.status == TrixStatus.TRICK_REVEAL ||
                fresh.status == TrixStatus.DOUBLING && 0 in fresh.doublePending ||
                fresh.status == TrixStatus.PLAYING && fresh.currentTurn == 0)
        ) state = TrixEngine.applyTimeout(fresh)
    }
    LaunchedEffect(state.deadlineAt, state.status) {
        while (currentState.status != TrixStatus.GAME_OVER) {
            clockNow = System.currentTimeMillis()
            delay(500)
        }
    }

    val remaining = if (state.deadlineAt == 0L) 0 else
        (((state.deadlineAt - clockNow).coerceAtLeast(0) + 999) / 1000).toInt().coerceAtMost(15)

    TrixTableScreen(
        state = state,
        mySeat = 0,
        english = english,
        secondsLeft = remaining,
        onPlayCard = { card -> runCatching { state = TrixEngine.playCard(currentState, 0, card) } },
        onResolveDoubles = { cards -> runCatching { state = TrixEngine.resolveDoubling(currentState, 0, cards) } },
        onSelectContract = { contract -> runCatching { state = TrixEngine.selectContract(currentState, 0, contract) } },
        onBack = onBack,
        onNewGame = { state = TrixEngine.newGame(random = Random.Default) },
    )
}

@Composable
fun TrixTableScreen(
    state: TrixState,
    mySeat: Int,
    english: Boolean,
    secondsLeft: Int,
    onPlayCard: (TrixCard) -> Unit,
    onResolveDoubles: (List<TrixCard>) -> Unit,
    onSelectContract: (TrixContract) -> Unit,
    onBack: () -> Unit,
    onNewGame: () -> Unit,
) {
    var showScores by remember { mutableStateOf(false) }
    var selectedDoubleCards by remember(state.kingdom, state.contract, mySeat) {
        mutableStateOf(emptySet<TrixCard>())
    }
    val player = state.players.getOrNull(mySeat)
    val myTurn = state.currentTurn == mySeat
    val currentLegal = TrixEngine.legalCards(state, mySeat).toSet()
    val eligibleDoubles = TrixEngine.eligibleDoubleCards(state, mySeat)
    val needsDoubleChoice = state.status == TrixStatus.DOUBLING && mySeat in state.doublePending
    val handSuitOrder = listOf(TrixSuit.SPADES, TrixSuit.HEARTS, TrixSuit.CLUBS, TrixSuit.DIAMONDS)
    val orderedHand = player?.hand.orEmpty().sortedWith(
        compareBy<TrixCard> { handSuitOrder.indexOf(it.suit) }.thenByDescending { it.rank },
    )
    var onlineRevealTrick by remember(mySeat, state.kingdom, state.contract) {
        mutableStateOf<TrixTrick?>(null)
    }
    var lastObservedTrickNumber by remember(mySeat, state.kingdom, state.contract) {
        mutableStateOf(state.trickHistory.lastOrNull()?.number ?: 0)
    }
    LaunchedEffect(
        state.kingdom,
        state.contract,
        state.trickHistory.lastOrNull()?.number,
        state.status,
    ) {
        val latest = state.trickHistory.lastOrNull()
        if (latest == null) {
            lastObservedTrickNumber = 0
            if (state.status != TrixStatus.TRICK_REVEAL) onlineRevealTrick = null
            return@LaunchedEffect
        }
        if (latest.number > lastObservedTrickNumber) {
            lastObservedTrickNumber = latest.number
            if (state.status != TrixStatus.TRICK_REVEAL) {
                onlineRevealTrick = latest
                delay(TrixEngine.TRICK_REVEAL_MS)
                if (onlineRevealTrick?.number == latest.number) onlineRevealTrick = null
            } else {
                onlineRevealTrick = null
            }
        }
    }
    val isShowingReveal = state.status == TrixStatus.TRICK_REVEAL || onlineRevealTrick != null
    val shownTrick = when {
        state.status == TrixStatus.TRICK_REVEAL -> state.trickPlays
        onlineRevealTrick != null -> onlineRevealTrick!!.plays
        else -> state.trickPlays
    }
    val previousTrick = state.trickHistory.lastOrNull().takeUnless { isShowingReveal }
    val isTrix = state.contract == TrixContract.TRIX

    Column(
        Modifier.fillMaxSize()
            .background(TrixBackground)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Score positions use absolute left/right anchors, independent of language.
            TrixSeatScoreMap(state, mySeat, english)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SHAM PLAY  •  TRIX",
                    color = Gold,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.3.sp,
                )
                Text(
                    if (english) "Kingdom ${state.kingdom + 1} / 4" else "المملكة ${state.kingdom + 1} من 4",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (state.status != TrixStatus.SELECTING) {
                    Text(
                        state.contract?.let { if (english) it.english else it.arabic }.orEmpty(),
                        color = Color(0xFFFFDE97),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            TextButton(
                onClick = { showScores = true },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 5.dp, vertical = 3.dp),
            ) {
                Text(if (english) "SCORES" else "النقاط", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 9.sp)
            }
        }

        // Doubled cards stay in a compact public strip above the felt, never over the play area.
        if (state.doubledCards.isNotEmpty()) {
            TrixPublicDoubleRibbon(state, english)
        }
        if (!isTrix && previousTrick != null) {
            TrixPreviousTrick(
                state = state,
                trick = previousTrick,
                english = english,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Green felt table. Only the three opponents have portrait medallions;
        // the local player's place is represented by the hand at the bottom.
        Box(
            Modifier.weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(29.dp))
                .background(FeltBrush)
                .border(
                    3.dp,
                    Brush.linearGradient(listOf(Color(0xFFFFE7A0), Color(0xFF9B6728), Gold, Color(0xFF5C3A17))),
                    RoundedCornerShape(29.dp),
                )
                .padding(5.dp)
                .border(1.dp, Color(0xFFFFD978).copy(alpha = 0.55f), RoundedCornerShape(24.dp)),
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val spacing = 8.dp.toPx()
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.025f),
                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                            end = androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                            strokeWidth = 0.55.dp.toPx(),
                        )
                        x += spacing
                    }
                    var y = -size.width
                    while (y < size.height) {
                        drawLine(
                            color = Color(0xFF041D17).copy(alpha = 0.035f),
                            start = androidx.compose.ui.geometry.Offset(0f, y),
                            end = androidx.compose.ui.geometry.Offset(size.width, y + size.width),
                            strokeWidth = 0.65.dp.toPx(),
                        )
                        y += spacing * 1.35f
                    }
                }
                TrixOpponentSeat(
                    state = state,
                    seat = (mySeat + 2) % 4,
                    english = english,
                    active = state.currentTurn == (mySeat + 2) % 4,
                    secondsLeft = secondsLeft,
                    compact = false,
                    cardsHorizontal = true,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp),
                )
                TrixOpponentSeat(
                    state = state,
                    seat = (mySeat + 3) % 4,
                    english = english,
                    active = state.currentTurn == (mySeat + 3) % 4,
                    secondsLeft = secondsLeft,
                    compact = true,
                    cardsHorizontal = false,
                    cardsNearCenter = true,
                    modifier = Modifier.align(AbsoluteAlignment.CenterLeft).padding(start = 1.dp),
                )
                TrixOpponentSeat(
                    state = state,
                    seat = (mySeat + 1) % 4,
                    english = english,
                    active = state.currentTurn == (mySeat + 1) % 4,
                    secondsLeft = secondsLeft,
                    compact = true,
                    cardsHorizontal = false,
                    cardsNearCenter = false,
                    modifier = Modifier.align(AbsoluteAlignment.CenterRight).padding(end = 1.dp),
                )

                // The local seat has no avatar. Its score/name remain in the seat map.
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
                    color = Color(0xFF09231D).copy(alpha = 0.82f),
                    shape = RoundedCornerShape(15.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (myTurn) Gold else Color(0xFFCEAD6A).copy(alpha = 0.32f),
                    ),
                ) {
                    Text(
                        (if (english) "YOU" else "أنت") + "  •  ${player?.score ?: 0}",
                        color = if (myTurn) Color(0xFFFFE3A0) else Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }

                if (state.status != TrixStatus.SELECTING && state.status != TrixStatus.DOUBLING) {
                Column(
                    Modifier.align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isTrix) 68.dp else 86.dp,
                            vertical = if (isTrix) 52.dp else 58.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Surface(
                        color = Color(0xFF071F1B).copy(alpha = 0.72f),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = 0.34f)),
                    ) {
                        Text(
                            if (isTrix) {
                                if (english) "TRIX BOARD" else "لوحة التركس"
                            } else if (isShowingReveal) {
                                if (english) "LAST TRICK · ${state.trickHistory.lastOrNull()?.number ?: 0}"
                                else "الدق الأخير · ${state.trickHistory.lastOrNull()?.number ?: 0}"
                            } else if (english) "CURRENT TRICK" else "الدق الحالي",
                            color = Color(0xFFFFE3A0),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    if (isTrix) {
                        TrixBoardView(state, english)
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(104.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (shownTrick.isEmpty()) {
                                Text(
                                    if (english) "Waiting for the first card" else "بانتظار أول ورقة",
                                    color = Color.White.copy(alpha = 0.64f),
                                    fontSize = 9.sp,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    shownTrick.forEach { play ->
                                        val relativeSeat = (play.playerIndex - mySeat + 4) % 4
                                        val seatAlignment = when (relativeSeat) {
                                            0 -> Alignment.BottomCenter
                                            3 -> Alignment.CenterStart
                                            2 -> Alignment.TopCenter
                                            else -> Alignment.CenterEnd
                                        }
                                        TrixPlayedCard(
                                            play = play,
                                            playerName = state.players[play.playerIndex].name,
                                            doubled = play.card.key in state.doubledCards,
                                            modifier = Modifier.align(seatAlignment).padding(3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
                }

                if (state.status == TrixStatus.SELECTING) {
                    TrixContractChooser(
                        state = state, mySeat = mySeat, english = english,
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp, vertical = 10.dp),
                        onSelect = onSelectContract,
                    )
                } else if (state.status == TrixStatus.DOUBLING) {
                    if (needsDoubleChoice) {
                        TrixDoublePicker(
                            english = english,
                            cards = eligibleDoubles,
                            selected = selectedDoubleCards,
                            secondsLeft = secondsLeft,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp, vertical = 8.dp),
                            onToggle = { card ->
                                selectedDoubleCards = if (card in selectedDoubleCards) selectedDoubleCards - card
                                    else selectedDoubleCards + card
                            },
                            onConfirm = { onResolveDoubles(selectedDoubleCards.toList()); selectedDoubleCards = emptySet() },
                            onSkip = { onResolveDoubles(emptyList()); selectedDoubleCards = emptySet() },
                        )
                    } else {
                        TrixDoubleWaiting(english, Modifier.align(Alignment.Center).padding(horizontal = 18.dp))
                    }
                }
            }
        }

        // Wide, evenly-sized card faces: all 13 remain on screen at once.
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2B)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, Color(0xFFB98845).copy(alpha = 0.67f), RoundedCornerShape(14.dp)),
        ) {
            Column(
                Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (english) "YOUR HAND  •  ${player?.hand?.size ?: 0}/13"
                        else "أوراقك  •  ${player?.hand?.size ?: 0}/13",
                        color = Color(0xFFFFE3A0),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                    )
                    if (myTurn && state.status == TrixStatus.PLAYING) {
                        Text(
                            if (english) "${secondsLeft}s" else "${secondsLeft}ث",
                            color = if (secondsLeft <= 5) Color(0xFFFF9A7B) else Gold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                        )
                    }
                }
                if (isShowingReveal) {
                    Box(
                        Modifier.fillMaxWidth().height(54.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (english) "Showing the completed trick…" else "نعرض أوراق الدق المكتمل…",
                            color = Color(0xFFFFE3A0),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy((-10).dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            orderedHand.forEach { card ->
                                TrixHandCard(
                                    card = card,
                                    enabled = myTurn && state.status == TrixStatus.PLAYING && card in currentLegal,
                                    canDouble = false,
                                    modifier = Modifier.width(35.dp),
                                    onClick = { onPlayCard(card) },
                                    onDouble = {},
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).height(36.dp),
                shape = RoundedCornerShape(11.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF98703D)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(3.dp),
            ) {
                Text(if (english) "Leave table" else "مغادرة الطاولة", color = TextMuted, fontSize = 9.sp)
            }
            Text(
                if (state.status == TrixStatus.GAME_OVER) {
                    if (english) "Final result" else "النتيجة النهائية"
                } else if (isShowingReveal) {
                    if (english) "Showing last trick" else "عرض الدق الأخير"
                } else if (myTurn) {
                    if (english) "Your turn · $secondsLeft sec" else "دورك · $secondsLeft ثانية"
                } else {
                    if (english) "Waiting for ${state.players[state.currentTurn].name}" else "بانتظار ${state.players[state.currentTurn].name}"
                },
                color = if (myTurn) Gold else TextMuted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1.3f),
                textAlign = TextAlign.Center,
            )
        }

        if (state.status == TrixStatus.GAME_OVER) {
            val winner = state.winnerIndex?.let { state.players[it].name }.orEmpty()
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        if (english) "Winner: $winner" else "الفائز: $winner",
                        color = Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Button(onClick = onNewGame, modifier = Modifier.fillMaxWidth()) {
                        Text(if (english) "New game" else "لعبة جديدة")
                    }
                }
            }
        }
    }

    if (showScores) {
        AlertDialog(
            onDismissRequest = { showScores = false },
            title = { Text(if (english) "Table scores" else "نتائج الطاولة", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    state.players.sortedByDescending { it.score }.forEachIndexed { index, p ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${index + 1}. ${p.name}", color = TextPrimary, fontSize = 12.sp)
                            Text(p.score.toString(), color = if (p.score >= 0) Emerald else Color(0xFFFF8B8B), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showScores = false }) {
                    Text(if (english) "Close" else "إغلاق", color = Gold)
                }
            },
            containerColor = Panel,
        )
    }
}

@Composable
private fun TrixContractChooser(
    state: TrixState,
    mySeat: Int,
    english: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (TrixContract) -> Unit,
) {
    val waiting = state.kingIndex != mySeat
    Card(
        modifier = modifier.fillMaxWidth().border(1.4.dp, Color(0xFFFFD98A).copy(alpha = 0.85f), RoundedCornerShape(17.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xF20A211D)),
        shape = RoundedCornerShape(17.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (english) "${state.players[state.kingIndex].name} · chooses the contract"
                else "تسمية صاحب المملكة · ${state.players[state.kingIndex].name}",
                color = Color(0xFFFFE4A4), fontSize = 11.sp, fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            if (!waiting) {
                TrixEngine.contracts.filterNot { it in state.usedContracts }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { contract ->
                            Button(
                                onClick = { onSelect(contract) },
                                modifier = Modifier.weight(1f).height(38.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 3.dp, vertical = 1.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF765322), contentColor = Color.White),
                                shape = RoundedCornerShape(9.dp),
                            ) {
                                Text(if (english) contract.english else contract.arabic, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                Text(
                    if (english) "Waiting for the kingdom owner to name a contract"
                    else "بانتظار صاحب المملكة ليختار الطلبة",
                    color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TrixDoublePicker(
    english: Boolean,
    cards: List<TrixCard>,
    selected: Set<TrixCard>,
    secondsLeft: Int,
    modifier: Modifier = Modifier,
    onToggle: (TrixCard) -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth().border(1.4.dp, Color(0xFFFFD98A).copy(alpha = 0.9f), RoundedCornerShape(17.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xF20A211D)),
        shape = RoundedCornerShape(17.dp),
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                if (english) "DOUBLE YOUR PENALTY CARDS?" else "هل تريد تدبيل أوراقك؟",
                color = Color(0xFFFFE4A4), fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            )
            Text(
                if (english) "Select the King or Queens you want to double. Opponents will see your choice."
                else "اختر الشيخ أو البنات التي تريد تدبيلها. ستظهر الأوراق المدبّلة لجميع اللاعبين.",
                color = Color.White.copy(alpha = 0.78f), fontSize = 9.sp, lineHeight = 14.sp, textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                cards.forEach { card ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TrixCardTile(card, enabled = true, compact = true, onClick = { onToggle(card) })
                        OutlinedButton(
                            onClick = { onToggle(card) },
                            modifier = Modifier.height(26.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                        ) {
                            Text(if (card in selected) "✓ ×2" else "×2", color = if (card in selected) Gold else TextPrimary, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            Text(if (english) "${secondsLeft}s remaining" else "باقي ${secondsLeft} ثانية",
                color = if (secondsLeft <= 5) Color(0xFFFFA08C) else Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onConfirm, enabled = selected.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(34.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
                ) { Text(if (english) "Double selected" else "تدبيل المحدد", fontSize = 9.sp, fontWeight = FontWeight.Black) }
                OutlinedButton(
                    onClick = onSkip, modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
                ) { Text(if (english) "No doubling" else "بدون تدبيل", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun TrixDoubleWaiting(english: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.65f), RoundedCornerShape(15.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xF20A211D)),
        shape = RoundedCornerShape(15.dp),
    ) {
        Text(
            if (english) "Waiting for players holding eligible cards to decide on doubling..."
            else "بانتظار اللاعبين الذين لديهم أوراق قابلة للتدبيل ليختاروا...",
            color = Color(0xFFFFE4A4), fontSize = 10.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.padding(13.dp),
        )
    }
}

@Composable
private fun TrixPublicDoubleRibbon(state: TrixState, english: Boolean) {
    if (state.doubledCards.isEmpty()) return
    val suitOrder = listOf(TrixSuit.HEARTS, TrixSuit.SPADES, TrixSuit.DIAMONDS, TrixSuit.CLUBS)
    val playedKeys = buildSet {
        state.trickHistory.flatMap { it.plays }.forEach { add(it.card.key) }
        state.trickPlays.forEach { add(it.card.key) }
    }
    val orderedDoubles = state.doubledCards.entries.sortedWith(
        compareBy<Map.Entry<String, Int>> { it.value }
            .thenBy { entry ->
                val suit = runCatching { TrixSuit.valueOf(entry.key.substringBefore(":")) }.getOrNull()
                suit?.let(suitOrder::indexOf) ?: Int.MAX_VALUE
            }
            .thenByDescending { it.key.substringAfter(":").toIntOrNull() ?: 0 },
    )
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            if (english) "PUBLIC DOUBLES" else "التدبيل المكشوف",
            color = Color(0xFFFFDA82),
            fontSize = 7.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.fillMaxWidth(),
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                orderedDoubles.forEach { (key, owner) ->
                    val suit = runCatching { TrixSuit.valueOf(key.substringBefore(":")) }.getOrNull()
                    val rank = key.substringAfter(":").toIntOrNull()
                    if (suit != null && rank != null && owner in state.players.indices) {
                        val wasPlayed = key in playedKeys
                        val suitColor = if (suit.isRed) Color(0xFFFF9A9A) else Color(0xFFFFF1D4)
                        Surface(
                            color = Color(0xFF08251F).copy(alpha = if (wasPlayed) 0.5f else 0.96f),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                0.8.dp,
                                Gold.copy(alpha = if (wasPlayed) 0.22f else 0.66f),
                            ),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    TrixCard(suit, rank).display,
                                    color = suitColor.copy(alpha = if (wasPlayed) 0.48f else 1f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Text(
                                    state.players[owner].name.take(4),
                                    color = Color.White.copy(alpha = if (wasPlayed) 0.42f else 0.76f),
                                    fontSize = 6.sp,
                                    maxLines = 1,
                                )
                                Text(
                                    "×2",
                                    color = Gold.copy(alpha = if (wasPlayed) 0.5f else 1f),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrixSeatScoreMap(state: TrixState, mySeat: Int, english: Boolean) {
    val top = state.players[(mySeat + 2) % 4]
    // The server advances to seat +3; that seat is always shown on the local player's left.
    val left = state.players[(mySeat + 3) % 4]
    val right = state.players[(mySeat + 1) % 4]
    val you = state.players[mySeat]
    Box(Modifier.width(88.dp).height(69.dp)) {
        TrixScorePill(if (english) "TOP" else "أعلى", top.score, Modifier.align(Alignment.TopCenter))
        TrixScorePill(if (english) "L" else "يسار", left.score, Modifier.align(AbsoluteAlignment.CenterLeft))
        TrixScorePill(if (english) "R" else "يمين", right.score, Modifier.align(AbsoluteAlignment.CenterRight))
        TrixScorePill(if (english) "YOU" else "أنت", you.score, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TrixScorePill(label: String, score: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color(0xFF091D1B).copy(alpha = 0.92f),
        shape = RoundedCornerShape(5.dp),
        border = androidx.compose.foundation.BorderStroke(0.7.dp, Color(0xFFCDA65B).copy(alpha = 0.72f)),
    ) {
        Text(
            "$label  $score",
            color = if (score >= 0) Color(0xFFFFE2A0) else Color(0xFFFFB0A8),
            fontSize = 6.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun TrixOpponentSeat(
    state: TrixState,
    seat: Int,
    english: Boolean,
    active: Boolean,
    secondsLeft: Int,
    compact: Boolean,
    cardsHorizontal: Boolean,
    cardsNearCenter: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val player = state.players[seat]
    if (!compact) {
        Column(
            modifier = modifier
                .width(148.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF071A17).copy(alpha = 0.56f))
                .border(0.8.dp, Gold.copy(alpha = if (active) 0.74f else 0.24f), RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TrixAvatar(player.name, active, secondsLeft, 44.dp)
            Text(player.name, color = if (active) Color(0xFFFFE6A5) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${player.cardsRemaining ?: player.hand.size}  •  ${player.score}", color = Color(0xFFEBD7AA), fontSize = 7.sp)
            if (cardsHorizontal) TrixCardBacksHorizontal(player.cardsRemaining ?: player.hand.size)
        }
    } else {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = modifier
                    .width(78.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF071A17).copy(alpha = 0.56f))
                    .border(0.8.dp, Gold.copy(alpha = if (active) 0.74f else 0.24f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .animateContentSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!cardsNearCenter) TrixCardBacksVertical(player.cardsRemaining ?: player.hand.size)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    TrixAvatar(player.name, active, secondsLeft, 34.dp)
                    Text(player.name.take(7), color = if (active) Color(0xFFFFE6A5) else Color.White, fontSize = 6.sp, maxLines = 1)
                    Text(player.score.toString(), color = Color(0xFFEBD7AA), fontSize = 7.sp)
                }
                if (cardsNearCenter) TrixCardBacksVertical(player.cardsRemaining ?: player.hand.size)
            }
        }
    }
}

@Composable
private fun TrixCardBacksHorizontal(count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy((-12).dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceIn(0, 13)) {
            TrixCardBack(Modifier.width(18.dp).height(27.dp))
        }
    }
}

@Composable
private fun TrixCardBacksVertical(count: Int) {
    Column(verticalArrangement = Arrangement.spacedBy((-17).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(count.coerceIn(0, 13)) {
            TrixCardBack(Modifier.width(15.dp).height(22.dp))
        }
    }
}

@Composable
private fun TrixCardBack(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFB72E3D), Color(0xFF6D1422), Color(0xFF9B1E2D))))
            .border(0.8.dp, Color(0xFF4A111A), RoundedCornerShape(3.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 5.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(
                    color = Color(0xFFFFD4B4).copy(alpha = 0.22f),
                    start = androidx.compose.ui.geometry.Offset(x, 0f),
                    end = androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                    strokeWidth = 0.65.dp.toPx(),
                )
                drawLine(
                    color = Color(0xFF3E0B17).copy(alpha = 0.24f),
                    start = androidx.compose.ui.geometry.Offset(x + size.height, 0f),
                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                    strokeWidth = 0.65.dp.toPx(),
                )
                x += gap
            }
            val inset = 2.dp.toPx()
            drawRoundRect(
                color = Color(0xFFFFD28B).copy(alpha = 0.9f),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - 2f * inset, size.height - 2f * inset),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFFFFE3A0).copy(alpha = 0.7f),
                radius = size.minDimension * 0.14f,
                center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx()),
            )
        }
        Box(
            Modifier.fillMaxSize().padding(4.dp)
                .border(0.45.dp, Color(0xFFFFD8A1).copy(alpha = 0.58f), RoundedCornerShape(2.dp)),
        ) { }
    }
}
@Composable
private fun TrixAvatar(
    name: String,
    active: Boolean,
    secondsLeft: Int,
    size: androidx.compose.ui.unit.Dp,
) {
    val ringProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) secondsLeft.coerceIn(0, 15) / 15f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180),
        label = "trix-turn-ring",
    )
    val medallion = listOf(
        Color(0xFF315F58), Color(0xFF5A3655), Color(0xFF3D4D73), Color(0xFF72512E),
    )
    val tint = medallion[(name.firstOrNull()?.code ?: 0) % medallion.size]
    Box(Modifier.size(size + 10.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = 3.5.dp.toPx()
            drawArc(
                color = Color(0x66D5A44A),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth),
            )
            if (active) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFFFFF0B5), Color(0xFFFFC84E), Color(0xFF9A5E16), Color(0xFFFFE9A0)),
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress,
                    useCenter = false,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeWidth + 1.2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    ),
                )
            }
        }
        Box(
            Modifier.padding(6.dp)
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(tint, Color(0xFF101A29))))
                .border(1.5.dp, Color(0xFFFFD98A), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "♟",
                color = Color(0xFFFFE9B5),
                fontSize = if (size < 46.dp) 15.sp else 18.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
private fun TrixPlayedCard(
    play: TrixPlay,
    playerName: String,
    doubled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(playerName.take(6), color = Color.White, fontSize = 6.sp, maxLines = 1)
        AnimatedContent(
            targetState = play.card,
            transitionSpec = {
                (slideInVertically { it } + fadeIn()) togetherWith
                    (slideOutVertically { -it } + fadeOut())
            },
            label = "trix-played-card-flight",
        ) { card ->
            TrixCardTile(card, enabled = false, compact = true, onClick = {})
        }
        if (doubled) Text("×2", color = Gold, fontSize = 7.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun TrixPreviousTrick(
    state: TrixState,
    trick: TrixTrick,
    english: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.border(0.8.dp, Gold.copy(alpha = 0.48f), RoundedCornerShape(10.dp)),
        color = Color(0xFF071C18).copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (english) "PREVIOUS TRICK  •  ${trick.number}" else "الدق السابق  •  ${trick.number}",
                    color = Gold,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    (if (english) "Won by " else "أخذها ") + state.players[trick.winnerIndex].name,
                    color = Color(0xFF95DBB1),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trick.plays.forEach { play ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            TrixBoardCardFace(play.card)
                            Text(
                                state.players[play.playerIndex].name.take(6),
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 6.sp,
                                maxLines = 1,
                            )
                            if (play.card.key in state.doubledCards) {
                                Text("×2", color = Gold, fontSize = 6.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrixBoardView(state: TrixState, english: Boolean) {
    // Match the source table's suit lanes: spades, hearts, clubs, diamonds.
    // The Jack opens a lane; thereafter only the two exposed ends are playable.
    val order = listOf(14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().height(174.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(TrixSuit.SPADES, TrixSuit.HEARTS, TrixSuit.CLUBS, TrixSuit.DIAMONDS).forEach { suit ->
            val placed = state.trixBoard[suit].orEmpty()
            val nextRanks = if (placed.isEmpty()) {
                setOf(11)
            } else {
                setOf((placed.minOrNull() ?: 2) - 1, (placed.maxOrNull() ?: 14) + 1)
                    .filter { it in 2..14 }.toSet()
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((-23).dp),
            ) {
                order.forEach { rank ->
                    when {
                        rank in placed -> TrixBoardCardFace(TrixCard(suit, rank))
                        rank in nextRanks -> TrixBoardSlot(TrixCard(suit, rank), highlighted = true)
                    }
                }
            }
            }
        }
    }
    Text(
        if (english) "Open each suit with J, then extend the sequence one adjacent rank at either end."
        else "ابدأ كل نوع بالولد J، ثم أضف الورقة المجاورة لأحد طرفي التسلسل.",
        color = Color.White.copy(alpha = 0.68f),
        fontSize = 7.sp,
        lineHeight = 10.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TrixBoardCardFace(card: TrixCard) {
    val suitColor = if (card.suit.isRed) Color(0xFFC52E40) else Color(0xFF17243A)
    Surface(
        modifier = Modifier.width(23.dp).height(34.dp),
        color = Color(0xFFFFFCF4),
        shape = RoundedCornerShape(3.dp),
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(0.65.dp, Color(0xFFD0BE99)),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 1.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(card.label, color = suitColor, fontSize = 7.sp, fontWeight = FontWeight.Black)
            Text(card.suit.symbol, color = suitColor, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(card.label, color = suitColor, fontSize = 6.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun TrixBoardSlot(card: TrixCard, highlighted: Boolean) {
    val accent = if (highlighted) Color(0xFF70E0A2) else Color.Transparent
    Surface(
        modifier = Modifier.width(23.dp).height(34.dp),
        color = Color(0xFF0A3028).copy(alpha = 0.72f),
        shape = RoundedCornerShape(3.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, accent.copy(alpha = 0.88f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(card.label, color = Color.White.copy(alpha = 0.75f), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                Text(card.suit.symbol, color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun TrixHandCard(
    card: TrixCard,
    enabled: Boolean,
    canDouble: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDouble: () -> Unit,
) {
    Box(modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth()
                .height(52.dp)
                .clickable(enabled = enabled, onClick = onClick),
            color = Color(0xFFFFFCF4),
            shape = RoundedCornerShape(5.dp),
            shadowElevation = if (enabled) 5.dp else 1.dp,
            border = androidx.compose.foundation.BorderStroke(
                if (enabled) 1.4.dp else 0.55.dp,
                if (enabled) Color(0xFFFFD978) else Color(0xFFC2B69E),
            ),
        ) {
            TrixCardFaceContent(card, compact = false)
        }
        if (canDouble) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .size(width = 18.dp, height = 13.dp)
                    .clickable(onClick = onDouble),
                color = Color(0xFFB47A20),
                shape = RoundedCornerShape(3.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("×2", color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
@Composable
private fun TrixCardTile(
    card: TrixCard,
    enabled: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(if (compact) 40.dp else 46.dp)
            .height(if (compact) 59.dp else 68.dp)
            .clickable(enabled = enabled, onClick = onClick),
        color = Color(0xFFFFFCF4),
        shape = RoundedCornerShape(5.dp),
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(0.7.dp, Color(0xFFC5B79A)),
    ) {
        TrixCardFaceContent(card, compact = compact)
    }
}

@Composable
private fun TrixCardFaceContent(card: TrixCard, compact: Boolean) {
    val suitColor = if (card.suit.isRed) Color(0xFFC52E40) else Color(0xFF17243A)
    val courtMark = when (card.rank) {
        11 -> "♘"
        12 -> "♕"
        13 -> "♔"
        14 -> "A"
        else -> ""
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 2.dp.toPx()
            drawRoundRect(
                color = Color(0xFFFFF8E9),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFFD1B77F).copy(alpha = 0.11f),
                radius = minOf(size.width, size.height) * 0.22f,
                center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
            )
            drawLine(
                color = Color(0xFFD1B77F).copy(alpha = 0.2f),
                start = androidx.compose.ui.geometry.Offset(size.width * 0.24f, size.height * 0.5f),
                end = androidx.compose.ui.geometry.Offset(size.width * 0.76f, size.height * 0.5f),
                strokeWidth = 0.7.dp.toPx(),
            )
        }
        Column(
            Modifier.fillMaxSize().padding(if (compact) 3.dp else 3.5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy((-2).dp)) {
                    Text(card.label, color = suitColor, fontSize = if (compact) 8.sp else 9.sp, fontWeight = FontWeight.Black, lineHeight = 9.sp)
                    Text(card.suit.symbol, color = suitColor, fontSize = if (compact) 8.sp else 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (courtMark.isNotEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((-3).dp)) {
                        Text(courtMark, color = suitColor, fontSize = if (compact) 19.sp else 24.sp, fontWeight = FontWeight.Black)
                        Text(card.suit.symbol, color = suitColor, fontSize = if (compact) 11.sp else 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        card.suit.symbol,
                        color = suitColor,
                        fontSize = if (compact) 18.sp else 22.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy((-2).dp),
            ) {
                Text(card.suit.symbol, color = suitColor, fontSize = if (compact) 7.sp else 8.sp, fontWeight = FontWeight.Bold)
                Text(card.label, color = suitColor, fontSize = if (compact) 8.sp else 9.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

