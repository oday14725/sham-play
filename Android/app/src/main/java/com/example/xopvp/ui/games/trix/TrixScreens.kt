package com.example.xopvp.ui.games.trix

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
        Modifier.fillMaxSize().background(TrixBackground).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("SHAM PLAY • TRIX", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(
                    if (english) "Kingdom ${state.kingdom + 1}/4" else "المملكة ${state.kingdom + 1}/4",
                    color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    state.contract?.let { if (english) it.english else it.arabic }
                        ?: if (english) "Choose a contract" else "اختر الطلبة",
                    color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                )
                Text(
                    if (state.status == TrixStatus.GAME_OVER) {
                        if (english) "Game completed" else "انتهت اللعبة"
                    } else if (myTurn) {
                        if (english) "Your turn · ${secondsLeft}s" else "دورك · ${secondsLeft}ث"
                    } else {
                        if (english) "${state.players[state.currentTurn].name}'s turn" else "دور ${state.players[state.currentTurn].name}"
                    },
                    color = if (myTurn) Emerald else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                )
            }
            TextButton(onClick = { showScores = true }) { Text(if (english) "Scores" else "النقاط", color = AccentCyan, fontWeight = FontWeight.Bold) }
        }

        if (state.status == TrixStatus.SELECTING) {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp)) {
                Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (english) "${state.players[state.kingIndex].name} owns this kingdom. Choose the next contract."
                        else "المملكة للاعب ${state.players[state.kingIndex].name}، اختر الطلبة التالية.",
                        color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    )
                    if (state.kingIndex == mySeat) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            TrixEngine.contracts.filterNot { it in state.usedContracts }.forEach { contract ->
                                Button(
                                    onClick = { onSelectContract(contract) },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentViolet, contentColor = Color.White),
                                ) {
                                    Text(if (english) contract.english else contract.arabic, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Text(if (english) "Waiting for the kingdom owner..." else "بانتظار اختيار صاحب المملكة...", color = TextMuted, fontSize = 10.sp)
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrixSeatChip(state, (mySeat + 2) % 4, english, highlight = state.currentTurn == (mySeat + 2) % 4)
        }

        Row(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(22.dp))
                .background(FeltBrush).border(1.dp, Color(0xFF65A88C).copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TrixSeatChip(state, (mySeat + 3) % 4, english, highlight = state.currentTurn == (mySeat + 3) % 4)
            Column(
                Modifier.weight(1f).padding(horizontal = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(if (english) "CURRENT TRICK" else "الدق الحالي", color = Color(0xFFC9E5D8), fontSize = 9.sp, fontWeight = FontWeight.Black)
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
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 10.sp,
                            )
                        } else {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                animatedPlays.forEach { play ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 3.dp),
                                    ) {
                                        Text(
                                            state.players[play.playerIndex].name.take(8),
                                            color = Color.White,
                                            fontSize = 8.sp,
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
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF082F2B).copy(alpha = 0.72f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                if (english) "DOUBLED CARDS" else "الأوراق المضاعفة",
                                color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Black,
                            )
                            state.doubledCards.forEach { (key, owner) ->
                                val parts = key.split(":")
                                val suit = parts.getOrNull(0)?.let { raw ->
                                    runCatching { TrixSuit.valueOf(raw.uppercase()) }.getOrNull()
                                }
                                val rank = parts.getOrNull(1)?.toIntOrNull()
                                if (suit != null && rank != null) {
                                    val card = TrixCard(suit, rank)
                                    Text(
                                        (if (english) state.players[owner].name + " doubled " else state.players[owner].name + " ضاعف ") + card.display,
                                        color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
                if (!isTrix && previousTrick != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF082F2B).copy(alpha = 0.84f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (english) "PREVIOUS TRICK · ${previousTrick.number}"
                                else "الأكلة السابقة · ${previousTrick.number}",
                                color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Black,
                            )
                            previousTrick.plays.forEach { play ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(state.players[play.playerIndex].name, color = Color.White, fontSize = 9.sp)
                                    Text(
                                        play.card.display + if (play.card.key in state.doubledCards) " ×2" else "",
                                        color = if (play.card.suit.isRed) Color(0xFFFFA0A0) else Color.White,
                                        fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                (if (english) "Taken by " else "أخذها ") + state.players[previousTrick.winnerIndex].name,
                                color = Emerald, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            TrixSeatChip(state, (mySeat + 1) % 4, english, highlight = state.currentTurn == (mySeat + 1) % 4)
        }

        TrixSeatChip(state, mySeat, english, highlight = myTurn, isSelf = true)

        Card(
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (english) "YOUR HAND · ${player?.hand?.size ?: 0}" else "أوراقك · ${player?.hand?.size ?: 0}", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    if (isTrix && myTurn && player?.hand?.isNotEmpty() == true && currentLegal.isEmpty()) {
                        TextButton(onClick = onPass) { Text(if (english) "PASS" else "باس", color = Gold, fontWeight = FontWeight.Black) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    player?.hand?.forEach { card ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            TrixCardTile(
                                card = card,
                                enabled = myTurn && state.status == TrixStatus.PLAYING && card in currentLegal,
                                onClick = { onPlayCard(card) },
                            )
                            if (TrixEngine.canDouble(state, mySeat, card)) {
                                TextButton(
                                    onClick = { onDouble(card) },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                    modifier = Modifier.height(24.dp),
                                ) { Text("×2", color = Gold, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                            } else {
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
        }

        if (state.status == TrixStatus.GAME_OVER) {
            val winner = state.winnerIndex?.let { state.players[it].name }.orEmpty()
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        if (english) "Winner: $winner" else "الفائز: $winner",
                        color = Gold, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Button(onClick = onNewGame, modifier = Modifier.fillMaxWidth()) {
                        Text(if (english) "New game" else "لعبة جديدة")
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                    Text(if (english) "Leave table" else "مغادرة الطاولة", color = TextMuted, fontSize = 11.sp)
                }
                Text(
                    if (english) "${secondsLeft}s left" else "متبقي ${secondsLeft}ث",
                    color = if (secondsLeft <= 5 && myTurn) Color(0xFFFF8585) else Gold,
                    fontWeight = FontWeight.Bold, fontSize = 11.sp,
                    modifier = Modifier.padding(12.dp),
                )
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
    isSelf: Boolean = false,
) {
    val player = state.players[seat]
    Card(
        colors = CardDefaults.cardColors(containerColor = if (highlight) Color(0xFF165B49) else PanelRaised),
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier.width(if (isSelf) 190.dp else 108.dp)
            .border(1.dp, if (highlight) Emerald else Color.White.copy(alpha = 0.08f), RoundedCornerShape(13.dp)),
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 7.dp).animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (highlight) Emerald else TextMuted))
                Text(player.name, color = TextPrimary, fontSize = if (isSelf) 12.sp else 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Text(
                if (isSelf) {
                    if (english) "You" else "أنت"
                } else {
                    if (english) "${player.cardsRemaining ?: player.hand.size} cards" else "${player.cardsRemaining ?: player.hand.size} ورقة"
                },
                color = TextMuted, fontSize = 8.sp,
            )
            Text("${player.score} pts", color = if (player.score >= 0) Emerald else Color(0xFFFF9A9A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TrixBoardView(state: TrixState, english: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TrixSuit.entries.forEach { suit ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(suit.symbol, color = if (suit.isRed) Color(0xFFFFA2A2) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                val ranks = state.trixBoard[suit].orEmpty().sorted()
                AnimatedContent(
                    targetState = ranks,
                    transitionSpec = {
                        (slideInVertically { it / 3 } + fadeIn()) togetherWith
                            (slideOutVertically { -it / 3 } + fadeOut())
                    },
                    label = "trix-row-card-animation",
                ) { animatedRanks ->
                    if (animatedRanks.isEmpty()) {
                        Text("J", color = Gold, fontSize = 9.sp)
                    } else {
                        Text(animatedRanks.joinToString("  ") { rank -> when(rank) {
                            11 -> "J"; 12 -> "Q"; 13 -> "K"; 14 -> "A"; else -> rank.toString()
                        } }, color = Color.White, fontSize = 9.sp)
                    }
                }
            }
        }
        Text(if (english) "Built from J outward" else "تُركّب من الـJ للخارج", color = Color.White.copy(alpha = 0.6f), fontSize = 8.sp)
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
