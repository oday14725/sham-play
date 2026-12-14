package com.example.xopvp.ui.games.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.ui.components.MatchmakingOverlay
import com.example.xopvp.service.MatchKeepAliveService
import com.example.xopvp.service.MatchNotifications
import com.example.xopvp.domain.games.chess.*
import com.example.xopvp.ui.theme.*
import kotlinx.coroutines.Dispatchers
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

private const val CHESS_SOCKET_URL = "wss://sham-play-api.odayveo1.workers.dev/api/game/ws"
private const val CHESS_ONLINE_TURN_SECONDS = 25
private val OnlineLightSquare = Color(0xFFE6D5B6)
private val OnlineDarkSquare = Color(0xFF526D65)
private val OnlineFiles = "abcdefgh"

@Composable
fun ChessOnlineScreen(
    entryCoins: Int,
    english: Boolean,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = LocalContext.current
    val session = remember { SessionStore(context.applicationContext).load() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val client = remember { OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build() }

    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    var connectionStatus by remember { mutableStateOf("connecting") }
    var queueStatus by remember { mutableStateOf(false) }
    var queueExpired by remember { mutableStateOf(false) }
    var queueDeadlineAt by remember { mutableStateOf(0L) }
    var queueSecondsLeft by remember { mutableIntStateOf(180) }
    var inMatch by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var roomId by remember { mutableStateOf("") }
    var myMark by remember { mutableStateOf("") }
    var opponent by remember { mutableStateOf("") }
    var xPlayer by remember { mutableStateOf("") }
    var oPlayer by remember { mutableStateOf("") }
    var currentMark by remember { mutableStateOf("X") }
    var position by remember { mutableStateOf(ChessEngine.initialPosition()) }
    var deadlineAt by remember { mutableStateOf(0L) }
    var secondsLeft by remember { mutableIntStateOf(CHESS_ONLINE_TURN_SECONDS) }
    var winnerMark by remember { mutableStateOf<String?>(null) }
    var isDraw by remember { mutableStateOf(false) }
    var resultReason by remember { mutableStateOf("") }
    var prizeCoins by remember { mutableStateOf("0") }
    var feeCoins by remember { mutableStateOf("0") }
    var claimableDrawReason by remember { mutableStateOf("") }
    var lastMoveFrom by remember { mutableStateOf("") }
    var lastMoveTo by remember { mutableStateOf("") }
    var autoMoveNotice by remember { mutableStateOf("") }
    var selected by remember { mutableIntStateOf(-1) }
    var promotion by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var awaitingMove by remember { mutableStateOf(false) }
    var resignDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun send(type: String, extra: JSONObject = JSONObject()) {
        val active = socket ?: return
        extra.put("type", type)
        active.send(extra.toString())
    }

    fun startSearch() {
        queueExpired = false
        queueStatus = true
        queueDeadlineAt = System.currentTimeMillis() + 180_000L
        queueSecondsLeft = 180
        errorMessage = ""
        send("find_match", JSONObject().put("entryCoins", entryCoins).put("gameType", "chess"))
    }

    fun cancelSearch() {
        send("leave")
        queueStatus = false
        queueDeadlineAt = 0L
        MatchKeepAliveService.stop(context)
        try { socket?.close(1000, "cancel-chess-search") } catch (_: Exception) { }
        onBack()
    }

    fun submitMove(move: ChessMove) {
        if (!inMatch || gameOver || currentMark != myMark || awaitingMove) return
        val extra = JSONObject()
            .put("from", ChessEngine.squareName(move.from))
            .put("to", ChessEngine.squareName(move.to))
        move.promotion?.let { extra.put("promotion", it.fen.toString()) }
        send("move", extra)
        awaitingMove = true
        selected = -1
        promotion = emptyList()
    }

    fun tap(square: Int) {
        if (!inMatch || gameOver || currentMark != myMark || awaitingMove || promotion.isNotEmpty()) return
        val moves = position.legalMoves()
        val piece = position.pieceAt(square)
        val mySide = if (myMark == "X") ChessSide.WHITE else ChessSide.BLACK
        if (selected < 0) {
            if (piece?.side == mySide) selected = square
            return
        }
        if (square == selected) { selected = -1; return }
        if (piece?.side == mySide) { selected = square; return }
        val choices = moves.filter { it.from == selected && it.to == square }
        when {
            choices.size > 1 -> promotion = choices
            choices.size == 1 -> submitMove(choices.single())
            else -> selected = -1
        }
    }

    BackHandler(onBack = onBack)

    DisposableEffect(session?.token, english) {
        val active = session
        if (active != null) {
            MatchKeepAliveService.start(
                context,
                active.token,
                if (english) "Connecting to an online chess match..." else "جارٍ الاتصال بمباراة شطرنج أونلاين...",
            )
        }
        onDispose { MatchKeepAliveService.stop(context) }
    }

    DisposableEffect(session?.token, entryCoins, reconnectAttempt) {
        val activeSession = session
        if (activeSession == null) return@DisposableEffect onDispose { }
        connectionStatus = "connecting"
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch(Dispatchers.Main.immediate) {
                    socket = webSocket
                    connectionStatus = "authenticating"
                    // Keep the matchmaking UI visible during the auth handshake.
                    // The server will replace it with a resumed match if one exists.
                    queueExpired = false
                    queueStatus = true
                    queueDeadlineAt = System.currentTimeMillis() + 180_000L
                    queueSecondsLeft = 180
                    MatchKeepAliveService.update(
                        context,
                        if (english) "Connecting to chess matchmaking..." else "جارٍ الاتصال بمطابقة الشطرنج...",
                    )
                    webSocket.send(
                        JSONObject()
                            .put("type", "auth")
                            .put("token", activeSession.token)
                            .put("gameType", "chess")
                            .toString(),
                    )
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    try {
                        val message = JSONObject(text)
                        when (message.optString("type")) {
                            "authenticated" -> {
                                connectionStatus = "connected"
                                val activeGameType = message.optString("activeGameType")
                                if (activeGameType.isNotBlank() && activeGameType != "chess") {
                                    queueStatus = false
                                    queueDeadlineAt = 0L
                                    connectionStatus = "active-other-game"
                                    errorMessage = if (english) {
                                        "You already have an active XO match. Finish or leave it before starting chess."
                                    } else {
                                        "لديك مباراة XO نشطة. أكملها أو غادرها قبل بدء مباراة الشطرنج."
                                    }
                                } else if (message.optBoolean("resumed", false)) {
                                    // The server will now send match_found/state for the restored chess room.
                                    queueStatus = false
                                    queueDeadlineAt = 0L
                                } else {
                                    queueExpired = false
                                    queueStatus = true
                                    queueDeadlineAt = System.currentTimeMillis() + 180_000L
                                    queueSecondsLeft = 180
                                    MatchKeepAliveService.update(
                                        context,
                                        if (english) "Searching for a chess opponent..." else "جارٍ البحث عن خصم للشطرنج...",
                                    )
                                    webSocket.send(
                                        JSONObject()
                                            .put("type", "find_match")
                                            .put("entryCoins", entryCoins)
                                            .put("gameType", "chess")
                                            .toString(),
                                    )
                                }
                            }
                            "queue" -> {
                                queueStatus = message.optString("status") == "waiting"
                                if (queueStatus) {
                                    queueExpired = false
                                    queueDeadlineAt = message.optLong("deadlineAt", System.currentTimeMillis() + 180_000L)
                                    queueSecondsLeft = 180
                                }
                                errorMessage = ""
                                if (queueStatus) MatchKeepAliveService.update(
                                    context,
                                    if (english) "Searching for a chess opponent..." else "جارٍ البحث عن خصم للشطرنج...",
                                )
                            }
                            "queue_timeout" -> {
                                queueStatus = false
                                queueDeadlineAt = 0L
                                queueExpired = true
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "No chess opponent found. You can search again." else "لم نعثر على خصم للشطرنج؛ يمكنك إعادة البحث.",
                                )
                            }
                            "match_found" -> {
                                queueStatus = false
                                queueExpired = false
                                queueDeadlineAt = 0L
                                roomId = message.optString("roomId")
                                myMark = message.optString("mark")
                                opponent = message.optString("opponent")
                                prizeCoins = message.optString("prizeCoins", "0")
                                feeCoins = message.optString("feeCoins", "0")
                                queueStatus = false
                                inMatch = true
                                gameOver = false
                                winnerMark = null
                                isDraw = false
                                resultReason = ""
                                selected = -1
                                promotion = emptyList()
                                awaitingMove = false
                                errorMessage = ""
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "Chess match against $opponent" else "مباراة شطرنج ضد $opponent",
                                )
                                if (!message.optBoolean("resumed", false)) MatchNotifications.showGameStarted(context, opponent, english)
                            }
                            "state" -> {
                                val fen = message.optString("fen", "")
                                if (fen.isNotBlank()) position = ChessEngine.fromFen(fen)
                                currentMark = message.optString("currentMark", "X")
                                deadlineAt = message.optLong("deadlineAt", 0L)
                                val players = message.optJSONObject("players")
                                xPlayer = players?.optString("X").orEmpty()
                                oPlayer = players?.optString("O").orEmpty()
                                claimableDrawReason = message.optString("claimableDrawReason").takeUnless { it == "null" }.orEmpty()
                                val last = message.optJSONObject("lastMoveBy")
                                if (last != null) {
                                    lastMoveFrom = last.optString("from")
                                    lastMoveTo = last.optString("to")
                                    autoMoveNotice = if (last.optString("actor") == "computer" && last.optString("trigger") == "timeout") {
                                        if (english) "Your clock expired. The computer made one move for you." else "انتهى وقتك؛ نفّذ الكمبيوتر نقلة واحدة نيابةً عنك."
                                    } else ""
                                }
                                awaitingMove = false
                                inMatch = true
                                queueStatus = false
                            }
                            "game_over" -> {
                                val fen = message.optString("fen", "")
                                if (fen.isNotBlank()) position = ChessEngine.fromFen(fen)
                                if (roomId.isNotBlank()) {
                                    webSocket.send(JSONObject().put("type", "game_over_received").put("roomId", roomId).toString())
                                }
                                isDraw = message.isNull("winnerMark")
                                winnerMark = if (isDraw) null else message.optString("winnerMark")
                                resultReason = message.optString("reason")
                                gameOver = true
                                inMatch = false
                                queueStatus = false
                                MatchKeepAliveService.stop(context)
                                deadlineAt = 0L
                                awaitingMove = false
                                val settlement = message.optJSONObject("settlement")
                                if (settlement != null && settlement.optString("status") == "settled") {
                                    prizeCoins = settlement.optString("prizeCoins", prizeCoins)
                                }
                            }
                            "left" -> {
                                queueStatus = false
                                inMatch = false
                                deadlineAt = 0L
                            }
                            "error" -> {
                                val code = message.optString("code")
                                if (!inMatch) {
                                    queueStatus = false
                                    queueDeadlineAt = 0L
                                }
                                if (code in setOf("illegal-chess-move", "not-your-turn", "turn-expired-auto-moved", "computer-playing")) {
                                    awaitingMove = false
                                }
                                errorMessage = when (code) {
                                    "match-balance-check-failed", "insufficient-balance" -> if (english) "Not enough Coins for this table." else "رصيد Coins غير كافٍ لهذه الطاولة."
                                    "paid-matches-disabled" -> if (english) "Paid tables are temporarily unavailable." else "طاولات Coins غير متاحة حالياً."
                                    "already-in-match" -> if (english) "You already have an active match. Finish or leave it before starting another game." else "لديك مباراة نشطة بالفعل. أكملها أو غادرها قبل بدء مباراة أخرى."
                                    "turn-expired-auto-moved" -> if (english) "Time expired: the computer made one move for you." else "انتهى الوقت: نفّذ الكمبيوتر نقلة واحدة نيابةً عنك."
                                    "illegal-chess-move" -> if (english) "That move is not legal." else "هذه النقلة غير قانونية."
                                    "settlement-pending" -> if (english) "The match result is being settled securely." else "جارٍ إتمام تسوية نتيجة المباراة بأمان."
                                    "replaced-by-new-session" -> if (english) "This account is active in another app session." else "الحساب يعمل الآن في جلسة تطبيق أخرى."
                                    else -> if (english) "Connection error: $code" else "خطأ اتصال: $code"
                                }
                                if (code == "unauthorized") connectionStatus = "unauthorized"
                                if (code == "replaced-by-new-session") {
                                    connectionStatus = "replaced"
                                    queueStatus = false
                                    inMatch = false
                                }
                                if (code == "match-not-found-refunded") queueStatus = false
                            }
                        }
                    } catch (_: Exception) {
                        errorMessage = if (english) "Could not read the chess server response." else "تعذرت قراءة استجابة خادم الشطرنج."
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (socket === webSocket && !gameOver && connectionStatus != "unauthorized" && connectionStatus != "replaced") {
                        queueStatus = false
                        queueDeadlineAt = 0L
                        connectionStatus = "reconnecting"
                        socket = null
                        launch {
                            delay(1_500)
                            if (!gameOver && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) reconnectAttempt++
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (socket === webSocket && !gameOver && connectionStatus != "unauthorized" && connectionStatus != "replaced") {
                        connectionStatus = "reconnecting"
                        socket = null
                        launch {
                            delay(1_500)
                            if (!gameOver && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) reconnectAttempt++
                        }
                    }
                }
            }
        }
        val opened = client.newWebSocket(Request.Builder().url(CHESS_SOCKET_URL).build(), listener)
        socket = opened
        onDispose {
            if (socket === opened) socket = null
            try { opened.close(1000, "chess-screen-detached") } catch (_: Exception) { }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> socket?.send(JSONObject().put("type", "away").toString())
                Lifecycle.Event.ON_START -> {
                    val active = socket
                    if (active == null && connectionStatus != "connecting" && !gameOver) reconnectAttempt++
                    else active?.send(JSONObject().put("type", "resume").toString())
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(client) {
        onDispose {
            try { socket?.close(1000, "chess-screen-closed") } catch (_: Exception) { }
            socket = null
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    LaunchedEffect(queueStatus, queueDeadlineAt) {
        while (queueStatus) {
            val endAt = if (queueDeadlineAt > 0L) queueDeadlineAt else System.currentTimeMillis() + 180_000L
            val remaining = ((endAt - System.currentTimeMillis() + 999L) / 1_000L).toInt()
            queueSecondsLeft = remaining.coerceIn(0, 180)
            if (remaining <= 0) break
            delay(250L)
        }
    }

    LaunchedEffect(deadlineAt, gameOver, inMatch) {
        while (deadlineAt > 0L && inMatch && !gameOver) {
            val remaining = ((deadlineAt - System.currentTimeMillis() + 999L) / 1_000L).toInt()
            secondsLeft = remaining.coerceIn(0, CHESS_ONLINE_TURN_SECONDS)
            if (remaining <= 0) break
            delay(200L)
        }
    }

    if (session == null) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (english) "Sign in to play chess online." else "سجّل الدخول للعب الشطرنج أونلاين.", color = TextPrimary, fontSize = 18.sp)
            Button(onClick = onOpenAccount) { Text(if (english) "Open account" else "فتح الحساب") }
        }
        return
    }

    val gameStatus = remember(position) { ChessEngine.status(position) }
    val sideToMove = if (currentMark == "X") ChessSide.WHITE else ChessSide.BLACK
    val moves = remember(position) { position.legalMoves() }
    val targets = if (selected >= 0) moves.filter { it.from == selected }.map { it.to }.toSet() else emptySet()
    val myTurn = inMatch && !gameOver && currentMark == myMark
    val lastFrom = lastMoveFrom.takeIf { it.matches(Regex("^[a-h][1-8]$")) }?.let(ChessEngine::parseSquare)
    val lastTo = lastMoveTo.takeIf { it.matches(Regex("^[a-h][1-8]$")) }?.let(ChessEngine::parseSquare)

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080F1D), Color(0xFF142139), Color(0xFF080D1C)))).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Gold, AccentCyan.copy(alpha = .4f), AccentViolet)), RoundedCornerShape(17.dp)),
            shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = PanelRaised),
        ) {
            Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (english) "SHAM PLAY  •  CHESS ONLINE" else "SHAM PLAY  •  الشطرنج أونلاين", color = Gold, fontWeight = FontWeight.Black, fontSize = 9.sp, letterSpacing = 1.sp)
                Text(
                    when {
                        gameOver && isDraw -> if (english) "Draw" else "تعادل"
                        gameOver && winnerMark == myMark -> if (english) "You won!" else "فزت بالمباراة!"
                        gameOver -> if (english) "You lost" else "خسرت المباراة"
                        inMatch && myTurn -> if (english) "Your turn · $secondsLeft s" else "دورك · $secondsLeft ثانية"
                        inMatch -> if (english) "Opponent's turn · $secondsLeft s" else "دور الخصم · $secondsLeft ثانية"
                        queueStatus -> if (english) "Searching for an opponent..." else "جارٍ البحث عن خصم..."
                        queueExpired -> if (english) "No opponent found within three minutes." else "لم نعثر على خصم خلال ثلاث دقائق."
                        connectionStatus == "connecting" -> if (english) "Connecting..." else "جارٍ الاتصال..."
                        connectionStatus == "authenticating" -> if (english) "Connecting to matchmaking..." else "جارٍ الاتصال بالمطابقة..."
                        connectionStatus == "unauthorized" -> if (english) "Session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجدداً."
                        connectionStatus == "replaced" -> if (english) "This account is active in another app session." else "الحساب يعمل الآن في جلسة تطبيق أخرى."
                        connectionStatus == "active-other-game" -> if (english) "Finish your active XO match before searching for chess." else "أكمل مباراة XO النشطة قبل البحث عن مباراة شطرنج."
                        else -> if (english) "Waiting for matchmaking..." else "بانتظار بدء المطابقة..."
                    },
                    color = if (gameOver && winnerMark == myMark) Emerald else GoldLight,
                    fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                )
                if (opponent.isNotBlank()) Text(if (english) "Opponent: $opponent" else "الخصم: $opponent", color = TextMuted, fontSize = 11.sp)
                if (entryCoins > 0) Text(
                    if (english) "Entry $entryCoins Coins · Prize $prizeCoins · Fee $feeCoins"
                    else "الدخول $entryCoins Coins · الجائزة $prizeCoins · الرسوم $feeCoins",
                    color = TextMuted, fontSize = 10.sp,
                )
                Text(if (english) "25 seconds per turn · computer auto-move on timeout" else "25 ثانية لكل دور · الكمبيوتر ينفّذ نقلة عند انتهاء الوقت", color = TextMuted, fontSize = 9.sp)
            }
        }

        if (inMatch || gameOver) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("X · $xPlayer", color = GoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("O · $oPlayer", color = AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            when {
                gameOver && isDraw -> if (english) "Draw · $resultReason" else "تعادل · $resultReason"
                gameOver && winnerMark == myMark -> if (english) "Winner: you" else "الفائز: أنت"
                gameOver -> if (english) "Winner: $opponent" else "الفائز: $opponent"
                claimableDrawReason.isNotBlank() && myTurn -> if (english) "Draw claim available" else "يمكنك إعلان التعادل"
                myTurn -> if (english) "Your pieces are active" else "قطعك هي التي تتحرك الآن"
                inMatch -> if (english) "Waiting for opponent" else "بانتظار الخصم"
                else -> if (english) "Chess matchmaking" else "مطابقة الشطرنج"
            },
            color = if (gameStatus.inCheck && inMatch) Color(0xFFFF8B80) else TextMuted,
            fontWeight = FontWeight.SemiBold, fontSize = 10.sp,
        )

        Surface(
            Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(14.dp)),
            shape = RoundedCornerShape(14.dp), color = Color(0xFF1D2D40),
            border = BorderStroke(1.dp, Gold.copy(alpha = .38f)),
        ) {
            Column(Modifier.padding(4.dp)) {
                for (row in 0..7) Row(Modifier.fillMaxWidth()) {
                    for (file in 0..7) {
                        val displaySquare = row * 8 + file
                        val square = if (myMark == "O") 63 - displaySquare else displaySquare
                        val piece = position.pieceAt(square)
                        val light = (row + file) % 2 == 0
                        val last = square == lastFrom || square == lastTo
                        val shade = when {
                            selected == square -> Color(0xFFC59A43)
                            square in targets -> if (piece == null) Color(0xFF89AD7E) else Color(0xFFDBB46F)
                            last -> if (light) Color(0xFFE2C76E) else Color(0xFFB89B4D)
                            light -> OnlineLightSquare
                            else -> OnlineDarkSquare
                        }
                        Box(Modifier.weight(1f).aspectRatio(1f).background(shade).clickable(enabled = myTurn && !awaitingMove && promotion.isEmpty()) { tap(square) }, contentAlignment = Alignment.Center) {
                            if (square in targets && piece == null) Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF29483A).copy(alpha = .72f)))
                            if (piece != null) WoodChessPiece(piece)
                            if (file == 0) Text((8 - square / 8).toString(), Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp), color = if (light) OnlineDarkSquare else OnlineLightSquare, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                            if (row == 7) Text(OnlineFiles[square % 8].toString(), Modifier.align(Alignment.BottomEnd).padding(end = 2.dp), color = if (light) OnlineDarkSquare else OnlineLightSquare, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (errorMessage.isNotBlank()) Text(errorMessage, color = GoldLight, fontSize = 10.sp)
        if (autoMoveNotice.isNotBlank() && inMatch) Text(autoMoveNotice, color = AccentCyan, fontWeight = FontWeight.SemiBold, fontSize = 10.sp)
        if (gameOver) {
            Text(
                if (isDraw) {
                    if (english) "Entry Coins refunded." else "تمت إعادة Coins الدخول."
                } else if (winnerMark == myMark) {
                    if (english) "You received $prizeCoins Coins." else "حصلت على جائزة $prizeCoins Coins."
                } else {
                    if (english) "Match settled." else "تمت تسوية المباراة."
                },
                color = Emerald, fontWeight = FontWeight.Bold, fontSize = 11.sp,
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (claimableDrawReason.isNotBlank() && myTurn && !gameOver) {
                OutlinedButton(onClick = { send("claim_draw") }, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, AccentCyan)) {
                    Text(if (english) "Claim draw" else "إعلان تعادل", color = AccentCyan, fontSize = 10.sp)
                }
            }
            if (inMatch && !gameOver) {
                OutlinedButton(onClick = { resignDialog = true }, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Color(0xFFFF8175))) {
                    Text(if (english) "Resign" else "انسحاب", color = Color(0xFFFF9A8F), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
            if (queueStatus) {
                OutlinedButton(onClick = ::cancelSearch, modifier = Modifier.weight(1f)) {
                    Text(if (english) "Cancel search" else "إلغاء البحث", color = Gold, fontSize = 10.sp)
                }
            } else if (queueExpired) {
                OutlinedButton(onClick = ::startSearch, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, AccentCyan)) {
                    Text(if (english) "Search again" else "إعادة البحث", color = AccentCyan, fontSize = 10.sp)
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 7.dp)) {
            Text(if (english) "Back to chess" else "العودة للشطرنج", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }

    if (queueStatus) {
        MatchmakingOverlay(
            english = english,
            title = if (english) "Finding your chess opponent" else "نبحث عن خصم للشطرنج",
            subtitle = if (english) "Free and Coins matches are paired only with the same game and table." else "تتم مطابقة اللاعبين حسب اللعبة والطاولة نفسها.",
            leftGlyph = "♔",
            rightGlyph = "♟",
            secondsRemaining = queueSecondsLeft,
            onCancel = ::cancelSearch,
        )
    }

    if (promotion.isNotEmpty()) AlertDialog(
        onDismissRequest = { promotion = emptyList() }, containerColor = Panel,
        title = { Text(if (english) "Promote pawn" else "ترقية البيدق", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                promotion.forEach { move ->
                    Button(onClick = { submitMove(move) }, colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = GoldLight)) {
                        Text(chessOnlineGlyph(ChessPiece(sideToMove, move.promotion!!)), fontSize = 26.sp, fontFamily = FontFamily.Serif)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { promotion = emptyList() }) { Text(if (english) "Cancel" else "إلغاء", color = TextMuted) } },
    )

    if (resignDialog) AlertDialog(
        onDismissRequest = { resignDialog = false }, containerColor = Panel,
        title = { Text(if (english) "Resign the match?" else "هل تريد الانسحاب من المباراة؟", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(if (english) "The match will end immediately and your opponent will be the winner. Paid table results will be settled by the server."
            else "ستنتهي المباراة فوراً ويُعلن خصمك فائزاً. تتم تسوية نتائج طاولات Coins من الخادم.", color = TextMuted) },
        confirmButton = {
            TextButton(onClick = { send("resign"); resignDialog = false }) {
                Text(if (english) "Confirm resignation" else "تأكيد الانسحاب", color = Color(0xFFFF9A8F), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { resignDialog = false }) { Text(if (english) "Continue playing" else "متابعة اللعب", color = TextMuted) } },
    )
}

private fun chessOnlineGlyph(piece: ChessPiece): String = when (piece.side) {
    ChessSide.WHITE -> when (piece.type) {
        ChessPieceType.KING -> "♔"; ChessPieceType.QUEEN -> "♕"; ChessPieceType.ROOK -> "♖"
        ChessPieceType.BISHOP -> "♗"; ChessPieceType.KNIGHT -> "♘"; ChessPieceType.PAWN -> "♙"
    }
    ChessSide.BLACK -> when (piece.type) {
        ChessPieceType.KING -> "♚"; ChessPieceType.QUEEN -> "♛"; ChessPieceType.ROOK -> "♜"
        ChessPieceType.BISHOP -> "♝"; ChessPieceType.KNIGHT -> "♞"; ChessPieceType.PAWN -> "♟"
    }
}
