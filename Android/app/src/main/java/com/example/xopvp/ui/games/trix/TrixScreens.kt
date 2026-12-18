package com.example.xopvp.ui.games.trix

import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import com.example.xopvp.data.remote.ShamApi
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
import kotlinx.coroutines.launch
import kotlin.random.Random

private val TrixBackground = Brush.verticalGradient(
    listOf(Color(0xFF29291F), Color(0xFF344337), Color(0xFF1B211A)),
)
private val FeltBrush = Brush.radialGradient(
    listOf(
        Color(0xFF4A956A),
        Color(0xFF397E57),
        Color(0xFF2A6748),
        Color(0xFF1C4E37),
        Color(0xFF173E2F),
    ),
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
    var consecutiveMissedHumanTurns by remember { mutableStateOf(0) }

    fun isHumanDecisionPending(snapshot: TrixState): Boolean {
        if (snapshot.players.getOrNull(0)?.botControlled == true) return false
        return when (snapshot.status) {
            TrixStatus.SELECTING -> snapshot.kingIndex == 0
            TrixStatus.DOUBLING -> 0 in snapshot.doublePending
            TrixStatus.PLAYING -> snapshot.currentTurn == 0
            else -> false
        }
    }

    LaunchedEffect(
        state.kingdom,
        state.contract,
        state.currentTurn,
        state.status,
        state.doublePending,
        state.players.map { it.hand.size },
        state.players.firstOrNull()?.botControlled,
    ) {
        if (currentState.status == TrixStatus.GAME_OVER) return@LaunchedEffect
        delay(450)
        val fresh = currentState
        val localBotControlled = fresh.players.getOrNull(0)?.botControlled == true

        if (fresh.status == TrixStatus.DOUBLING) {
            val botSeat = fresh.doublePending.firstOrNull { it != 0 || localBotControlled }
            if (botSeat != null) {
                state = TrixEngine.resolveDoubling(
                    fresh, botSeat, TrixEngine.eligibleDoubleCards(fresh, botSeat),
                )
            }
            return@LaunchedEffect
        }

        if (fresh.status == TrixStatus.SELECTING) {
            if (fresh.kingIndex == 0 && !localBotControlled) return@LaunchedEffect
            val nextContract = TrixEngine.chooseBotContract(fresh, fresh.kingIndex)
                ?: TrixEngine.contracts.firstOrNull { it !in fresh.usedContracts }
            if (nextContract != null) {
                state = TrixEngine.selectContract(fresh, fresh.kingIndex, nextContract)
            }
            return@LaunchedEffect
        }

        if (fresh.status != TrixStatus.PLAYING) return@LaunchedEffect
        if (fresh.currentTurn == 0 && !localBotControlled) return@LaunchedEffect

        val legal = TrixEngine.legalCards(fresh, fresh.currentTurn)
        if (legal.isEmpty() && fresh.contract == TrixContract.TRIX) {
            state = TrixEngine.pass(fresh, fresh.currentTurn)
        } else {
            val chosen = TrixEngine.chooseBotCard(fresh, fresh.currentTurn)
            if (chosen != null) state = TrixEngine.playCard(fresh, fresh.currentTurn, chosen)
        }
    }

    LaunchedEffect(
        state.deadlineAt,
        state.currentTurn,
        state.kingIndex,
        state.status,
        state.doublePending,
        state.players.firstOrNull()?.botControlled,
        consecutiveMissedHumanTurns,
    ) {
        while (
            currentState.status != TrixStatus.GAME_OVER &&
            (currentState.status == TrixStatus.TRICK_REVEAL || isHumanDecisionPending(currentState)) &&
            currentState.deadlineAt > System.currentTimeMillis()
        ) {
            clockNow = System.currentTimeMillis()
            delay(250)
        }

        val fresh = currentState
        val humanDecisionExpired = isHumanDecisionPending(fresh)
        val shouldResolveTimeout = fresh.status == TrixStatus.TRICK_REVEAL || humanDecisionExpired
        if (
            fresh.status != TrixStatus.GAME_OVER &&
            fresh.deadlineAt > 0 &&
            System.currentTimeMillis() >= fresh.deadlineAt &&
            shouldResolveTimeout
        ) {
            val timedState = TrixEngine.applyTimeout(fresh)
            if (humanDecisionExpired) {
                // Only missed card-play turns count toward bot takeover. Contract selection
                // and doubling timeouts are resolved automatically but do not count as turns.
                val missedPlayTurn =
                    fresh.status == TrixStatus.PLAYING && fresh.currentTurn == 0
                if (missedPlayTurn) {
                    val missedTurns = consecutiveMissedHumanTurns + 1
                    consecutiveMissedHumanTurns = missedTurns
                    state = if (missedTurns >= 2) {
                        timedState.copy(
                            players = timedState.players.mapIndexed { index, player ->
                                if (index == 0) player.copy(botControlled = true) else player
                            },
                        )
                    } else {
                        timedState
                    }
                } else {
                    state = timedState
                }
            } else {
                state = timedState
            }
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
        onPlayCard = { card ->
            runCatching {
                val updated = TrixEngine.playCard(currentState, 0, card)
                consecutiveMissedHumanTurns = 0
                state = updated
            }
        },
        onResolveDoubles = { cards ->
            runCatching {
                val updated = TrixEngine.resolveDoubling(currentState, 0, cards)
                consecutiveMissedHumanTurns = 0
                state = updated
            }
        },
        onSelectContract = { contract ->
            runCatching {
                val updated = TrixEngine.selectContract(currentState, 0, contract)
                consecutiveMissedHumanTurns = 0
                state = updated
            }
        },
        onResumeControl = {
            val fresh = currentState
            consecutiveMissedHumanTurns = 0
            state = fresh.copy(
                players = fresh.players.mapIndexed { index, player ->
                    if (index == 0) player.copy(botControlled = false) else player
                },
                deadlineAt = System.currentTimeMillis() + TrixEngine.TURN_TIMEOUT_MS,
            )
        },
        onBack = onBack,
        onNewGame = {
            consecutiveMissedHumanTurns = 0
            state = TrixEngine.newGame(random = Random.Default)
        },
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
    onResumeControl: () -> Unit = {},
    onBack: () -> Unit,
    onNewGame: () -> Unit,
) {
    var lastSoundedEvent by remember { mutableStateOf<String?>(null) }
    var locallySoundedCard by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.kingdom, state.contract, state.lastPlay, state.trickHistory.size) {
        val latestPlay = state.lastPlay ?: return@LaunchedEffect
        val eventKey = "${state.kingdom}:${state.contract?.id}:${state.trickHistory.size}:${latestPlay.playerIndex}:${latestPlay.card.key}"
        if (eventKey != lastSoundedEvent) {
            // Our own card is sounded immediately on touch; remote cards are sounded on state arrival.
            val alreadyPlayedLocally = latestPlay.playerIndex == mySeat &&
                locallySoundedCard == "${state.kingdom}:${state.contract?.id}:${latestPlay.card.key}"
            if (!alreadyPlayedLocally) playCardLandingSound()
            lastSoundedEvent = eventKey
        }
    }
    var showScores by remember { mutableStateOf(false) }
    // The compact score map is a contract-end result board, not a live trick counter.
    var displayedScores by remember { mutableStateOf(state.players.map { it.score }) }
    LaunchedEffect(state.kingdom, state.completedContract) {
        if (state.completedContract != null) {
            displayedScores = state.players.map { it.score }
        }
    }
    var selectedDoubleCards by remember(state.kingdom, state.contract, mySeat) {
        mutableStateOf(emptySet<TrixCard>())
    }
    val player = state.players.getOrNull(mySeat)
    val isMySeatTurn = state.currentTurn == mySeat
    val isMyBotControlled = player?.botControlled == true
    val myTurn = isMySeatTurn && !isMyBotControlled
    var trixCardFlightActive by remember(state.kingdom, state.contract) { mutableStateOf(false) }
    LaunchedEffect(
        state.kingdom,
        state.contract,
        state.lastPlay?.playerIndex,
        state.lastPlay?.card?.key,
    ) {
        if (state.lastPlay != null && state.contract == TrixContract.TRIX) {
            trixCardFlightActive = true
            // Match the board card-flight animation and keep move cues steady throughout it.
            delay(600L)
            trixCardFlightActive = false
        } else {
            trixCardFlightActive = false
        }
    }
    val currentLegal = TrixEngine.legalCards(state, mySeat).toSet()
    val eligibleDoubles = TrixEngine.eligibleDoubleCards(state, mySeat)
    val needsDoubleChoice = state.status == TrixStatus.DOUBLING && mySeat in state.doublePending && !isMyBotControlled
    val handSuitOrder = listOf(TrixSuit.HEARTS, TrixSuit.SPADES, TrixSuit.DIAMONDS, TrixSuit.CLUBS)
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
    ) {
        val latest = state.trickHistory.lastOrNull()
        if (latest == null) {
            lastObservedTrickNumber = 0
            onlineRevealTrick = null
            return@LaunchedEffect
        }
        if (latest.number > lastObservedTrickNumber) {
            lastObservedTrickNumber = latest.number
            onlineRevealTrick = if (state.status == TrixStatus.TRICK_REVEAL) null else latest
        }
    }
    LaunchedEffect(onlineRevealTrick?.number) {
        val pendingReveal = onlineRevealTrick ?: return@LaunchedEffect
        delay(TrixEngine.TRICK_REVEAL_MS)
        if (onlineRevealTrick?.number == pendingReveal.number) onlineRevealTrick = null
    }
    val isShowingReveal = state.status == TrixStatus.TRICK_REVEAL || onlineRevealTrick != null
    val shownTrick = when {
        state.status == TrixStatus.TRICK_REVEAL -> state.trickPlays
        onlineRevealTrick != null -> onlineRevealTrick!!.plays
        else -> state.trickPlays
    }
    val captureTrick = when {
        state.status == TrixStatus.TRICK_REVEAL -> state.trickHistory.lastOrNull()
        onlineRevealTrick != null -> onlineRevealTrick
        else -> null
    }
    val captureProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (captureTrick != null) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 650,
            delayMillis = 1_000,
            easing = FastOutSlowInEasing,
        ),
        label = "trix-trick-capture",
    )
    val previousTrick = state.trickHistory.lastOrNull()
    val isTrix = state.contract == TrixContract.TRIX

    Column(
        Modifier.fillMaxSize()
            .background(TrixBackground)
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                TrixSeatScoreMap(state, mySeat, english, displayedScores)
                TextButton(
                    onClick = { showScores = true },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                ) {
                    Text(if (english) "SCORES" else "النقاط", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 7.sp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("SHAM PLAY  •  TRIX", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.25.sp)
                    Text(
                        if (english) "Kingdom ${state.kingdom + 1} / 4" else "المملكة ${state.kingdom + 1} من 4",
                        color = Color(0xFFFFF3D8), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    )
                    val kingdomOwner = state.players.getOrNull(state.kingIndex)?.name.orEmpty()
                    if (kingdomOwner.isNotBlank()) {
                        Surface(
                            color = Color(0xFF092A22).copy(alpha = 0.96f),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(0.8.dp, Color(0xFFD8B46B).copy(alpha = 0.82f)),
                            modifier = Modifier.padding(top = 1.dp),
                        ) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (english) LayoutDirection.Ltr else LayoutDirection.Rtl,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    TrixCrownMark(Modifier.size(15.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                        Text(
                                            if (english) "KINGDOM OWNER" else "صاحب المملكة",
                                            color = Color(0xFFC9AE7A),
                                            fontSize = 6.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 7.sp,
                                        )
                                        Text(
                                            kingdomOwner,
                                            color = Color(0xFFFFE2A0),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (state.status != TrixStatus.SELECTING) {
                        Text(
                            state.contract?.let { if (english) it.english else it.arabic }.orEmpty(),
                            color = Color(0xFFFFDE97), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                }
                if (!isTrix && previousTrick != null) {
                    TrixPreviousTrickFan(
                        state = state, trick = previousTrick, mySeat = mySeat, english = english,
                        modifier = Modifier.width(150.dp).height(108.dp),
                    )
                } else {
                    Box(Modifier.width(104.dp).height(70.dp))
                }
            }
        }

        // Green felt table. Only the three opponents have portrait medallions;
        // the local player's place is represented by the hand at the bottom.
        Box(
            Modifier.weight(1.06f)
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(FeltBrush)
                .border(
                    3.5.dp,
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFFFE8AE), Color(0xFF8B5C25),
                            Color(0xFFFFD978), Color(0xFF5A3518),
                            Color(0xFFE8C47A),
                        ),
                    ),
                    RoundedCornerShape(26.dp),
                )
                .padding(3.dp)
                .border(1.2.dp, Color(0xFFFFE5A6).copy(alpha = 0.52f), RoundedCornerShape(22.dp)),
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val spacing = 7.dp.toPx()
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(
                            color = Color(0xFFE9D9B6).copy(alpha = 0.052f),
                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                            end = androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                            strokeWidth = 0.55.dp.toPx(),
                        )
                        x += spacing
                    }
                    var y = -size.width
                    while (y < size.height) {
                        drawLine(
                            color = Color(0xFF102E20).copy(alpha = 0.055f),
                            start = androidx.compose.ui.geometry.Offset(0f, y),
                            end = androidx.compose.ui.geometry.Offset(size.width, y + size.width),
                            strokeWidth = 0.7.dp.toPx(),
                        )
                        y += spacing * 1.3f
                    }
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color(0xFF13271B).copy(alpha = 0.30f)),
                            center = center,
                            radius = size.maxDimension * 0.78f,
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(26.dp.toPx(), 26.dp.toPx()),
                    )
                    // A quiet inlaid medallion keeps the centre of the felt from feeling flat.
                    drawCircle(
                        color = Color(0xFFFFE5A6).copy(alpha = 0.10f),
                        radius = size.minDimension * 0.31f,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(0xFFFFE5A6).copy(alpha = 0.065f),
                        radius = size.minDimension * 0.25f,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
                    )
                    val diamond = androidx.compose.ui.graphics.Path().apply {
                        moveTo(center.x, center.y - size.minDimension * 0.19f)
                        lineTo(center.x + size.minDimension * 0.19f, center.y)
                        lineTo(center.x, center.y + size.minDimension * 0.19f)
                        lineTo(center.x - size.minDimension * 0.19f, center.y)
                        close()
                    }
                    drawPath(
                        path = diamond,
                        color = Color(0xFFFFE5A6).copy(alpha = 0.055f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()),
                    )
                }
                TrixOpponentSeat(
                    state = state,
                    seat = (mySeat + 2) % 4,
                    english = english,
                    active = state.currentTurn == (mySeat + 2) % 4,
                    secondsLeft = secondsLeft,
                    compact = false,
                    cardsHorizontal = true,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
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

                // The local seat uses the same server-backed portrait as the three opponents.
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
                    color = Color(0xFF09231D).copy(alpha = 0.82f),
                    shape = RoundedCornerShape(15.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (myTurn) Gold else Color(0xFFCEAD6A).copy(alpha = 0.32f),
                    ),
                ) {
                    Row(
                        Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TrixAvatar(player?.name.orEmpty(), active = isMySeatTurn, secondsLeft = secondsLeft, avatarSize = 38.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (english) "YOU" else "أنت",
                                color = if (isMySeatTurn) Color(0xFFFFE3A0) else Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            TrixPlayerScoreBadges(
                                eaten = trixEatenSummary(state, mySeat),
                                compensation = trixCompensationSummary(state, mySeat),
                            )
                        }
                    }
                }
                if (player?.botControlled == true) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 54.dp),
                        color = Color(0xFF351B24),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF9A9A)),
                    ) {
                        TextButton(onClick = onResumeControl) {
                            Text(if (english) "RETURN TO GAME" else "العودة للتحكم باللعبة", color = Color(0xFFFFD1D1), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                }

                if (state.status != TrixStatus.SELECTING && state.status != TrixStatus.DOUBLING) {
                    if (isTrix) {
                        TrixBoardView(state, english, mySeat = mySeat, modifier = Modifier.align(Alignment.Center))
                    } else {
                        // Responsive four-seat cross. Positions are fractions of the table's
                        // available play area, not fixed screen-specific dp coordinates.
                        BoxWithConstraints(
                            Modifier.align(Alignment.Center)
                                .fillMaxWidth(0.60f)
                                .fillMaxHeight(0.40f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val horizontalReach = maxWidth * 0.19f
                            val verticalReach = maxHeight * 0.24f
                            val winnerSeat = captureTrick?.let { trixRelativeSeat(mySeat, it.winnerIndex) }
                            val winnerX = when (winnerSeat) {
                                1 -> maxWidth * 0.40f
                                3 -> -maxWidth * 0.40f
                                else -> 0.dp
                            }
                            val winnerY = when (winnerSeat) {
                                0 -> maxHeight * 0.40f
                                2 -> -maxHeight * 0.40f
                                else -> 0.dp
                            }
                            shownTrick.forEach { play ->
                                key(state.kingdom, state.contract, play.playerIndex, play.card.key) {
                                    val relativeSeat = trixRelativeSeat(mySeat, play.playerIndex)
                                    val (startX, startY) = when (relativeSeat) {
                                        0 -> 0.dp to verticalReach
                                        1 -> horizontalReach to 0.dp
                                        2 -> 0.dp to -verticalReach
                                        else -> -horizontalReach to 0.dp
                                    }
                                    val progress = if (captureTrick != null) captureProgress else 0f
                                    val cardX = startX * (1f - progress) + winnerX * progress
                                    val cardY = startY * (1f - progress) + winnerY * progress
                                    Box(
                                        Modifier.align(Alignment.Center)
                                            .absoluteOffset(x = cardX, y = cardY)
                                            .graphicsLayer {
                                                alpha = (1f - progress).coerceIn(0f, 1f)
                                                val shrink = 1f - progress * 0.22f
                                                scaleX = shrink
                                                scaleY = shrink
                                            }
                                            .zIndex(if (captureTrick != null) 8f else 1f)
                                            .padding(2.dp),
                                    ) {
                                        TrixCardTile(play.card, enabled = false, compact = false, onClick = {})
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.status == TrixStatus.SELECTING) {
                    TrixContractChooser(
                        state = state, mySeat = mySeat, english = english,
                        allowSelection = !isMyBotControlled,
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

        // Floating hand: cards sit directly on the screen with no enclosing panel.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Keep the player's hand visible throughout trick reveal; cards are only disabled until play resumes.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val handCount = orderedHand.size.coerceAtLeast(1)
                    val cardWidth = minOf(50.dp, maxWidth / (1f + 0.58f * (handCount - 1)))
                    val overlap = cardWidth * 0.44f
                    val cardHeight = (cardWidth * 1.78f).coerceIn(70.dp, 89.dp)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(-overlap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        orderedHand.forEachIndexed { index, card ->
                            TrixHandCard(
                                card = card,
                                enabled = myTurn && state.status == TrixStatus.PLAYING && card in currentLegal,
                                legalMove = card in currentLegal,
                                // Only show move guidance on the player's own turn, so opponent card-flight
                                // animations do not repeatedly change the hand's appearance.
                                highlightLegalMoves = isTrix && state.status == TrixStatus.PLAYING && myTurn && !trixCardFlightActive,
                                canDouble = false,
                                modifier = Modifier.width(cardWidth),
                                cardHeight = cardHeight,
                                exposedWidth = if (index == orderedHand.lastIndex) cardWidth else cardWidth - overlap,
                                onClick = {
                                    locallySoundedCard = "${state.kingdom}:${state.contract?.id}:${card.key}"
                                    playCardLandingSound()
                                    onPlayCard(card)
                                },
                                onDouble = {},
                            )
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
                } else if (isMyBotControlled && isMySeatTurn) {
                    if (english) "Bot is playing for you" else "البوت يلعب عنك"
                } else if (myTurn && state.status == TrixStatus.PLAYING) {
                    if (english) "Your turn" else "دورك"
                } else if (state.status == TrixStatus.PLAYING) {
                    if (english) "Waiting for ${state.players[state.currentTurn].name}" else "بانتظار ${state.players[state.currentTurn].name}"
                } else {
                    ""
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
    allowSelection: Boolean = true,
    modifier: Modifier = Modifier,
    onSelect: (TrixContract) -> Unit,
) {
    val waiting = state.kingIndex != mySeat || !allowSelection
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
                    if (!allowSelection) {
                        if (english) "Bot is choosing a contract for you"
                        else "البوت يختار الطلبة نيابةً عنك"
                    } else if (english) {
                        "Waiting for the kingdom owner to name a contract"
                    } else {
                        "بانتظار صاحب المملكة ليختار الطلبة"
                    },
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

private fun trixRelativeSeat(mySeat: Int, seat: Int): Int = (seat - mySeat + 4) % 4

// Absolute alignments pin card positions to the physical screen, not to the current text direction.
private fun trixPhysicalSeatAlignment(relativeSeat: Int): Alignment = when (relativeSeat) {
    0 -> Alignment.BottomCenter
    1 -> AbsoluteAlignment.CenterRight
    2 -> Alignment.TopCenter
    else -> AbsoluteAlignment.CenterLeft
}


@Composable
private fun TrixCrownMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val crown = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.08f, h * 0.24f)
            lineTo(w * 0.31f, h * 0.45f)
            lineTo(w * 0.48f, h * 0.12f)
            lineTo(w * 0.68f, h * 0.45f)
            lineTo(w * 0.92f, h * 0.24f)
            lineTo(w * 0.83f, h * 0.78f)
            quadraticTo(w * 0.50f, h * 0.91f, w * 0.17f, h * 0.78f)
            close()
        }
        drawPath(
            crown,
            Brush.linearGradient(listOf(Color(0xFFFFE8A6), Color(0xFFC58C32), Color(0xFFFFD66E))),
        )
        drawLine(
            Color(0xFFFFF1C7),
            androidx.compose.ui.geometry.Offset(w * 0.16f, h * 0.70f),
            androidx.compose.ui.geometry.Offset(w * 0.84f, h * 0.70f),
            strokeWidth = h * 0.07f,
        )
        listOf(0.08f to 0.21f, 0.48f to 0.09f, 0.92f to 0.21f).forEach { (x, y) ->
            drawCircle(
                Color(0xFFFFF1C7),
                radius = minOf(w, h) * 0.075f,
                center = androidx.compose.ui.geometry.Offset(w * x, h * y),
            )
        }
    }
}

@Composable
private fun TrixSeatScoreMap(
    state: TrixState,
    mySeat: Int,
    english: Boolean,
    displayedScores: List<Int>,
) {
    val topScore = displayedScores.getOrElse((mySeat + 2) % 4) { 0 }
    val leftScore = displayedScores.getOrElse((mySeat + 3) % 4) { 0 }
    val rightScore = displayedScores.getOrElse((mySeat + 1) % 4) { 0 }
    val youScore = displayedScores.getOrElse(mySeat) { 0 }
    val leader = displayedScores.maxOrNull()
    val hasUniqueLeader = leader != null && displayedScores.count { it == leader } == 1
    Box(Modifier.width(92.dp).height(69.dp)) {
        TrixScorePill(if (english) "TOP" else "أعلى", topScore, hasUniqueLeader && topScore == leader, Modifier.align(Alignment.TopCenter))
        TrixScorePill(if (english) "L" else "يسار", leftScore, hasUniqueLeader && leftScore == leader, Modifier.align(AbsoluteAlignment.CenterLeft))
        TrixScorePill(if (english) "R" else "يمين", rightScore, hasUniqueLeader && rightScore == leader, Modifier.align(AbsoluteAlignment.CenterRight))
        TrixScorePill(if (english) "YOU" else "أنت", youScore, hasUniqueLeader && youScore == leader, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TrixScorePill(label: String, score: Int, leader: Boolean, modifier: Modifier = Modifier) {
    val accent = if (leader) Color(0xFF55E49A) else if (score < 0) Color(0xFFFF7777) else Color(0xFFFFE2A0)
    Surface(
        modifier = modifier,
        color = if (leader) Color(0xFF0C3828) else Color(0xFF091D1B).copy(alpha = 0.94f),
        shape = RoundedCornerShape(5.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (leader) 1.1.dp else 0.7.dp,
            if (leader) Color(0xFF45D98A) else Color(0xFFCDA65B).copy(alpha = 0.72f),
        ),
    ) {
        Text(
            "$label  $score",
            color = accent,
            fontSize = 6.5.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

private data class TrixEatenSummary(val count: Int, val penaltyPoints: Int)

private fun trixEatenSummary(state: TrixState, seat: Int): TrixEatenSummary? {
    val contract = state.contract ?: return null
    if (contract == TrixContract.TRIX) return null
    val wonTricks = state.trickHistory.filter { it.winnerIndex == seat }
    if (wonTricks.isEmpty()) return null
    val cards = wonTricks.flatMap { it.plays }.map { it.card }
    val count = when (contract) {
        TrixContract.KING_HEARTS -> cards.count { it.suit == TrixSuit.HEARTS && it.rank == 13 }
        TrixContract.QUEENS -> cards.count { it.rank == 12 }
        TrixContract.DIAMONDS -> cards.count { it.suit == TrixSuit.DIAMONDS }
        TrixContract.TRICKS -> wonTricks.size
        TrixContract.TRIX -> 0
    }
    val penaltyPoints = wonTricks.sumOf { (-it.scoreDelta).coerceAtLeast(0) }
    return if (count > 0 && penaltyPoints > 0) TrixEatenSummary(count, penaltyPoints) else null
}

private fun trixCompensationSummary(state: TrixState, seat: Int): Int {
    if (state.contract == null || state.contract == TrixContract.TRIX) return 0
    return state.trickHistory.sumOf { it.bonusScores[seat] ?: 0 }
}

@Composable
private fun TrixEatenBadge(summary: TrixEatenSummary) {
    Surface(
        color = Color(0xFF4A111B),
        shape = RoundedCornerShape(5.dp),
        border = androidx.compose.foundation.BorderStroke(0.9.dp, Color(0xFFFF5C68)),
    ) {
        Text(
            "−${summary.penaltyPoints}",
            color = Color(0xFFFF555F),
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun TrixCompensationBadge(points: Int) {
    Surface(
        color = Color(0xFF123D2D),
        shape = RoundedCornerShape(5.dp),
        border = androidx.compose.foundation.BorderStroke(0.9.dp, Color(0xFF4CCB8A)),
    ) {
        Text(
            "+$points",
            color = Color(0xFF70E5AA),
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun TrixPlayerScoreBadges(eaten: TrixEatenSummary?, compensation: Int) {
    if (eaten == null && compensation <= 0) return
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        eaten?.let { TrixEatenBadge(it) }
        if (compensation > 0) TrixCompensationBadge(compensation)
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
    // Keep scoring history, but hide exposed double markers once the card has left the hand.
    val playedCardKeys = (state.trickHistory.flatMap { it.plays } + state.trickPlays)
        .mapTo(mutableSetOf()) { it.card.key }
    val exposedDoubleCards = state.doubledCards.entries
        .filter { it.value == seat && it.key !in playedCardKeys }
        .mapNotNull { (key, _) ->
            val suit = runCatching { TrixSuit.valueOf(key.substringBefore(":")) }.getOrNull()
            val rank = key.substringAfter(":").toIntOrNull()
            if (suit != null && rank != null) TrixCard(suit, rank) else null
        }
        .sortedWith(compareBy<TrixCard> { it.suit.ordinal }.thenByDescending { it.rank })
    val eaten = trixEatenSummary(state, seat)
    val compensation = trixCompensationSummary(state, seat)

    if (!compact) {
        Column(
            modifier = modifier
                .width(166.dp)
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (cardsHorizontal) TrixCardBacksHorizontal(player.cardsRemaining ?: player.hand.size, exposedDoubleCards)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                TrixAvatar(player.name, active, secondsLeft, 58.dp)
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(player.name, color = if (active) Color(0xFFFFE6A5) else Color(0xFFFFF5DF), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    TrixPlayerScoreBadges(eaten, compensation)
                }
            }
        }
    } else {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = modifier
                    .width(96.dp)
                    .padding(horizontal = 1.dp, vertical = 3.dp)
                    .animateContentSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!cardsNearCenter) TrixCardBacksVertical(player.cardsRemaining ?: player.hand.size, exposedDoubleCards)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    TrixAvatar(player.name, active, secondsLeft, 46.dp)
                    Text(player.name.take(9), color = if (active) Color(0xFFFFE6A5) else Color(0xFFFFF5DF), fontSize = 7.sp, maxLines = 1)
                    TrixPlayerScoreBadges(eaten, compensation)
                }
                if (cardsNearCenter) TrixCardBacksVertical(player.cardsRemaining ?: player.hand.size, exposedDoubleCards)
            }
        }
    }
}

@Composable
private fun TrixCardBacksHorizontal(count: Int, exposed: List<TrixCard> = emptyList()) {
    Row(horizontalArrangement = Arrangement.spacedBy((-13).dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceIn(0, 13)) { index ->
            val card = exposed.getOrNull(index)
            if (card == null) TrixCardBack(Modifier.width(20.dp).height(30.dp))
            else TrixExposedDoubleCard(card, Modifier.width(29.dp).height(42.dp))
        }
    }
}

@Composable
private fun TrixCardBacksVertical(count: Int, exposed: List<TrixCard> = emptyList()) {
    Column(verticalArrangement = Arrangement.spacedBy((-18).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(count.coerceIn(0, 13)) { index ->
            val card = exposed.getOrNull(index)
            if (card == null) TrixCardBack(Modifier.width(18.dp).height(27.dp))
            else TrixExposedDoubleCard(card, Modifier.width(27.dp).height(39.dp))
        }
    }
}

@Composable
private fun TrixCardBack(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF24665B), Color(0xFF12463F), Color(0xFF092C2B))))
            .border(1.dp, Color(0xFFE4C477), RoundedCornerShape(3.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 5.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(
                    color = Color(0xFFFFE6A6).copy(alpha = 0.30f),
                    start = androidx.compose.ui.geometry.Offset(x, 0f),
                    end = androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                    strokeWidth = 0.65.dp.toPx(),
                )
                drawLine(
                    color = Color(0xFF061C1B).copy(alpha = 0.34f),
                    start = androidx.compose.ui.geometry.Offset(x + size.height, 0f),
                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                    strokeWidth = 0.65.dp.toPx(),
                )
                x += gap
            }
            val inset = 2.dp.toPx()
            drawRoundRect(
                color = Color(0xFFFFE2A0).copy(alpha = 0.98f),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - 2f * inset, size.height - 2f * inset),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFFFFE2A0).copy(alpha = 0.9f),
                radius = size.minDimension * 0.18f,
                center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()),
            )
            val cx = size.width / 2f
            val cy = size.height / 2f
            val ornament = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - size.minDimension * 0.29f)
                lineTo(cx + size.minDimension * 0.29f, cy)
                lineTo(cx, cy + size.minDimension * 0.29f)
                lineTo(cx - size.minDimension * 0.29f, cy)
                close()
            }
            drawPath(
                path = ornament,
                color = Color(0xFFFFE2A0).copy(alpha = 0.82f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
            )
        }
        Box(
            Modifier.fillMaxSize().padding(4.dp)
                .border(0.45.dp, Color(0xFFF0D89F).copy(alpha = 0.68f), RoundedCornerShape(2.dp)),
        ) { }
    }
}

@Composable
private fun TrixExposedDoubleCard(card: TrixCard, modifier: Modifier = Modifier) {
    Box(modifier) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFFFFCF4),
            shape = RoundedCornerShape(3.dp),
            shadowElevation = 2.dp,
            border = androidx.compose.foundation.BorderStroke(0.7.dp, Gold),
        ) { TrixCardFaceContent(card, compact = false) }
        Text(
            "×2",
            modifier = Modifier.align(Alignment.BottomEnd)
                .background(Color(0xFF9A681F), RoundedCornerShape(topStart = 4.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp),
            color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun TrixAvatar(
    name: String,
    active: Boolean,
    secondsLeft: Int,
    avatarSize: androidx.compose.ui.unit.Dp,
) {
    val avatarBitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = name,
    ) {
        value = if (name.matches(Regex("^[A-Za-z0-9_]{3,24}$"))) {
            runCatching {
                val bytes = ShamApi.getBytes("/api/players/$name/avatar")
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else null
    }
    val ringProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) secondsLeft.coerceIn(0, 15) / 15f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180),
        label = "trix-turn-ring",
    )
    Box(Modifier.size(avatarSize + 10.dp), contentAlignment = Alignment.Center) {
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
                .size(avatarSize)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF6D946B), Color(0xFF315D45), Color(0xFF203B2C))))
                .border(1.8.dp, Color(0xFFFFE2A0), CircleShape)
                .border(0.7.dp, Color(0xFF8A632F).copy(alpha = 0.9f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap!!,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val centerX = this.size.width / 2f
                    drawCircle(
                        color = Color(0xFFFFE9B5),
                        radius = this.size.minDimension * 0.17f,
                        center = androidx.compose.ui.geometry.Offset(centerX, this.size.height * 0.34f),
                    )
                    drawArc(
                        color = Color(0xFFFFE9B5),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = androidx.compose.ui.geometry.Offset(this.size.width * 0.18f, this.size.height * 0.48f),
                        size = androidx.compose.ui.geometry.Size(this.size.width * 0.64f, this.size.height * 0.56f),
                    )
                }
            }
        }
    }
}

// The history preview intentionally reuses the full-size face artwork so ranks and suits remain readable.
@Composable
private fun TrixPreviousTrickFan(
    state: TrixState,
    trick: TrixTrick,
    mySeat: Int,
    english: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(if (english) "LAST TRICK" else "الدق السابق", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Box(Modifier.width(150.dp).height(106.dp), contentAlignment = Alignment.Center) {
            trick.plays.take(4).forEach { play ->
                val relativeSeat = trixRelativeSeat(mySeat, play.playerIndex)
                val seatAlignment = trixPhysicalSeatAlignment(relativeSeat)
                // Mini history cards keep the same cross as the main table:
                // top, bottom, left and right. Only side cards move inward.
                val inwardOffset = when (relativeSeat) {
                    1 -> Modifier.absoluteOffset(x = (-23).dp)
                    3 -> Modifier.absoluteOffset(x = 23.dp)
                    else -> Modifier
                }
                val zOrder = when (relativeSeat) {
                    0 -> 4f // The lower card is always drawn above the upper card.
                    2 -> 1f
                    else -> 2f
                }
                TrixMiniPlayedCard(
                    card = play.card,
                    doubled = play.card.key in state.doubledCards,
                    modifier = Modifier.align(seatAlignment).then(inwardOffset).zIndex(zOrder),
                )
            }
        }
        Text(state.players.getOrNull(trick.winnerIndex)?.name?.take(9).orEmpty(), color = Color(0xFFB7E9C2), fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun TrixMiniPlayedCard(card: TrixCard, doubled: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        Surface(
            modifier = Modifier.width(34.dp).height(48.dp),
            color = Color(0xFFFFFCF4),
            shape = RoundedCornerShape(5.dp),
            shadowElevation = 3.dp,
            border = androidx.compose.foundation.BorderStroke(0.8.dp, Color(0xFFC6A56D)),
        ) {
            TrixCardFaceContent(card, compact = true, historyCard = true)
        }
        if (doubled) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(1.dp),
                color = Color(0xFFB47A20),
                shape = RoundedCornerShape(3.dp),
            ) {
                Text(
                    "×2", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun TrixBoardView(
    state: TrixState,
    english: Boolean,
    mySeat: Int,
    modifier: Modifier = Modifier,
) {
    // Compact vertical lanes leave the center and player seats visible.
    val order = listOf(14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2)
    val suits = listOf(TrixSuit.SPADES, TrixSuit.HEARTS, TrixSuit.CLUBS, TrixSuit.DIAMONDS)
    // Four compact suit lanes: keep the full 13-rank sequence inside the felt's centre.
    val cardWidth = 34.dp
    val cardHeight = 48.dp
    val laneGap = 4.dp
    val verticalOverlap = 40.dp
    val cardStep = cardHeight - verticalOverlap
    var animatingPlay by remember(state.kingdom, state.contract) {
        mutableStateOf<TrixPlay?>(null)
    }
    val flightProgress = remember(state.kingdom, state.contract) { Animatable(1f) }
    LaunchedEffect(
        state.kingdom,
        state.contract,
        state.lastPlay?.playerIndex,
        state.lastPlay?.card?.key,
    ) {
        val latest = state.lastPlay ?: return@LaunchedEffect
        if (latest.card.rank in state.trixBoard[latest.card.suit].orEmpty()) {
            animatingPlay = latest
            flightProgress.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 520,
                    easing = androidx.compose.animation.core.CubicBezierEasing(0.18f, 0.82f, 0.22f, 1f),
                ),
            )
            if (animatingPlay == latest) animatingPlay = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(0.94f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().height(158.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(154.dp),
                    horizontalArrangement = Arrangement.spacedBy(laneGap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    suits.forEach { suit ->
                        val placed = state.trixBoard[suit].orEmpty()
                        val laneRanks = order.filter { it in placed }
                        Column(
                            modifier = Modifier.width(cardWidth),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(-verticalOverlap),
                        ) {
                            laneRanks.forEach { rank ->
                                val isFlying = animatingPlay?.card == TrixCard(suit, rank)
                                if (isFlying) {
                                    // Reserve its exact slot while the animated card flies over it.
                                    Box(Modifier.width(cardWidth).height(cardHeight))
                                } else {
                                    TrixBoardCardFace(TrixCard(suit, rank))
                                }
                            }
                        }
                    }
                }
            }

            // Animate the latest card from its owner's seat into its suit lane.
            animatingPlay?.let { play ->
                val suitIndex = suits.indexOf(play.card.suit).coerceAtLeast(0)
                val relativeSeat = trixRelativeSeat(mySeat, play.playerIndex)
                val startX = when (relativeSeat) {
                    1 -> maxWidth * 0.38f
                    3 -> -maxWidth * 0.38f
                    else -> 0.dp
                }
                val startY = when (relativeSeat) {
                    0 -> maxHeight * 0.42f
                    2 -> -maxHeight * 0.42f
                    else -> 0.dp
                }
                val placedRanks = order.filter { it in state.trixBoard[play.card.suit].orEmpty() }
                val laneRankIndex = placedRanks.indexOf(play.card.rank).coerceAtLeast(0)
                val laneStackHeight = cardHeight + cardStep * (placedRanks.size - 1).coerceAtLeast(0).toFloat()
                val targetX = (cardWidth + laneGap) * (suitIndex - 1.5f)
                val targetY = -laneStackHeight / 2f + cardStep * laneRankIndex.toFloat() + cardHeight / 2f
                val progress = flightProgress.value
                val x = startX * (1f - progress) + targetX * progress
                val arcLift = (sin(progress.toDouble() * PI).toFloat() * 12f).dp
                val y = startY * (1f - progress) + targetY * progress +
                    if (relativeSeat == 2) arcLift else -arcLift

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .absoluteOffset(x = x, y = y)
                        .graphicsLayer {
                            val settle = 1f - progress
                            val lift = sin(progress.toDouble() * PI).toFloat()
                            scaleX = 0.90f + progress * 0.10f + lift * 0.012f
                            scaleY = 0.90f + progress * 0.10f + lift * 0.012f
                            rotationZ = when (relativeSeat) {
                                1 -> -8f * settle
                                3 -> 8f * settle
                                else -> 0f
                            }
                        }
                        .zIndex(10f),
                ) {
                    TrixBoardCardFace(play.card)
                }
            }
        }
        Text(
            if (english) "Open each suit with J, then extend the sequence one adjacent rank at either end."
            else "ابدأ كل نوع بالولد J، ثم أضف الورقة المجاورة لأحد طرفي التسلسل.",
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 7.sp,
            lineHeight = 9.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TrixBoardCardFace(card: TrixCard) {
    Surface(
        modifier = Modifier.width(40.dp).height(56.dp),
        color = Color(0xFFFFFCF4),
        shape = RoundedCornerShape(5.dp),
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(0.85.dp, Color(0xFFC6A56D)),
    ) {
        TrixCardFaceContent(card, compact = false, boardCard = true)
    }
}

@Composable
private fun TrixHandCard(
    card: TrixCard,
    enabled: Boolean,
    canDouble: Boolean,
    modifier: Modifier = Modifier,
    cardHeight: Dp = 52.dp,
    exposedWidth: Dp = 50.dp,
    legalMove: Boolean = enabled,
    highlightLegalMoves: Boolean = false,
    onClick: () -> Unit,
    onDouble: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dragX = remember(card.key) { Animatable(0f) }
    val dragY = remember(card.key) { Animatable(0f) }
    var dragging by remember(card.key) { mutableStateOf(false) }
    val playThresholdPx = with(density) { cardHeight.toPx() * 0.62f }

    Box(
        modifier
            .height(cardHeight)
            .graphicsLayer {
                translationX = dragX.value
                translationY = dragY.value
                scaleX = if (dragging) 1.12f else 1f
                scaleY = if (dragging) 1.12f else 1f
                rotationZ = if (dragging) (dragX.value / size.width * 7f).coerceIn(-7f, 7f) else 0f
                shadowElevation = if (dragging) 22.dp.toPx() else 0f
            }
            .zIndex(if (dragging) 2f else 0f)
            .pointerInput(card.key, enabled) {
                if (enabled) {
                    detectDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            val shouldPlay = dragY.value < -playThresholdPx
                            dragging = false
                            if (shouldPlay) onClick()
                            scope.launch {
                                launch { dragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 520f)) }
                                launch { dragY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 520f)) }
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            scope.launch {
                                launch { dragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 520f)) }
                                launch { dragY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 520f)) }
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            scope.launch {
                                dragX.snapTo(dragX.value + amount.x)
                                dragY.snapTo(dragY.value + amount.y)
                            }
                        },
                    )
                }
            },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth()
                .height(cardHeight)
                .clickable(enabled = enabled, onClick = onClick),
            color = Color(0xFFFFFCF4),
            shape = RoundedCornerShape(7.dp),
            shadowElevation = if (dragging) 20.dp else if (enabled) 7.dp else 2.dp,
            border = androidx.compose.foundation.BorderStroke(
                if (dragging) 2.dp else if (enabled) 1.6.dp else 0.8.dp,
                if (dragging) Color(0xFF69D99A) else if (enabled) Color(0xFFE5C47F) else Color(0xFFC2B69E),
            ),
        ) {
            TrixCardFaceContent(card, compact = false)
        }
        if (highlightLegalMoves) {
            TrixLegalMoveCue(
                legalMove = legalMove,
                exposedWidth = exposedWidth,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(exposedWidth.coerceAtLeast(1.dp))
                    .height(cardHeight)
                    .clip(
                        RoundedCornerShape(
                            topStart = 7.dp,
                            bottomStart = 7.dp,
                            topEnd = 0.dp,
                            bottomEnd = 0.dp,
                        ),
                    ),
            )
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
private fun TrixLegalMoveCue(
    legalMove: Boolean,
    exposedWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val radius = RoundedCornerShape(
        topStart = 7.dp,
        bottomStart = 7.dp,
        topEnd = 0.dp,
        bottomEnd = 0.dp,
    )
    Box(
        modifier
            // A quiet, static cue: no pulse, gradient sweep or animated alpha.
            .background(
                color = if (legalMove) Color(0x1B52B987) else Color(0x2417231C),
                shape = radius,
            )
            .then(
                if (legalMove) {
                    Modifier.border(0.8.dp, Color(0x6652B987), radius)
                } else {
                    Modifier
                },
            ),
    )
}

@Composable
private fun TrixCardTile(
    card: TrixCard,
    enabled: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val enterState = remember(card.key) {
        androidx.compose.animation.core.MutableTransitionState(false)
    }
    LaunchedEffect(card.key) {
        enterState.targetState = true
    }
    AnimatedVisibility(
        visibleState = enterState,
        enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(150)) +
            scaleIn(initialScale = 0.76f, animationSpec = androidx.compose.animation.core.tween(230)) +
            slideInVertically(
                initialOffsetY = { it / 4 },
                animationSpec = androidx.compose.animation.core.tween(230),
            ),
    ) {
        Surface(
            modifier = Modifier
                .width(if (compact) 44.dp else 58.dp)
                .height(if (compact) 64.dp else 86.dp)
                .clickable(enabled = enabled, onClick = onClick),
            color = Color(0xFFFFFCF4),
            shape = RoundedCornerShape(7.dp),
            shadowElevation = if (compact) 2.dp else 5.dp,
            border = androidx.compose.foundation.BorderStroke(if (compact) 0.7.dp else 1.dp, Color(0xFFC6A96A)),
        ) {
            TrixCardFaceContent(card, compact = compact)
        }
    }
}

@Composable
private fun TrixCardFaceContent(
    card: TrixCard,
    compact: Boolean,
    historyCard: Boolean = false,
    boardCard: Boolean = false,
) {
    val suitColor = if (card.suit.isRed) Color(0xFFC52E40) else Color(0xFF17243A)
    val courtLabel = when (card.rank) {
        11 -> "J"
        12 -> "Q"
        13 -> "K"
        else -> null
    }
    val cornerRankSize = when {
        historyCard -> 8.sp
        boardCard -> 8.sp
        compact -> 9.sp
        else -> 12.sp
    }
    val cornerSuitSize = when {
        historyCard -> 5.dp
        boardCard -> 7.dp
        compact -> 8.dp
        else -> 11.dp
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color(0xFFFFFEFA), Color(0xFFFFF9EA), Color(0xFFF7EEDB)),
            ),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = if (compact) 1.5.dp.toPx() else 2.4.dp.toPx()
            val corner = if (compact) 2.dp.toPx() else 5.dp.toPx()
            drawRoundRect(
                color = Color(0xFFC5A15D).copy(alpha = 0.9f),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner, corner),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = if (compact) 0.55.dp.toPx() else 0.9.dp.toPx(),
                ),
            )
            val inner = inset + if (compact) 2.dp.toPx() else 3.6.dp.toPx()
            drawRoundRect(
                color = Color(0xFFE6D2A9).copy(alpha = 0.72f),
                topLeft = androidx.compose.ui.geometry.Offset(inner, inner),
                size = androidx.compose.ui.geometry.Size(size.width - inner * 2f, size.height - inner * 2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner, corner),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.45.dp.toPx()),
            )
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = Color(0xFFC7A56B).copy(alpha = 0.08f),
                radius = minOf(size.width, size.height) * 0.25f,
                center = center,
            )
            drawCircle(
                color = Color(0xFFC7A56B).copy(alpha = 0.13f),
                radius = minOf(size.width, size.height) * 0.19f,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.65.dp.toPx()),
            )
            val ornament = minOf(size.width, size.height) * 0.035f
            listOf(
                androidx.compose.ui.geometry.Offset(inner + ornament * 2f, inner + ornament * 2f),
                androidx.compose.ui.geometry.Offset(size.width - inner - ornament * 2f, inner + ornament * 2f),
                androidx.compose.ui.geometry.Offset(inner + ornament * 2f, size.height - inner - ornament * 2f),
                androidx.compose.ui.geometry.Offset(size.width - inner - ornament * 2f, size.height - inner - ornament * 2f),
            ).forEach { point ->
                drawCircle(Color(0xFFC6A35E).copy(alpha = 0.62f), radius = ornament, center = point)
            }
        }
        Column(
            Modifier.fillMaxSize().padding(
                when {
                    historyCard || boardCard -> 1.5.dp
                    compact -> 3.dp
                    else -> 4.dp
                },
            ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    card.label,
                    color = suitColor,
                    fontSize = cornerRankSize,
                    fontWeight = FontWeight.Black,
                    lineHeight = cornerRankSize,
                )
                TrixSuitGlyph(card.suit, Modifier.size(cornerSuitSize), suitColor)
            }
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (courtLabel != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            courtLabel,
                            color = suitColor,
                            fontSize = when {
                                historyCard -> 14.sp
                                boardCard -> 15.sp
                                compact -> 24.sp
                                else -> 35.sp
                            },
                            lineHeight = when {
                                historyCard -> 16.sp
                                boardCard -> 16.sp
                                compact -> 24.sp
                                else -> 35.sp
                            },
                            maxLines = 1,
                            fontWeight = FontWeight.Black,
                            fontFamily = if (historyCard || boardCard) {
                                androidx.compose.ui.text.font.FontFamily.SansSerif
                            } else {
                                androidx.compose.ui.text.font.FontFamily.Serif
                            },
                        )
                        if (!historyCard) {
                            TrixSuitGlyph(
                                card.suit,
                                Modifier.size(when {
                                    boardCard -> 6.dp
                                    compact -> 13.dp
                                    else -> 20.dp
                                }),
                                suitColor.copy(alpha = 0.92f),
                            )
                        }
                    }
                } else {
                    TrixSuitGlyph(
                        card.suit,
                        Modifier.size(
                            width = if (historyCard) 12.dp else if (boardCard) 20.dp else if (compact) 20.dp else 33.dp,
                            height = if (historyCard) 14.dp else if (boardCard) 24.dp else if (compact) 25.dp else 41.dp,
                        ),
                        suitColor,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.Bottom,
            ) {
                TrixSuitGlyph(
                    card.suit,
                    Modifier.size(
                        when {
                            historyCard -> 4.5.dp
                            boardCard -> 6.dp
                            compact -> 8.dp
                            else -> 10.dp
                        },
                    ),
                    suitColor,
                )
                Text(
                    card.label,
                    color = suitColor,
                    fontSize = cornerRankSize,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = 1.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TrixSuitGlyph(
    suit: TrixSuit,
    modifier: Modifier = Modifier,
    color: Color,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun x(value: Float) = w * value / 100f
        fun y(value: Float) = h * value / 100f
        val path = androidx.compose.ui.graphics.Path()
        when (suit) {
            TrixSuit.HEARTS -> {
                path.moveTo(x(50f), y(91f))
                path.cubicTo(x(40f), y(82f), x(7f), y(57f), x(7f), y(31f))
                path.cubicTo(x(7f), y(7f), x(37f), y(1f), x(50f), y(25f))
                path.cubicTo(x(63f), y(1f), x(93f), y(7f), x(93f), y(31f))
                path.cubicTo(x(93f), y(57f), x(60f), y(82f), x(50f), y(91f))
                path.close()
                drawPath(path, color)
            }
            TrixSuit.DIAMONDS -> {
                path.moveTo(x(50f), y(3f))
                path.lineTo(x(91f), y(50f))
                path.lineTo(x(50f), y(97f))
                path.lineTo(x(9f), y(50f))
                path.close()
                drawPath(path, color)
            }
            TrixSuit.CLUBS -> {
                drawCircle(color, radius = minOf(w, h) * 0.235f, center = androidx.compose.ui.geometry.Offset(x(50f), y(26f)))
                drawCircle(color, radius = minOf(w, h) * 0.235f, center = androidx.compose.ui.geometry.Offset(x(28f), y(53f)))
                drawCircle(color, radius = minOf(w, h) * 0.235f, center = androidx.compose.ui.geometry.Offset(x(72f), y(53f)))
                path.moveTo(x(43f), y(53f))
                path.cubicTo(x(45f), y(67f), x(44f), y(79f), x(38f), y(94f))
                path.lineTo(x(62f), y(94f))
                path.cubicTo(x(56f), y(79f), x(55f), y(67f), x(57f), y(53f))
                path.close()
                drawPath(path, color)
            }
            TrixSuit.SPADES -> {
                path.moveTo(x(50f), y(4f))
                path.cubicTo(x(41f), y(19f), x(8f), y(43f), x(8f), y(63f))
                path.cubicTo(x(8f), y(84f), x(35f), y(91f), x(47f), y(69f))
                path.cubicTo(x(47f), y(81f), x(45f), y(88f), x(39f), y(96f))
                path.lineTo(x(61f), y(96f))
                path.cubicTo(x(55f), y(88f), x(53f), y(81f), x(53f), y(69f))
                path.cubicTo(x(65f), y(91f), x(92f), y(84f), x(92f), y(63f))
                path.cubicTo(x(92f), y(43f), x(59f), y(19f), x(50f), y(4f))
                path.close()
                drawPath(path, color)
            }
        }
    }
}


private fun playCardLandingSound() {
    try {
        // Layered 200 ms felt/card impact. Fall back to Android's system tone if AudioTrack is unavailable.
        val sampleRate = 44_100
        val sampleCount = 8_820
        val samples = ShortArray(sampleCount) { index ->
            val time = index.toDouble() / sampleRate
            val thump = sin(2.0 * PI * 124.0 * time) * exp(-time * 29.0) * 0.62
            val edgeClick = sin(2.0 * PI * 2_250.0 * time) * exp(-time * 142.0) * 0.30
            val highClick = sin(2.0 * PI * 3_350.0 * time) * exp(-time * 185.0) * 0.12
            val paperFlutter = Random.Default.nextDouble(-1.0, 1.0) * exp(-time * 34.0) * 0.22
            val slideEnvelope = (time - 0.022).coerceAtLeast(0.0)
            val paperSlide = if (time >= 0.022) {
                Random.Default.nextDouble(-1.0, 1.0) * exp(-slideEnvelope * 42.0) * 0.10
            } else 0.0
            ((thump + edgeClick + highClick + paperFlutter + paperSlide) * Short.MAX_VALUE * 0.92)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            playCardToneFallback()
            return
        }

        val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        if (written != samples.size) {
            track.release()
            playCardToneFallback()
            return
        }

        track.setVolume(1.0f)
        track.play()
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            }
            runCatching { track.release() }
        }, 500L)
    } catch (_: Throwable) {
        playCardToneFallback()
    }
}

private fun playCardToneFallback() {
    try {
        val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 90)
        tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 150)
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { tone.release() } }, 350L)
    } catch (_: Throwable) {
        // Audio must never interrupt card play when device audio is unavailable or muted.
    }
}
