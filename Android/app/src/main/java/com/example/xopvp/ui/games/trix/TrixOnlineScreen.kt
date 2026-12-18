package com.example.xopvp.ui.games.trix

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.domain.games.trix.TrixCard
import com.example.xopvp.domain.games.trix.TrixContract
import com.example.xopvp.domain.games.trix.TrixPlayer
import com.example.xopvp.domain.games.trix.TrixEngine
import com.example.xopvp.domain.games.trix.TrixPlay
import com.example.xopvp.domain.games.trix.TrixState
import com.example.xopvp.domain.games.trix.TrixTrick
import com.example.xopvp.domain.games.trix.TrixStatus
import com.example.xopvp.domain.games.trix.TrixSuit
import com.example.xopvp.service.MatchKeepAliveService
import com.example.xopvp.ui.components.MatchmakingOverlay
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TRIX_SOCKET_URL = "wss://sham-play-api.odayveo1.workers.dev/api/trix/ws"

@Composable
fun TrixOnlineScreen(
    entryCoins: Int,
    english: Boolean,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = LocalContext.current
    val token = remember { SessionStore(context.applicationContext).load()?.token.orEmpty() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val client = remember {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var reconnectAttempt by remember { mutableLongStateOf(0L) }
    var connectionStatus by remember { mutableStateOf("connecting") }
    var queueStatus by remember { mutableStateOf(false) }
    var queueExpired by remember { mutableStateOf(false) }
    var queueDeadlineAt by remember { mutableLongStateOf(0L) }
    var queueSecondsLeft by remember { mutableStateOf(60) }
    var waitingCount by remember { mutableStateOf(1) }
    var queueSeatLabels by remember { mutableStateOf(List<String?>(4) { null }) }
    var mySeat by remember { mutableStateOf(-1) }
    var gameState by remember { mutableStateOf<TrixState?>(null) }
    var currentPlayers by remember { mutableStateOf(listOf<String>()) }
    var secondsLeft by remember { mutableStateOf(15) }
    var errorMessage by remember { mutableStateOf("") }
    var exitDialog by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var prizeCoins by remember { mutableStateOf("0") }
    var feeCoins by remember { mutableStateOf("0") }
    var resultMessage by remember { mutableStateOf("") }
    var finalScores by remember { mutableStateOf(emptyList<Pair<String, Int>>()) }
    var lastAutoPassKey by remember { mutableStateOf("") }

    fun sendJson(payload: JSONObject) {
        socket?.send(payload.toString())
    }

    fun sendCardAction(type: String, card: TrixCard) {
        val payload = JSONObject()
            .put("type", type)
            .put("card", JSONObject()
                .put("suit", card.suit.name.lowercase())
                .put("rank", card.rank))
        sendJson(payload)
    }

    fun sendDoubleDecision(cards: List<TrixCard>) {
        val array = JSONArray()
        cards.forEach { card ->
            array.put(JSONObject()
                .put("suit", card.suit.name.lowercase())
                .put("rank", card.rank))
        }
        sendJson(JSONObject().put("type", "double").put("cards", array))
    }

    fun leaveAndBack() {
        sendJson(JSONObject().put("type", "leave"))
        queueStatus = false
        MatchKeepAliveService.stop(context)
        socket?.close(1000, "trix-screen-exit")
        socket = null
        onBack()
    }

    fun parseCard(value: JSONObject): TrixCard? {
        val suit = runCatching { TrixSuit.valueOf(value.optString("suit").uppercase()) }.getOrNull()
        val rank = value.optInt("rank", -1)
        return if (suit != null && rank in 2..14) TrixCard(suit, rank) else null
    }

    fun parsePlay(value: JSONObject): TrixPlay? {
        val card = parseCard(value.optJSONObject("card") ?: return null) ?: return null
        val index = value.optInt("playerIndex", -1)
        return if (index in 0..3) TrixPlay(index, card) else null
    }

    fun parseState(value: JSONObject): TrixState {
        val playersArray = value.optJSONArray("players") ?: JSONArray()
        val players = (0 until playersArray.length()).map { index ->
            val item = playersArray.optJSONObject(index) ?: JSONObject()
            val user = item.optJSONObject("user") ?: JSONObject()
            val handJson = item.optJSONArray("hand") ?: JSONArray()
            val hand = (0 until handJson.length()).mapNotNull { cardIndex ->
                parseCard(handJson.optJSONObject(cardIndex) ?: return@mapNotNull null)
            }
            TrixPlayer(
                name = user.optString("username", "Player ${index + 1}"),
                hand = hand,
                score = item.optInt("score", 0),
                tricksWon = item.optInt("tricksWon", 0),
                finishPlace = if (item.isNull("finishPlace")) null else item.optInt("finishPlace"),
                cardsRemaining = item.optInt("cardsCount", hand.size),
                botControlled = item.optBoolean("botControlled", false),
            )
        }.let { list ->
            if (list.size == 4) list else List(4) { index ->
                list.getOrNull(index) ?: TrixPlayer("Player ${index + 1}", emptyList())
            }
        }

        val contractId = value.optString("contract").takeUnless { it.isBlank() || it == "null" }
        val contract = TrixContract.entries.firstOrNull { it.id == contractId }
        val usedJson = value.optJSONArray("usedContracts") ?: JSONArray()
        val used = (0 until usedJson.length()).mapNotNull { idx ->
            TrixContract.entries.firstOrNull { it.id == usedJson.optString(idx) }
        }.toSet()
        val status = when (value.optString("status")) {
            "doubling" -> TrixStatus.DOUBLING
            "playing" -> TrixStatus.PLAYING
            "trick_reveal" -> TrixStatus.TRICK_REVEAL
            "game_over" -> TrixStatus.GAME_OVER
            else -> TrixStatus.SELECTING
        }
        val playsJson = value.optJSONArray("trickPlays") ?: JSONArray()
        val plays = (0 until playsJson.length()).mapNotNull { parsePlay(playsJson.optJSONObject(it) ?: return@mapNotNull null) }
        val historyJson = value.optJSONArray("trickHistory") ?: JSONArray()
        val history = (0 until historyJson.length()).mapNotNull { index ->
            val item = historyJson.optJSONObject(index) ?: return@mapNotNull null
            val trickPlays = item.optJSONArray("plays") ?: JSONArray()
            val parsedPlays = (0 until trickPlays.length()).mapNotNull { p ->
                parsePlay(trickPlays.optJSONObject(p) ?: return@mapNotNull null)
            }
            val lead = runCatching { TrixSuit.valueOf(item.optString("leadSuit").uppercase()) }.getOrNull()
                ?: parsedPlays.firstOrNull()?.card?.suit ?: return@mapNotNull null
            val bonusJson = item.optJSONObject("bonusScores") ?: JSONObject()
            val bonusScores = buildMap {
                val keys = bonusJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val seat = key.toIntOrNull()
                    val points = bonusJson.optInt(key, 0)
                    if (seat != null && seat in 0..3 && points > 0) put(seat, points)
                }
            }
            TrixTrick(
                number = item.optInt("number", index + 1),
                leadSuit = lead,
                plays = parsedPlays,
                winnerIndex = item.optInt("winnerIndex", 0).coerceIn(0, 3),
                scoreDelta = item.optInt("scoreDelta", 0),
                bonusScores = bonusScores,
            )
        }
        val tableJson = value.optJSONObject("trixTable") ?: JSONObject()
        val table = TrixSuit.entries.associateWith { suit ->
            val ranks = tableJson.optJSONArray(suit.name.lowercase()) ?: JSONArray()
            (0 until ranks.length()).map { ranks.optInt(it) }.filter { it in 2..14 }.toSet()
        }
        val placementJson = value.optJSONArray("placements") ?: JSONArray()
        val placements = (0 until placementJson.length()).map { placementJson.optInt(it) }.filter { it in 0..3 }
        val pendingJson = value.optJSONArray("doublePending") ?: JSONArray()
        val doublePending = (0 until pendingJson.length()).map { pendingJson.optInt(it) }.filter { it in 0..3 }.toSet()
        val passesJson = value.optJSONArray("passes") ?: JSONArray()
        val passes = List(4) { index -> passesJson.optInt(index, 0).coerceAtLeast(0) }
        val lastPassSeat = value.optInt("lastPassSeat", -1).takeIf { it in 0..3 }
        val doubledJson = value.optJSONObject("doubledCards") ?: JSONObject()
        val doubled = buildMap {
            val keys = doubledJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key.substringBefore(":").uppercase() + ":" + key.substringAfter(":"), doubledJson.optInt(key, -1))
            }
        }.filterValues { it in 0..3 }
        val lastPlay = value.optJSONObject("lastPlay")?.let(::parsePlay)
        return TrixState(
            players = players,
            kingdom = value.optInt("kingdom", 0).coerceIn(0, 3),
            firstKingIndex = value.optInt("firstKingIndex", 0).coerceIn(0, 3),
            kingIndex = value.optInt("kingIndex", 0).coerceIn(0, 3),
            currentTurn = value.optInt("currentTurn", 0).coerceIn(0, 3),
            contract = contract,
            usedContracts = used,
            status = status,
            deadlineAt = value.optLong("deadlineAt", 0L),
            trickPlays = plays,
            trickHistory = history,
            trixBoard = table,
            placements = placements,
            doubledCards = doubled,
            completedContract = TrixContract.entries.firstOrNull { it.id == value.optString("completedContract") },
            lastPlay = lastPlay,
            winnerIndex = if (value.isNull("winnerIndex")) null else value.optInt("winnerIndex").takeIf { it in 0..3 },
            doublePending = doublePending,
            passes = passes,
            lastPassSeat = lastPassSeat,
        )
    }

    LaunchedEffect(token, reconnectAttempt) {
        if (token.isBlank()) return@LaunchedEffect
        connectionStatus = "connecting"
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch {
                    connectionStatus = "authenticating"
                    queueStatus = true
                    queueExpired = false
                    queueDeadlineAt = System.currentTimeMillis() + 600_000L
                    MatchKeepAliveService.start(
                        context,
                        token,
                        if (english) "Connecting to Trix matchmaking..." else "جارٍ الاتصال بمطابقة تركس...",
                    )
                }
                webSocket.send(JSONObject()
                    .put("type", "auth")
                    .put("token", token)
                    .put("gameType", "trix")
                    .toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (event.optString("type")) {
                    "authenticated" -> {
                        if (!event.optBoolean("resumed", false)) {
                            webSocket.send(JSONObject()
                                .put("type", "find_match")
                                .put("entryCoins", entryCoins)
                                .put("gameType", "trix")
                                .toString())
                        } else {
                            scope.launch { queueStatus = false }
                        }
                    }
                    "queue" -> {
                        scope.launch {
                            queueStatus = true
                            queueExpired = false
                            queueDeadlineAt = event.optLong(
                                "deadlineAt",
                                System.currentTimeMillis() + 600_000L,
                            )
                            waitingCount = event.optInt("waitingCount", 1).coerceIn(0, 4)
                            val seats = event.optJSONArray("queueSeats")
                            queueSeatLabels = List(4) { index ->
                                if (seats == null || seats.isNull(index)) null
                                else seats.optString(index).takeIf { it.isNotBlank() && it != "null" }
                            }
                            MatchKeepAliveService.update(
                                context,
                                if (english) "Waiting for ${4 - waitingCount} more Trix players..." else "بانتظار ${4 - waitingCount} لاعبين لإكمال طاولة تركس...",
                            )
                        }
                    }
                    "match_found" -> {
                        scope.launch {
                            mySeat = event.optInt("seat", -1).coerceIn(0, 3)
                            val names = event.optJSONArray("players") ?: JSONArray()
                            currentPlayers = (0 until names.length()).map { names.optString(it) }
                            queueSeatLabels = List(4) { null }
                            waitingCount = 4
                            queueStatus = false
                            queueExpired = false
                            gameOver = false
                            prizeCoins = event.optString("prizeCoins", "0")
                            feeCoins = event.optString("feeCoins", "0")
                            connectionStatus = "in-match"
                            if (!event.optBoolean("resumed", false)) {
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "Trix table found. Your turn is timed to 15 seconds." else "اكتملت طاولة تركس. لكل دور 15 ثانية.",
                                )
                            }
                        }
                    }
                    "state" -> {
                        val parsed = runCatching { parseState(event) }.getOrNull() ?: return
                        scope.launch {
                            gameState = parsed
                            gameOver = parsed.status == TrixStatus.GAME_OVER
                            connectionStatus = "in-match"
                        }
                    }
                    "game_over" -> {
                        val finishedRoomId = event.optString("roomId")
                        if (finishedRoomId.isNotBlank()) {
                            webSocket.send(JSONObject()
                                .put("type", "game_over_received")
                                .put("roomId", finishedRoomId)
                                .toString())
                        }
                        scope.launch {
                            val current = gameState
                            val scores = event.optJSONArray("scores") ?: JSONArray()
                            finalScores = (0 until scores.length()).mapNotNull { index ->
                                val scoreObj = scores.optJSONObject(index) ?: return@mapNotNull null
                                scoreObj.optString("username") to scoreObj.optInt("score", 0)
                            }.sortedByDescending { it.second }
                            if (current != null) {
                                val updatedPlayers = current.players.mapIndexed { index, player ->
                                    val scoreObj = scores.optJSONObject(index)
                                    player.copy(
                                        score = scoreObj?.optInt("score", player.score) ?: player.score,
                                        name = scoreObj?.optString("username", player.name) ?: player.name,
                                    )
                                }
                                gameState = current.copy(
                                    players = updatedPlayers,
                                    status = TrixStatus.GAME_OVER,
                                    winnerIndex = if (event.isNull("winnerIndex")) null else event.optInt("winnerIndex").takeIf { it in 0..3 },
                                    deadlineAt = 0L,
                                )
                            }
                            gameOver = true
                            resultMessage = event.optString("winner", "")
                            event.optJSONObject("settlement")?.let {
                                prizeCoins = it.optString("prizeCoins", prizeCoins)
                                feeCoins = it.optString("feeCoins", feeCoins)
                            }
                            MatchKeepAliveService.stop(context)
                        }
                    }
                    "queue_timeout" -> scope.launch {
                        queueStatus = false
                        queueSeatLabels = List(4) { null }
                        waitingCount = 0
                        queueExpired = true
                        queueDeadlineAt = 0L
                        connectionStatus = "queue-expired"
                        errorMessage = if (english) "No four-player Trix table was found in ten minutes." else "لم تكتمل طاولة تركس بأربعة لاعبين خلال عشر دقائق."
                        MatchKeepAliveService.stop(context)
                    }
                    "error" -> {
                        val code = event.optString("code")
                        scope.launch {
                            queueStatus = false
                            queueDeadlineAt = 0L
                            queueSeatLabels = List(4) { null }
                            waitingCount = 0
                            errorMessage = when (code) {
                                "unauthorized" -> if (english) "Your session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجدداً."
                                "invalid-match-table" -> if (english) "Invalid table selection." else "اختيار الطاولة غير صالح."
                                "paid-matches-disabled" -> if (english) "Coins tables are temporarily unavailable." else "طاولات Coins غير متاحة حالياً."
                                "insufficient-balance", "match-balance-check-failed" -> if (english) "One or more players do not have enough Coins." else "رصيد Coins غير كافٍ لأحد اللاعبين."
                                "already-in-match" -> if (english) "You already have an active game." else "لديك مباراة نشطة بالفعل."
                                "settlement-pending" -> if (english) "The Coins result is being settled securely." else "جارٍ إتمام تسوية Coins بأمان."
                                else -> if (english) "Trix server: $code" else "خادم تركس: $code"
                            }
                            if (code == "unauthorized") {
                                connectionStatus = "unauthorized"
                                MatchKeepAliveService.stop(context)
                            }
                            if (code == "replaced-by-new-session") {
                                connectionStatus = "replaced"
                                MatchKeepAliveService.stop(context)
                            }
                        }
                    }
                    "left" -> scope.launch {
                        queueStatus = false
                        connectionStatus = "left"
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    if (socket === webSocket && !gameOver) {
                        queueStatus = false
                        connectionStatus = "reconnecting"
                        socket = null
                        delay(1_500L)
                        reconnectAttempt++
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scope.launch {
                    if (socket === webSocket && !gameOver && connectionStatus != "unauthorized" && connectionStatus != "left") {
                        queueStatus = false
                        connectionStatus = "reconnecting"
                        socket = null
                        delay(1_500L)
                        reconnectAttempt++
                    }
                }
            }
        }
        val opened = client.newWebSocket(Request.Builder().url(TRIX_SOCKET_URL).build(), listener)
        socket = opened
        MatchKeepAliveService.start(
            context, token,
            if (english) "Connecting to Trix..." else "جارٍ الاتصال بلعبة تركس...",
        )
        return@LaunchedEffect
    }

    DisposableEffect(lifecycleOwner, socket) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> socket?.send(JSONObject().put("type", "away").toString())
                Lifecycle.Event.ON_START -> socket?.send(JSONObject().put("type", "resume").toString())
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(client) {
        onDispose {
            try { socket?.send(JSONObject().put("type", "leave").toString()) } catch (_: Exception) { }
            try { socket?.close(1000, "trix-screen-closed") } catch (_: Exception) { }
            socket = null
            MatchKeepAliveService.stop(context)
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    LaunchedEffect(queueStatus, queueDeadlineAt) {
        while (queueStatus) {
            val endAt = if (queueDeadlineAt > 0L) queueDeadlineAt else System.currentTimeMillis() + 600_000L
            val remaining = ((endAt - System.currentTimeMillis() + 999L) / 1_000L).toInt()
            queueSecondsLeft = remaining.coerceIn(0, 600)
            if (remaining <= 0) break
            delay(250L)
        }
    }

    LaunchedEffect(
        gameState?.kingdom, gameState?.contract, gameState?.status,
        gameState?.currentTurn, gameState?.players?.getOrNull(mySeat)?.hand?.size,
        gameState?.passes, mySeat,
    ) {
        val snapshot = gameState ?: return@LaunchedEffect
        if (snapshot.status == TrixStatus.PLAYING &&
            snapshot.contract == TrixContract.TRIX &&
            snapshot.currentTurn == mySeat &&
            snapshot.players.getOrNull(mySeat)?.hand?.isNotEmpty() == true &&
            TrixEngine.legalCards(snapshot, mySeat).isEmpty()
        ) {
            val passKey = "${snapshot.kingdom}:${snapshot.contract}:${snapshot.currentTurn}:${snapshot.players[mySeat].hand.size}:${snapshot.passes.joinToString(",")}"
            if (passKey != lastAutoPassKey) {
                lastAutoPassKey = passKey
                sendJson(JSONObject().put("type", "pass"))
            }
        }
    }

    LaunchedEffect(gameState?.deadlineAt, gameState?.currentTurn, mySeat) {
        while (gameState != null && !gameOver) {
            val deadline = gameState?.deadlineAt ?: 0L
            val remaining = if (deadline <= 0L) 0 else
                ((deadline - System.currentTimeMillis() + 999L) / 1_000L).toInt()
            secondsLeft = remaining.coerceIn(0, 15)
            if (remaining <= 0) break
            delay(200L)
        }
    }

    BackHandler(enabled = true) { exitDialog = true }

    if (token.isBlank()) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (english) "Sign in to play Trix online." else "سجّل الدخول للعب تركس أونلاين.", color = TextPrimary, fontSize = 17.sp)
            Button(onClick = onOpenAccount) { Text(if (english) "Open account" else "فتح الحساب") }
        }
        return
    }

    val snapshot = gameState
    if (gameOver && snapshot == null) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF07172D), Color(0xFF111C31))))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (english) "TRIX · GAME FINISHED" else "تركس · انتهت اللعبة", color = Gold, fontWeight = FontWeight.Black, fontSize = 12.sp)
            Text(
                if (resultMessage.isNotBlank()) {
                    if (english) "Winner: $resultMessage" else "الفائز: $resultMessage"
                } else if (english) "Final result" else "النتيجة النهائية",
                color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
            )
            Card(colors = CardDefaults.cardColors(containerColor = PanelRaised), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    finalScores.forEachIndexed { index, entry ->
                        androidx.compose.foundation.layout.Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${index + 1}. ${entry.first}", color = TextPrimary, fontSize = 12.sp)
                            Text(entry.second.toString(), color = Gold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (entryCoins > 0) {
                Text(
                    if (english) "Coins prize: $prizeCoins · Platform fee: $feeCoins"
                    else "جائزة Coins: $prizeCoins · رسوم المنصة: $feeCoins",
                    color = Gold, fontSize = 12.sp,
                )
            }
            Button(onClick = { leaveAndBack() }) {
                Text(if (english) "Back to Trix" else "العودة إلى تركس")
            }
        }
    } else if (snapshot != null && mySeat in 0..3) {
        TrixTableScreen(
            state = snapshot,
            mySeat = mySeat,
            english = english,
            secondsLeft = secondsLeft,
            onPlayCard = { card ->
                sendCardAction("move", card)
            },
            onResolveDoubles = { cards -> sendDoubleDecision(cards) },
            onSelectContract = { contract ->
                sendJson(JSONObject().put("type", "select_contract").put("contract", contract.id))
            },
            onResumeControl = { sendJson(JSONObject().put("type", "resume")) },
            onBack = { exitDialog = true },
            onNewGame = { leaveAndBack() },
        )
        if (entryCoins > 0) {
            Text(
                if (english) "Entry $entryCoins Coins · Prize $prizeCoins · Fee $feeCoins"
                else "الدخول $entryCoins Coins · الجائزة $prizeCoins · الرسوم $feeCoins",
                color = Gold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    } else {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07172D), Color(0xFF111C31))))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (english) "SHAM PLAY · TRIX ONLINE" else "شام بلاي · تركس أونلاين", color = Gold, fontWeight = FontWeight.Black, fontSize = 11.sp)
            Text(
                when {
                    queueStatus -> if (english) "Finding four players..." else "نبحث عن أربعة لاعبين..."
                    queueExpired -> if (english) "Table not completed" else "لم تكتمل الطاولة"
                    connectionStatus == "unauthorized" -> if (english) "Session expired" else "انتهت الجلسة"
                    connectionStatus == "replaced" -> if (english) "Account active in another session" else "الحساب يعمل في جلسة أخرى"
                    connectionStatus == "reconnecting" -> if (english) "Reconnecting..." else "إعادة الاتصال..."
                    else -> if (english) "Connecting to Trix..." else "جارٍ الاتصال بتركس..."
                },
                color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp,
            )
            Text(
                if (english) "Four seats · 15 seconds per turn · same rules in free and Coins tables."
                else "أربعة مقاعد · 15 ثانية لكل دور · القواعد نفسها في الطاولات المجانية وCoins.",
                color = TextMuted, fontSize = 12.sp,
            )
            if (waitingCount > 1) Text(
                if (english) "$waitingCount / 4 players found" else "تم العثور على $waitingCount من 4 لاعبين",
                color = Gold, fontSize = 13.sp,
            )
            if (errorMessage.isNotBlank()) Text(errorMessage, color = Color(0xFFFFA08C), fontSize = 11.sp)
            if (queueExpired && connectionStatus != "unauthorized") {
                Button(
                    onClick = {
                        errorMessage = ""
                        queueExpired = false
                        queueStatus = true
                        queueDeadlineAt = System.currentTimeMillis() + 600_000L
                        waitingCount = 1
                        MatchKeepAliveService.update(
                            context,
                            if (english) "Searching for a Trix table..." else "جارٍ البحث عن طاولة تركس...",
                        )
                        sendJson(JSONObject().put("type", "find_match").put("entryCoins", entryCoins))
                    },
                ) {
                    Text(if (english) "Search again" else "إعادة البحث")
                }
            }
            Button(onClick = { if (connectionStatus == "unauthorized") onOpenAccount() else leaveAndBack() }) {
                Text(if (connectionStatus == "unauthorized") {
                    if (english) "Open account" else "فتح الحساب"
                } else if (english) "Back" else "رجوع")
            }
        }
    }

    if (queueStatus && snapshot == null) {
        MatchmakingOverlay(
            english = english,
            title = if (english) "Building a four-player Trix table" else "نُكمل مقاعد طاولة تركس",
            subtitle = if (english) "Only players on the same table type are matched. Coins are charged after all four seats are filled."
            else "تتم مطابقة اللاعبين على نوع الطاولة نفسه. لا تُحجز Coins إلا بعد اكتمال المقاعد الأربعة.",
            leftGlyph = "♠♥",
            rightGlyph = "3 seats",
            secondsRemaining = queueSecondsLeft,
            totalSeconds = 600,
            seatCount = 4,
            seatLabels = queueSeatLabels,
            waitingCount = waitingCount,
            onCancel = { leaveAndBack() },
        )
    }

    if (exitDialog) {
        AlertDialog(
            onDismissRequest = { exitDialog = false },
            containerColor = Panel,
            title = { Text(if (english) "Leave the Trix table?" else "مغادرة طاولة تركس؟", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (english) "Your seat will be controlled automatically if the match is still active."
                    else "سيتولى الكمبيوتر اللعب مكانك إذا كانت المباراة لا تزال مستمرة.",
                    color = TextMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = { exitDialog = false; leaveAndBack() }) {
                    Text(if (english) "Leave table" else "مغادرة", color = Color(0xFFFFA08C))
                }
            },
            dismissButton = {
                TextButton(onClick = { exitDialog = false }) {
                    Text(if (english) "Keep playing" else "متابعة اللعب", color = Gold)
                }
            },
        )
    }
}
