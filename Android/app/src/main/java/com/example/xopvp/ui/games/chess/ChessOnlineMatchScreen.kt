package com.example.xopvp.ui.games.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.domain.games.ChessEngine
import com.example.xopvp.domain.games.ChessMove
import com.example.xopvp.domain.games.ChessPosition
import com.example.xopvp.service.MatchKeepAliveService
import com.example.xopvp.service.MatchNotifications
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val CHESS_SOCKET_URL = "wss://sham-play-api.odayveo1.workers.dev/api/game/ws"

@Composable
fun ChessOnlineMatchScreen(
    entryCoins: Int,
    english: Boolean,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val session = remember { SessionStore(context.applicationContext).load() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val client = remember {
        OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    }

    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    var connectionStatus by remember { mutableStateOf("connecting") }
    var queueStatus by remember { mutableStateOf(false) }
    var inMatch by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var sessionReplaced by remember { mutableStateOf(false) }
    var roomId by remember { mutableStateOf("") }
    var myMark by remember { mutableStateOf("") }
    var currentMark by remember { mutableStateOf("") }
    var opponent by remember { mutableStateOf("") }
    var deadlineAt by remember { mutableLongStateOf(0L) }
    var secondsLeft by remember { mutableIntStateOf(ChessEngine.TURN_SECONDS) }
    var position by remember { mutableStateOf(ChessEngine.initialPosition()) }
    var lastMove by remember { mutableStateOf<ChessMove?>(null) }
    var selectedSquare by remember { mutableIntStateOf(-1) }
    var pendingPromotion by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var winnerMark by remember { mutableStateOf<String?>(null) }
    var isDraw by remember { mutableStateOf(false) }
    var prizeCoins by remember { mutableStateOf("0") }
    var feeCoins by remember { mutableStateOf("0") }
    var settlementMessage by remember { mutableStateOf("") }
    var claimableDrawReason by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    val legalMoves = remember(position) { ChessEngine.legalMoves(position) }
    val canMove = inMatch && !gameOver && currentMark == myMark &&
        connectionStatus == "connected" && pendingPromotion.isEmpty()
    val highlightedMoves = if (selectedSquare >= 0) legalMoves.filter { it.from == selectedSquare } else emptyList()

    fun send(type: String, extra: JSONObject = JSONObject()) {
        val activeSocket = socket ?: return
        extra.put("type", type)
        activeSocket.send(extra.toString())
    }

    fun submitMove(move: ChessMove) {
        if (!canMove) return
        val payload = JSONObject()
            .put("from", ChessEngine.squareName(move.from))
            .put("to", ChessEngine.squareName(move.to))
        move.promotion?.let { payload.put("promotion", it.toString()) }
        send("move", payload)
        selectedSquare = -1
        pendingPromotion = emptyList()
    }

    fun tapSquare(square: Int) {
        if (!canMove) return
        val piece = position.board[square]
        val mineIsWhite = myMark == "X"
        if (selectedSquare < 0) {
            if (piece != '.' && piece.isUpperCase() == mineIsWhite) selectedSquare = square
            return
        }
        if (square == selectedSquare) {
            selectedSquare = -1
            return
        }
        if (piece != '.' && piece.isUpperCase() == mineIsWhite) {
            selectedSquare = square
            return
        }
        val choices = legalMoves.filter { it.from == selectedSquare && it.to == square }
        when {
            choices.size > 1 -> pendingPromotion = choices
            choices.size == 1 -> submitMove(choices.first())
            // Keep the source selected after an invalid destination tap. A legal
            // capture is still accepted below because occupied enemy targets are
            // checked against the exact legal-move list before this fallback.
            else -> Unit
        }
    }

    BackHandler(onBack = onBack)

    DisposableEffect(session?.token, english) {
        if (session != null) {
            MatchKeepAliveService.start(
                context,
                session.token,
                if (english) "Connecting to an online chess match..." else "جارٍ الاتصال بمباراة الشطرنج...",
            )
        }
        onDispose { MatchKeepAliveService.stop(context) }
    }

    LaunchedEffect(session?.token, entryCoins, reconnectAttempt) {
        val active = session ?: return@LaunchedEffect
        if (sessionReplaced) return@LaunchedEffect
        connectionStatus = "connecting"
        errorMessage = ""
        val request = Request.Builder().url(CHESS_SOCKET_URL).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch(Dispatchers.Main.immediate) {
                    socket = webSocket
                    connectionStatus = "connected"
                    webSocket.send(JSONObject().put("type", "auth").put("token", active.token).toString())
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    val message = runCatching { JSONObject(text) }.getOrNull() ?: return@launch
                    when (message.optString("type")) {
                        "authenticated" -> {
                            val supportedGames = message.optJSONArray("supportedGames")
                            val supportsChess = supportedGames?.let { games ->
                                (0 until games.length()).any { games.optString(it) == "chess" }
                            } == true
                            connectionStatus = if (supportsChess) "connected" else "unsupported"
                            if (!supportsChess) {
                                errorMessage = if (english) {
                                    "Chess online is not enabled on the current server yet. Free practice is available."
                                } else {
                                    "الشطرنج الأونلاين غير مفعّل على الخادم الحالي بعد. يمكنك التدريب ضد الكمبيوتر."
                                }
                            } else if (!message.optBoolean("resumed", false)) {
                                webSocket.send(
                                    JSONObject()
                                        .put("type", "find_match")
                                        .put("gameType", "chess")
                                        .put("entryCoins", entryCoins)
                                        .toString(),
                                )
                            }
                        }
                        "queue" -> {
                            if (message.optString("gameType") != "chess") {
                                queueStatus = false
                                connectionStatus = "unsupported"
                                errorMessage = if (english) "This server does not support online chess yet." else "هذا الخادم لا يدعم الشطرنج الأونلاين بعد."
                            } else {
                                queueStatus = message.optString("status") == "waiting"
                            }
                            if (queueStatus) {
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "Searching for a chess opponent..." else "جارٍ البحث عن خصم للشطرنج...",
                                )
                            }
                        }
                        "match_found" -> {
                            if (message.optString("gameType") != "chess") {
                                queueStatus = false
                                inMatch = false
                                connectionStatus = "unsupported"
                                errorMessage = if (english) "The server resumed a different game. Your existing match was not changed." else "استعاد الخادم مباراة من نوع آخر. لم أغيّر المباراة الحالية."
                                return@launch
                            }
                            queueStatus = false
                            inMatch = true
                            gameOver = false
                            roomId = message.optString("roomId")
                            myMark = message.optString("mark")
                            opponent = message.optString("opponent")
                            prizeCoins = message.optString("prizeCoins", "0")
                            feeCoins = message.optString("feeCoins", "0")
                            winnerMark = null
                            isDraw = false
                            settlementMessage = ""
                            errorMessage = ""
                            selectedSquare = -1
                            pendingPromotion = emptyList()
                            MatchKeepAliveService.update(
                                context,
                                if (english) "Chess match against $opponent" else "مباراة شطرنج ضد $opponent",
                            )
                            if (!message.optBoolean("resumed", false)) {
                                MatchNotifications.showGameStarted(context, opponent, english)
                            }
                        }
                        "state" -> {
                            if (message.optString("gameType") != "chess" || !message.has("fen")) {
                                connectionStatus = "unsupported"
                                errorMessage = if (english) "The server did not send a chess position. Online chess is not enabled yet." else "لم يرسل الخادم وضعية شطرنج. الشطرنج الأونلاين غير مفعّل بعد."
                                return@launch
                            }
                            val fen = message.optString("fen", ChessEngine.START_FEN)
                            position = runCatching { ChessEngine.fromFen(fen) }.getOrElse { ChessEngine.initialPosition() }
                            currentMark = message.optString("currentMark")
                            deadlineAt = message.optLong("deadlineAt", 0L)
                            claimableDrawReason = message.optString("claimableDrawReason").takeUnless { it.isBlank() || it == "null" }.orEmpty()
                            val moveInfo = message.optJSONObject("lastMoveBy")
                            lastMove = moveInfo?.let {
                                val from = runCatching { ChessEngine.parseSquare(it.optString("from")) }.getOrNull()
                                val to = runCatching { ChessEngine.parseSquare(it.optString("to")) }.getOrNull()
                                if (from != null && to != null) {
                                    val promotion = if (it.isNull("promotion") || it.optString("promotion").isBlank()) null
                                        else it.optString("promotion").firstOrNull()
                                    ChessMove(from, to, promotion)
                                } else null
                            }
                            selectedSquare = -1
                            inMatch = true
                        }
                        "game_over" -> {
                            if (roomId.isNotBlank()) {
                                webSocket.send(
                                    JSONObject().put("type", "game_over_received").put("roomId", roomId).toString(),
                                )
                            }
                            val fen = message.optString("fen")
                            if (fen.isNotBlank()) {
                                position = runCatching { ChessEngine.fromFen(fen) }.getOrElse { position }
                            }
                            isDraw = message.isNull("winnerMark")
                            winnerMark = if (isDraw) null else message.optString("winnerMark")
                            claimableDrawReason = ""
                            gameOver = true
                            inMatch = false
                            deadlineAt = 0L
                            MatchKeepAliveService.stop(context)
                            val settlement = message.optJSONObject("settlement")
                            if (settlement != null) {
                                val paid = settlement.optString("prizeCoins", "0")
                                settlementMessage = when {
                                    isDraw -> if (english) "Draw — entry Coins refunded." else "تعادل — تمت إعادة Coins الدخول."
                                    winnerMark == myMark -> if (english) "You won. $paid Coins prize added." else "فزت! أضيفت جائزة $paid Coins إلى رصيدك."
                                    else -> if (english) "Match completed. Entry fee was settled." else "انتهت المباراة وتمت تسوية رسوم الدخول."
                                }
                            }
                        }
                        "left" -> {
                            queueStatus = false
                            inMatch = false
                            MatchKeepAliveService.stop(context)
                        }
                        "error" -> {
                            val code = message.optString("code")
                            errorMessage = when (code) {
                                "unauthorized" -> if (english) "Session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجددًا."
                                "invalid-match-table" -> if (english) "This Coins table is unavailable." else "طاولة Coins هذه غير متاحة."
                                "match-balance-check-failed" -> if (english) "Your Coins balance is not enough." else "رصيد Coins غير كافٍ."
                                "paid-matches-disabled" -> if (english) "Coins matches are unavailable." else "مباريات Coins غير متاحة حاليًا."
                                "not-your-turn" -> if (english) "Wait for your turn." else "انتظر دورك."
                                "illegal-chess-move" -> if (english) "That move is not legal." else "هذه النقلة غير قانونية."
                                "draw-not-claimable" -> if (english) "A draw cannot be claimed yet." else "لا يمكن المطالبة بالتعادل في هذه الوضعية."
                                "turn-expired" -> if (english) "Your clock expired." else "انتهى وقتك."
                                "settlement-pending" -> if (english) "Prize settlement is being retried." else "جارٍ إعادة محاولة تسوية الجائزة."
                                "replaced-by-new-session" -> if (english) "This account is active in another session." else "الحساب يعمل الآن في جلسة أخرى."
                                else -> if (english) "The chess server rejected this action ($code)." else "رفض خادم الشطرنج هذا الإجراء ($code)."
                            }
                            if (code == "unauthorized") connectionStatus = "unauthorized"
                            if (code == "replaced-by-new-session") {
                                sessionReplaced = true
                                connectionStatus = "replaced"
                                queueStatus = false
                                inMatch = false
                                MatchKeepAliveService.stop(context)
                            }
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (socket === webSocket && !gameOver && !sessionReplaced && connectionStatus != "unauthorized") {
                        connectionStatus = "reconnecting"
                        errorMessage = if (english) "Connection interrupted. Restoring your chess match..." else "انقطع الاتصال. جارٍ استعادة مباراة الشطرنج..."
                        socket = null
                        launch {
                            delay(1_500)
                            if (!gameOver && !sessionReplaced &&
                                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                            ) reconnectAttempt++
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (socket === webSocket && !gameOver && !sessionReplaced && connectionStatus != "unauthorized") {
                        connectionStatus = "reconnecting"
                        socket = null
                        launch {
                            delay(1_500)
                            if (!gameOver && !sessionReplaced &&
                                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                            ) reconnectAttempt++
                        }
                    }
                }
            }
        }

        val opened = client.newWebSocket(request, listener)
        socket = opened
        try {
            awaitCancellation()
        } finally {
            opened.cancel()
            if (socket === opened) socket = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> socket?.send(JSONObject().put("type", "away").toString())
                Lifecycle.Event.ON_START -> {
                    val activeSocket = socket
                    if (activeSocket == null) {
                        if (connectionStatus != "connecting") reconnectAttempt++
                    } else if (!activeSocket.send(JSONObject().put("type", "resume").toString())) {
                        activeSocket.cancel()
                        socket = null
                        reconnectAttempt++
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            try { socket?.close(1000, "screen-detached") } catch (_: Exception) { }
            socket = null
            client.dispatcher.executorService.shutdown()
            MatchKeepAliveService.stop(context)
        }
    }

    LaunchedEffect(deadlineAt, currentMark, gameOver) {
        while (deadlineAt > 0L && !gameOver) {
            val remaining = ((deadlineAt - System.currentTimeMillis()) / 1_000L).toInt() + 1
            secondsLeft = remaining.coerceIn(0, ChessEngine.TURN_SECONDS)
            if (remaining <= 0) break
            delay(200)
        }
    }

    if (session == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (english) "Sign in to play chess online." else "سجّل الدخول للعب الشطرنج أونلاين.", color = TextPrimary, fontSize = 18.sp)
            Button(onClick = onOpenAccount) { Text(if (english) "Open account" else "فتح الحساب") }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF08162D), Ink, Color(0xFF040A16))))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (entryCoins == 0) {
                        if (english) "Online chess" else "شطرنج أونلاين"
                    } else {
                        if (english) "$entryCoins Coin chess match" else "مباراة شطرنج دخولها $entryCoins Coins"
                    },
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                val statusText = when {
                    gameOver && isDraw -> if (english) "Draw" else "تعادل"
                    gameOver && winnerMark == myMark -> if (english) "You won!" else "فزت بالمباراة!"
                    gameOver -> if (english) "You lost" else "خسرت المباراة"
                    inMatch && currentMark == myMark -> if (english) "Your turn — $secondsLeft s" else "دورك — $secondsLeft ثانية"
                    inMatch -> if (english) "Opponent's turn — $secondsLeft s" else "دور الخصم — $secondsLeft ثانية"
                    queueStatus -> if (english) "Searching for an opponent..." else "جارٍ البحث عن خصم..."
                    connectionStatus == "connecting" -> if (english) "Connecting..." else "جارٍ الاتصال..."
                    connectionStatus == "unauthorized" -> if (english) "Session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجددًا."
                    connectionStatus == "unsupported" -> if (english) "Online chess is not enabled on this server yet." else "الشطرنج الأونلاين غير مفعّل على هذا الخادم بعد."
                    connectionStatus == "reconnecting" -> if (english) "Reconnecting and restoring your match..." else "جارٍ إعادة الاتصال واستعادة المباراة..."
                    connectionStatus == "replaced" -> if (english) "This account is active in another session." else "الحساب يعمل الآن في جلسة أخرى."
                    else -> if (english) "Starting matchmaking..." else "جارٍ بدء المطابقة..."
                }
                Text(statusText, color = if (gameOver && winnerMark == myMark) Emerald else Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (opponent.isNotBlank()) {
                    Text(if (english) "Opponent: $opponent" else "الخصم: $opponent", color = TextMuted, fontSize = 11.sp)
                }
                if (entryCoins > 0 && inMatch) {
                    Text(
                        if (english) "Prize $prizeCoins Coins • Platform fee $feeCoins"
                        else "الجائزة $prizeCoins Coins • رسم المنصة $feeCoins",
                        color = TextMuted,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (myMark == "X") (if (english) "You · White" else "أنت · الأبيض") else (if (english) "White" else "الأبيض"), color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(if (myMark == "O") (if (english) "You · Black" else "أنت · الأسود") else (if (english) "Black" else "الأسود"), color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }

        ChessBoardView(
            board = position.board,
            selectedSquare = selectedSquare.takeIf { it >= 0 },
            legalMoves = highlightedMoves,
            lastMove = lastMove,
            enabled = canMove,
            english = english,
            flipBoard = myMark == "O",
            onSquareTap = ::tapSquare,
        )

        Text(
            when {
                selectedSquare >= 0 && highlightedMoves.isEmpty() ->
                    if (english) "This piece has no legal move. A friendly pawn or piece may be blocking its path."
                    else "لا تملك هذه القطعة نقلة قانونية الآن؛ قد يكون أحد بيادقك أو قطعك يحجب طريقها."
                selectedSquare >= 0 ->
                    (if (english) "Available squares: " else "المربعات المتاحة: ") +
                        highlightedMoves.map { ChessEngine.squareName(it.to) }.distinct().joinToString(", ")
                else ->
                    if (english) "Tap a piece, then tap one of its highlighted squares to move."
                    else "حرّك القطعة بلمستين: اخترها أولاً ثم اختر أحد المربعات المظللة."
            },
            color = if (selectedSquare >= 0 && highlightedMoves.isEmpty()) Gold else TextMuted,
            fontSize = 10.sp,
        )

        Text(
            if (english) "25 seconds per move · White is at the bottom"
            else "25 ثانية لكل نقلة · الأبيض في الأسفل",
            color = TextMuted,
            fontSize = 9.sp,
        )

        if (claimableDrawReason.isNotBlank() && inMatch && !gameOver && currentMark == myMark) {
            TextButton(onClick = { send("claim_draw") }) {
                Text(
                    if (english) "Claim draw · $claimableDrawReason" else "المطالبة بالتعادل · $claimableDrawReason",
                    color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                )
            }
        }
        if (settlementMessage.isNotBlank()) {
            Text(settlementMessage, color = Emerald, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        if (errorMessage.isNotBlank()) {
            Text(errorMessage, color = Gold, fontSize = 10.sp)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (queueStatus || inMatch) {
                OutlinedButton(
                    onClick = {
                        send("leave")
                        MatchKeepAliveService.stop(context)
                        socket?.close(1000, "player-left")
                        onBack()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(if (english) "Leave match" else "مغادرة المباراة", color = Gold) }
            }
            Button(
                onClick = onBack,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
            ) { Text(if (english) "Back" else "رجوع") }
        }
    }

    if (pendingPromotion.isNotEmpty()) {
        val choices = pendingPromotion
        AlertDialog(
            onDismissRequest = { pendingPromotion = emptyList() },
            title = { Text(if (english) "Promote pawn" else "ترقية البيدق", color = TextPrimary) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    choices.forEach { move ->
                        TextButton(onClick = { submitMove(move) }) {
                            Text(
                                when (move.promotion) {
                                    'q' -> if (english) "Queen" else "وزير"
                                    'r' -> if (english) "Rook" else "قلعة"
                                    'b' -> if (english) "Bishop" else "فيل"
                                    else -> if (english) "Knight" else "حصان"
                                },
                                color = Gold,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotion = emptyList() }) {
                    Text(if (english) "Cancel" else "إلغاء", color = TextMuted)
                }
            },
        )
    }
}
