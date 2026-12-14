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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
                Text(
                    if (english) "King of Hearts · Queens · Diamonds · Tricks · Trix"
                    else "شيخ الكبة · بنات · ديناري · لطوش · تركس",
                    color = TextPrimary, fontSize = 12.sp, lineHeight = 19.sp,
                )
                Text(
                    if (english) "The kingdom owner chooses which contract to play next."
                    else "صاحب المملكة يختار الطلبة التالية من الطلبات التي لم تُلعب بعد.",
                    color = TextMuted, fontSize = 10.sp,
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

    LaunchedEffect(state.kingdom, state.contract, state.currentTurn, state.status, state.players.map { it.hand.size }) {
        val snapshot = currentState
        if (snapshot.status == TrixStatus.GAME_OVER || snapshot.currentTurn == 0) return@LaunchedEffect
        delay(700)
        val fresh = currentState
        if (fresh.status == TrixStatus.SELECTING && fresh.currentTurn != 0) {
            val nextContract = TrixEngine.contracts.firstOrNull { it !in fresh.usedContracts }
            if (nextContract != null) {
                state = TrixEngine.selectContract(fresh, fresh.kingIndex, nextContract)
            }
        } else if (fresh.status == TrixStatus.PLAYING && fresh.currentTurn != 0) {
            val legal = TrixEngine.legalCards(fresh, fresh.currentTurn)
            state = if (fresh.contract == TrixContract.TRIX && legal.isEmpty()) {
                TrixEngine.pass(fresh, fresh.currentTurn)
            } else {
                val chosen = legal.minWithOrNull(
                    compareByDescending<TrixCard> { it.rank }.thenBy { it.suit.ordinal },
                )
                if (chosen != null) TrixEngine.playCard(fresh, fresh.currentTurn, chosen) else fresh
            }
        }
    }

    LaunchedEffect(state.deadlineAt, state.currentTurn, state.status) {
        while (currentState.status != TrixStatus.GAME_OVER &&
            currentState.currentTurn == 0 && currentState.deadlineAt > System.currentTimeMillis()
        ) {
            clockNow = System.currentTimeMillis()
            delay(250)
        }
        val fresh = currentState
        if (fresh.status != TrixStatus.GAME_OVER && fresh.currentTurn == 0 &&
            fresh.deadlineAt > 0 && System.currentTimeMillis() >= fresh.deadlineAt
        ) {
            state = TrixEngine.applyTimeout(fresh)
        }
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
        onPass = { runCatching { state = TrixEngine.pass(currentState, 0) } },
        onDouble = { card -> runCatching { state = TrixEngine.doubleCard(currentState, 0, card) } },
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
    onPass: () -> Unit,
    onDouble: (TrixCard) -> Unit,
    onSelectContract: (TrixContract) -> Unit,
    onBack: () -> Unit,
    onNewGame: () -> Unit,
) {
    var showScores by remember { mutableStateOf(false) }
    val player = state.players.getOrNull(mySeat)
    val myTurn = state.currentTurn == mySeat
    val currentLegal = TrixEngine.legalCards(state, mySeat).toSet()
    val shownTrick = state.trickPlays
    val previousTrick = state.trickHistory.lastOrNull()
    val isTrix = state.contract == TrixContract.TRIX

    Column(
        Modifier.fillMaxSize()
            .background(TrixBackground)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SHAM PLAY  •  TRIX",
                    color = Gold,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.4.sp,
                )
                Text(
                    if (english) "Kingdom ${state.kingdom + 1} / 4" else "المملكة ${state.kingdom + 1} من 4",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    state.contract?.let { if (english) it.english else it.arabic }
                        ?: if (english) "Select contract" else "اختر الطلبة",
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        state.status == TrixStatus.GAME_OVER ->
                            if (english) "Game completed" else "انتهت اللعبة"
                        myTurn -> if (english) "Your turn" else "دورك الآن"
                        else -> if (english) "${state.players[state.currentTurn].name}'s turn"
                            else "دور ${state.players[state.currentTurn].name}"
                    },
                    color = if (myTurn) Color(0xFFFFD978) else TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            TextButton(
                onClick = { showScores = true },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 5.dp, vertical = 3.dp),
            ) {
                Text(if (english) "SCORES" else "النقاط", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
        }

        if (state.status == TrixStatus.SELECTING) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF172235)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
                    .border(1.dp, Gold.copy(alpha = 0.48f), RoundedCornerShape(14.dp)),
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (english) "${state.players[state.kingIndex].name} chooses the next contract"
                        else "صاحب المملكة: ${state.players[state.kingIndex].name} — اختر الطلبة",
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (state.kingIndex == mySeat) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TrixEngine.contracts.filterNot { it in state.usedContracts }.forEach { contract ->
                                Button(
                                    onClick = { onSelectContract(contract) },
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF765322),
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        if (english) contract.english.take(7) else contract.arabic,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            if (english) "Waiting for the kingdom owner..." else "بانتظار اختيار صاحب المملكة...",
                            color = TextMuted,
                            fontSize = 9.sp,
                        )
                    }
                }
            }
        }

        // Luxury felt table: four seats are anchored around the play area.
        Box(
            Modifier.weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(FeltBrush)
                .border(
                    3.dp,
                    Brush.linearGradient(listOf(Color(0xFFFFE7A0), Color(0xFF9B6728), Gold, Color(0xFF5C3A17))),
                    RoundedCornerShape(30.dp),
                )
                .padding(5.dp)
                .border(1.dp, Color(0xFFFFD978).copy(alpha = 0.55f), RoundedCornerShape(25.dp)),
        ) {
            Box(Modifier.fillMaxSize()) {
                // Seats: top, left, right and the local player at the bottom.
                TrixSeatChip(
                    state, (mySeat + 2) % 4, english,
                    highlight = state.currentTurn == (mySeat + 2) % 4,
                    secondsLeft = secondsLeft,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
                )
                TrixSeatChip(
                    state, (mySeat + 3) % 4, english,
                    highlight = state.currentTurn == (mySeat + 3) % 4,
                    secondsLeft = secondsLeft,
                    compact = true,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 2.dp),
                )
                TrixSeatChip(
                    state, (mySeat + 1) % 4, english,
                    highlight = state.currentTurn == (mySeat + 1) % 4,
                    secondsLeft = secondsLeft,
                    compact = true,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
                )
                TrixSeatChip(
                    state, mySeat, english,
                    highlight = myTurn,
                    secondsLeft = secondsLeft,
                    self = true,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
                )

                Column(
                    Modifier.align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 68.dp, vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = Color(0xFF071F1B).copy(alpha = 0.72f),
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = 0.38f)),
                    ) {
                        Text(
                            if (isTrix) {
                                if (english) "TRIX BOARD" else "لوحة التركس"
                            } else if (english) {
                                "CURRENT TRICK"
                            } else {
                                "الدق الحالي"
                            },
                            color = Color(0xFFFFE3A0),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }

                    if (isTrix) {
                        TrixBoardView(state, english)
                    } else {
                        AnimatedContent(
                            targetState = shownTrick,
                            transitionSpec = {
                                (slideInVertically { it / 2 } + fadeIn()) togetherWith
                                    (slideOutVertically { -it / 2 } + fadeOut())
                            },
                            label = "trix-card-flight",
                        ) { animatedPlays ->
                            if (animatedPlays.isEmpty()) {
                                Text(
                                    if (english) "Waiting for the first card" else "بانتظار أول ورقة",
                                    color = Color.White.copy(alpha = 0.66f),
                                    fontSize = 9.sp,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    animatedPlays.forEach { play ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                state.players[play.playerIndex].name.take(6),
                                                color = Color.White,
                                                fontSize = 7.sp,
                                                maxLines = 1,
                                            )
                                            TrixCardTile(play.card, enabled = false, compact = true, onClick = {})
                                            if (play.card.key in state.doubledCards) {
                                                Text("×2", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.doubledCards.isNotEmpty()) {
                        Text(
                            state.doubledCards.entries.joinToString("   ") { (key, owner) ->
                                val rank = key.substringAfter(":").toIntOrNull()
                                val suit = key.substringBefore(":").let {
                                    runCatching { TrixSuit.valueOf(it) }.getOrNull()
                                }
                                val cardLabel = if (rank != null && suit != null) TrixCard(suit, rank).display else key
                                "${state.players[owner].name.take(5)} ×2 $cardLabel"
                            },
                            color = Color(0xFFFFDA82),
                            fontSize = 7.sp,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (!isTrix && previousTrick != null) {
                        TrixPreviousTrick(
                            state = state,
                            trick = previousTrick,
                            english = english,
                        )
                    }
                }
            }
        }

        // A fixed 13-card strip: each card gets its own width; no horizontal scrolling or clipped cards.
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101A2C)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, Color(0xFFB98845).copy(alpha = 0.62f), RoundedCornerShape(16.dp)),
        ) {
            Column(Modifier.padding(horizontal = 6.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (english) "YOUR HAND  •  ${player?.hand?.size ?: 0}/13"
                        else "أوراقك  •  ${player?.hand?.size ?: 0}/13",
                        color = Color(0xFFFFE3A0),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                    )
                    if (isTrix && myTurn && player?.hand?.isNotEmpty() == true && currentLegal.isEmpty()) {
                        TextButton(
                            onClick = onPass,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 1.dp),
                        ) {
                            Text(if (english) "PASS" else "باس", color = Gold, fontWeight = FontWeight.Black, fontSize = 10.sp)
                        }
                    } else if (myTurn) {
                        Text(
                            if (english) "${secondsLeft}s" else "${secondsLeft}ث",
                            color = if (secondsLeft <= 5) Color(0xFFFF9A7B) else Gold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    player?.hand?.forEach { card ->
                        TrixHandCard(
                            card = card,
                            enabled = myTurn && state.status == TrixStatus.PLAYING && card in currentLegal,
                            canDouble = myTurn && TrixEngine.canDouble(state, mySeat, card),
                            modifier = Modifier.weight(1f),
                            onClick = { onPlayCard(card) },
                            onDouble = { onDouble(card) },
                        )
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
                modifier = Modifier.weight(1f).height(39.dp),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF98703D)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
            ) {
                Text(if (english) "Leave table" else "مغادرة الطاولة", color = TextMuted, fontSize = 10.sp)
            }
            Text(
                if (state.status == TrixStatus.GAME_OVER) {
                    if (english) "Final result" else "النتيجة النهائية"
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
private fun TrixSeatChip(
    state: TrixState,
    seat: Int,
    english: Boolean,
    highlight: Boolean,
    secondsLeft: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    self: Boolean = false,
) {
    val player = state.players[seat]
    val avatarSize = if (compact) 42.dp else 50.dp
    Column(
        modifier = modifier
            .width(if (compact) 66.dp else if (self) 132.dp else 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF071A17).copy(alpha = 0.82f))
            .border(
                1.dp,
                if (highlight) Gold.copy(alpha = 0.8f) else Color(0xFFCFAC66).copy(alpha = 0.22f),
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 3.dp, vertical = 4.dp)
            .animateContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TrixAvatar(
            name = player.name,
            active = highlight,
            secondsLeft = secondsLeft,
            size = avatarSize,
        )
        Text(
            player.name,
            color = if (highlight) Color(0xFFFFE6A5) else Color.White,
            fontSize = if (compact) 7.sp else 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Text(
            "${player.cardsRemaining ?: player.hand.size}  •  ${player.score}",
            color = if (player.score >= 0) Color(0xFF9ED6B7) else Color(0xFFFFB1A5),
            fontSize = if (compact) 7.sp else 8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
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
    Box(
        Modifier.size(size + 10.dp),
        contentAlignment = Alignment.Center,
    ) {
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
                fontSize = if (size < 46.dp) 17.sp else 20.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
private fun TrixPreviousTrick(
    state: TrixState,
    trick: com.example.xopvp.domain.games.trix.TrixTrick,
    english: Boolean,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF071C18).copy(alpha = 0.92f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, Gold.copy(alpha = 0.38f), RoundedCornerShape(10.dp)),
    ) {
        Column(Modifier.padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (english) "PREVIOUS TRICK  •  ${trick.number}" else "الأكلة السابقة  •  ${trick.number}",
                color = Gold,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                trick.plays.forEach { play ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            state.players[play.playerIndex].name.take(5),
                            color = Color.White,
                            fontSize = 6.sp,
                            maxLines = 1,
                        )
                        Text(
                            play.card.display + if (play.card.key in state.doubledCards) "×2" else "",
                            color = if (play.card.suit.isRed) Color(0xFFFF9B9B) else Color(0xFFFFF7E8),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
            Text(
                (if (english) "Taken by " else "أخذها ") + state.players[trick.winnerIndex].name,
                color = Color(0xFF95DBB1),
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TrixBoardView(state: TrixState, english: Boolean) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TrixSuit.entries.forEach { suit ->
            val ranks = state.trixBoard[suit].orEmpty()
            val sequenceOrder = listOf(11, 12, 13, 14, 10, 9, 8, 7, 6, 5, 4, 3, 2).filter { it in ranks }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    suit.symbol,
                    color = if (suit.isRed) Color(0xFFFFA1A1) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.width(13.dp),
                    textAlign = TextAlign.Center,
                )
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (sequenceOrder.isEmpty()) {
                        Text("J", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    } else {
                        sequenceOrder.forEach { rank ->
                            Surface(
                                color = Color(0xFFF9F5E9),
                                shape = RoundedCornerShape(3.dp),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0xFFB9A47E)),
                                modifier = Modifier.width(13.dp).height(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        when (rank) {
                                            11 -> "J"; 12 -> "Q"; 13 -> "K"; 14 -> "A"; else -> rank.toString()
                                        },
                                        color = if (suit.isRed) Color(0xFFC52E40) else Color(0xFF18243A),
                                        fontSize = 6.sp,
                                        fontWeight = FontWeight.Black,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            if (english) "Cards are arranged outward from J" else "تُعرض الأوراق من J باتجاه A و2",
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 7.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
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
    val suitColor = if (card.suit.isRed) Color(0xFFC52E40) else Color(0xFF16233C)
    Box(modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth()
                .height(77.dp)
                .clickable(enabled = enabled, onClick = onClick),
            color = Color(0xFFFFFDF7),
            shape = RoundedCornerShape(6.dp),
            shadowElevation = if (enabled) 5.dp else 1.dp,
            border = androidx.compose.foundation.BorderStroke(
                if (enabled) 1.5.dp else 0.5.dp,
                if (enabled) Gold else Color(0xFFBEB7A8),
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(card.label, color = suitColor, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
                Text(card.suit.symbol, color = suitColor, fontSize = 13.sp, fontWeight = FontWeight.Black)
                Text(card.label, color = suitColor.copy(alpha = 0.75f), fontSize = 6.sp, maxLines = 1)
            }
        }
        if (canDouble) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .size(width = 20.dp, height = 13.dp)
                    .clickable(onClick = onDouble),
                color = Color(0xFFB47A20),
                shape = RoundedCornerShape(4.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("×2", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black)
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
    val suitColor = if (card.suit.isRed) Color(0xFFC72E42) else Color(0xFF16233C)
    Surface(
        modifier = Modifier
            .width(if (compact) 38.dp else 44.dp)
            .height(if (compact) 54.dp else 66.dp)
            .clickable(enabled = enabled, onClick = onClick),
        color = if (enabled) Color.White else Color(0xFFF7F5EF),
        shape = RoundedCornerShape(7.dp),
        shadowElevation = if (enabled) 5.dp else 1.dp,
        border = androidx.compose.foundation.BorderStroke(
            if (enabled) 1.5.dp else 0.5.dp,
            if (enabled) Gold else Color(0xFFB8B4AA),
        ),
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(card.label, color = suitColor, fontSize = if (compact) 10.sp else 12.sp, fontWeight = FontWeight.Black)
            Text(card.suit.symbol, color = suitColor, fontSize = if (compact) 15.sp else 19.sp, fontWeight = FontWeight.Black)
        }
    }
}
