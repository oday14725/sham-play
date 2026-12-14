package com.example.xopvp.ui.games.xo

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.data.remote.ShamApi
import com.example.xopvp.data.remote.ShamApiException
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.ui.components.MatchmakingOverlay
import com.example.xopvp.service.MatchKeepAliveService
import com.example.xopvp.service.MatchNotifications
import com.example.xopvp.ui.theme.AccentBlue
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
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

private const val ONLINE_BOARD_SIZE = 15
private const val ONLINE_BOARD_CELLS = ONLINE_BOARD_SIZE * ONLINE_BOARD_SIZE
private const val GAME_SOCKET_URL = "wss://sham-play-api.odayveo1.workers.dev/api/game/ws"

@Composable
fun PaidMatchSetup(
    english: Boolean,
    onBack: () -> Unit,
    onChoose: (Int) -> Unit,
    gameTitleArabic: String = "خمسة متتالية",
    gameTitleEnglish: String = "Five in a Row",
    checkingBalance: Boolean = false,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF171A42), Color(0xFF080D21)))).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (english) "$gameTitleEnglish · Coin match tables" else "طاولات Coins · $gameTitleArabic",
            color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
        )
        Text(
            if (english) "You are matched for up to three minutes. Coins are reserved only after an opponent is found; if the search expires, no entry is charged." else "تستمر المطابقة حتى ثلاث دقائق. لا يُحجز مبلغ الدخول إلا بعد العثور على خصم؛ وإذا انتهى البحث فلن تُخصم رسوم دخول.",
            color = TextMuted,
            fontSize = 12.sp,
        )
        listOf(
            Triple(2, 3, 1),
            Triple(3, 5, 1),
            Triple(5, 8, 2),
        ).forEach { (entry, prize, fee) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = PanelRaised),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$entry Coins", color = Gold, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (english) "Prize $prize • Platform fee $fee" else "الجائزة $prize • رسم المنصة $fee",
                            color = TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                    Button(
                        onClick = { onChoose(entry) },
                        enabled = !checkingBalance,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = PanelRaised),
                    ) {
                        Text(
                            when {
                                checkingBalance -> if (english) "Checking balance..." else "جارٍ التحقق من الرصيد..."
                                english -> "Enter"
                                else -> "دخول"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(if (english) "Back" else "رجوع", color = Gold)
        }
    }
}

@Composable
fun OnlineMatchScreen(
    entryCoins: Int,
    english: Boolean,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val session = remember { SessionStore(context.applicationContext).load() }
    val scope = rememberCoroutineScope()
    val client = remember { OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build() }

    val board = remember { mutableStateListOf<String>().apply { repeat(ONLINE_BOARD_CELLS) { add("") } } }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var roomId by remember { mutableStateOf("") }
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    var sessionReplaced by remember { mutableStateOf(false) }
    var connectionStatus by remember { mutableStateOf("connecting") }
    var queueStatus by remember { mutableStateOf(false) }
    var queueExpired by remember { mutableStateOf(false) }
    var queueDeadlineAt by remember { mutableStateOf(0L) }
    var queueSecondsLeft by remember { mutableIntStateOf(180) }
    var inMatch by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var myMark by remember { mutableStateOf("") }
    var currentMark by remember { mutableStateOf("") }
    var opponent by remember { mutableStateOf("") }
    var opponentId by remember { mutableStateOf("") }
    var opponentAvatarUpdatedAt by remember { mutableStateOf("") }
    var showReportDialog by remember { mutableStateOf(false) }
    var showResignDialog by remember { mutableStateOf(false) }
    var reportBusy by remember { mutableStateOf(false) }
    var reportMessage by remember { mutableStateOf("") }
    var xPlayer by remember { mutableStateOf("") }
    var oPlayer by remember { mutableStateOf("") }
    var xIsComputer by remember { mutableStateOf(false) }
    var oIsComputer by remember { mutableStateOf(false) }
    var deadlineAt by remember { mutableStateOf(0L) }
    var secondsLeft by remember { mutableIntStateOf(25) }
    var winnerMark by remember { mutableStateOf<String?>(null) }
    var isDraw by remember { mutableStateOf(false) }
    var prizeCoins by remember { mutableStateOf("0") }
    var feeCoins by remember { mutableStateOf("0") }
    var settlementMessage by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    fun send(type: String, extra: JSONObject = JSONObject()) {
        val currentSocket = socket ?: return
        extra.put("type", type)
        currentSocket.send(extra.toString())
    }

    fun startSearch() {
        queueExpired = false
        queueStatus = true
        queueDeadlineAt = System.currentTimeMillis() + 180_000L
        queueSecondsLeft = 180
        errorMessage = ""
        send("find_match", JSONObject().put("entryCoins", entryCoins).put("gameType", "gomoku"))
    }

    fun cancelSearch() {
        send("leave")
        queueStatus = false
        queueDeadlineAt = 0L
        MatchKeepAliveService.stop(context)
        try { socket?.close(1000, "cancel-gomoku-search") } catch (_: Exception) { }
        onBack()
    }

    fun submitPlayerReport(reason: String) {
        val active = session ?: return
        if (opponent.isBlank() || opponentId.isBlank() || reportBusy) return
        reportBusy = true
        scope.launch {
            try {
                ShamApi.post(
                    "/api/reports",
                    JSONObject()
                        .put("targetUsername", opponent)
                        .put("reason", reason),
                    active.token,
                )
                reportMessage = if (english) "Report sent to moderation." else "تم إرسال البلاغ إلى فريق الإشراف."
                showReportDialog = false
            } catch (error: Exception) {
                val code = (error as? ShamApiException)?.code
                reportMessage = when (code) {
                    "report-already-submitted" -> if (english) "You already reported this issue." else "سبق أن أبلغت عن هذه المخالفة."
                    "report-limit-reached" -> if (english) "Daily report limit reached." else "وصلت إلى حد البلاغات اليومي."
                    "report-target-unavailable" -> if (english) "This player is no longer available." else "هذا اللاعب غير متاح حاليًا."
                    else -> if (english) "Could not send the report." else "تعذر إرسال البلاغ."
                }
            } finally {
                reportBusy = false
            }
        }
    }

    BackHandler(onBack = onBack)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(session?.token, english) {
        val active = session
        if (active != null) {
            MatchKeepAliveService.start(
                context,
                active.token,
                if (english) "Connecting to an online match..." else "جارٍ الاتصال بالمباراة...",
            )
        }
        onDispose { MatchKeepAliveService.stop(context) }
    }

    LaunchedEffect(session?.token, entryCoins, reconnectAttempt) {
        if (session == null) return@LaunchedEffect
        connectionStatus = "connecting"
        errorMessage = ""
        val request = Request.Builder().url(GAME_SOCKET_URL).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch(Dispatchers.Main.immediate) {
                    socket = webSocket
                    connectionStatus = "connected"
                    webSocket.send(JSONObject().put("type", "auth").put("token", session.token).toString())
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    try {
                        val message = JSONObject(text)
                        when (message.optString("type")) {
                            "authenticated" -> {
                                connectionStatus = "connected"
                                if (!message.optBoolean("resumed", false)) {
                                    webSocket.send(
                                        JSONObject()
                                            .put("type", "find_match")
                                            .put("entryCoins", entryCoins)
                                            .put("gameType", "gomoku")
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
                                    MatchKeepAliveService.update(
                                        context,
                                        if (english) "Searching for an opponent..." else "جارٍ البحث عن خصم...",
                                    )
                                }
                            }
                            "queue_timeout" -> {
                                queueStatus = false
                                queueDeadlineAt = 0L
                                queueExpired = true
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "No opponent found. You can search again." else "لم نعثر على خصم؛ يمكنك إعادة البحث.",
                                )
                                errorMessage = if (english) "No opponent found within three minutes. You can search again." else "لم نعثر على خصم خلال ثلاث دقائق. يمكنك إعادة البحث."
                            }
                            "match_found" -> {
                                queueStatus = false
                                queueExpired = false
                                queueDeadlineAt = 0L
                                inMatch = true
                                gameOver = false
                                roomId = message.optString("roomId")
                                myMark = message.optString("mark")
                                opponent = message.optString("opponent")
                                opponentId = message.optString("opponentId")
                                opponentAvatarUpdatedAt = message.optString("opponentAvatarUpdatedAt")
                                MatchKeepAliveService.update(
                                    context,
                                    if (english) "Match active against $opponent" else "مباراة جارية ضد $opponent",
                                )
                                if (!message.optBoolean("resumed", false)) {
                                    MatchNotifications.showGameStarted(context, opponent, english)
                                }
                                prizeCoins = message.optString("prizeCoins", "0")
                                feeCoins = message.optString("feeCoins", "0")
                                winnerMark = null
                                isDraw = false
                                settlementMessage = ""
                                errorMessage = ""
                            }
                            "state" -> {
                                val incomingBoard = message.optJSONArray("board") ?: JSONArray()
                                for (i in 0 until ONLINE_BOARD_CELLS) {
                                    board[i] = incomingBoard.optString(i, "")
                                }
                                currentMark = message.optString("currentMark")
                                deadlineAt = message.optLong("deadlineAt", 0L)
                                val players = message.optJSONObject("players")
                                xPlayer = players?.optString("X").orEmpty()
                                oPlayer = players?.optString("O").orEmpty()
                                val playerIds = message.optJSONObject("playerIds")
                                if (playerIds != null) {
                                    opponentId = if (myMark == "X") playerIds.optString("O") else playerIds.optString("X")
                                }
                                val avatarVersions = message.optJSONObject("playerAvatarVersions")
                                if (avatarVersions != null) {
                                    opponentAvatarUpdatedAt = if (myMark == "X") {
                                        avatarVersions.optString("O")
                                    } else {
                                        avatarVersions.optString("X")
                                    }
                                }
                                val bots = message.optJSONObject("computerControlled")
                                xIsComputer = bots?.optBoolean("X", false) ?: false
                                oIsComputer = bots?.optBoolean("O", false) ?: false
                                inMatch = true
                            }
                            "game_over" -> {
                                if (roomId.isNotBlank()) {
                                    webSocket.send(
                                        JSONObject()
                                            .put("type", "game_over_received")
                                            .put("roomId", roomId)
                                            .toString(),
                                    )
                                }
                                val incomingBoard = message.optJSONArray("board") ?: JSONArray()
                                for (i in 0 until ONLINE_BOARD_CELLS) {
                                    board[i] = incomingBoard.optString(i, "")
                                }
                                isDraw = message.isNull("winnerMark")
                                winnerMark = if (isDraw) null else message.optString("winnerMark")
                                gameOver = true
                                inMatch = false
                                MatchKeepAliveService.stop(context)
                                deadlineAt = 0L
                                val settlement = message.optJSONObject("settlement")
                                if (settlement != null) {
                                    val paid = settlement.optString("prizeCoins", "0")
                                    settlementMessage = if (isDraw) {
                                        if (english) "Draw — entry Coins refunded." else "تعادل — تمت إعادة Coins الدخول."
                                    } else if (winnerMark == myMark) {
                                        if (english) "You won. $paid Coins prize added." else "فزت! أضيفت جائزة $paid Coins إلى رصيدك."
                                    } else {
                                        if (english) "Match completed. Entry fee was used." else "انتهت المباراة وتمت تسوية رسوم الدخول."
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
                                errorMessage = translateMatchError(code, english)
                                if (code == "match-not-found-refunded") {
                                    queueStatus = false
                                    MatchKeepAliveService.stop(context)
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
                    } catch (_: Exception) {
                        errorMessage = if (english) "Could not read the server response." else "تعذرت قراءة استجابة الخادم."
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (socket === webSocket && !gameOver && !sessionReplaced && connectionStatus != "unauthorized") {
                        connectionStatus = "reconnecting"
                        errorMessage = if (english) "Connection interrupted. Reconnecting and restoring your match..." else "انقطع الاتصال. جارٍ إعادة الاتصال واستعادة المباراة..."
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
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    socket?.send(JSONObject().put("type", "away").toString())
                }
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
            // Leaving the screen or closing the app must not forfeit the match.
            // Only the explicit Resign action ends an active match; closing the screen preserves it.
            try {
                socket?.close(1000, "screen-detached")
            } catch (_: Exception) { }
            socket = null
            client.dispatcher.executorService.shutdown()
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

    LaunchedEffect(deadlineAt, currentMark, gameOver) {
        while (deadlineAt > 0L && !gameOver) {
            val remaining = ((deadlineAt - System.currentTimeMillis()) / 1000L).toInt() + 1
            secondsLeft = remaining.coerceIn(0, 25)
            if (remaining <= 0) break
            delay(250)
        }
    }

    if (session == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (english) "Sign in to play online." else "سجّل الدخول للعب أونلاين.", color = TextPrimary, fontSize = 18.sp)
            Button(onClick = onOpenAccount) { Text(if (english) "Open account" else "فتح الحساب") }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF08162D), Ink, Color(0xFF040A16)))).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(16.dp)),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    if (entryCoins == 0) {
                        if (english) "Online Gomoku" else "خمسة متتالية أونلاين"
                    } else {
                        if (english) "$entryCoins Coin match" else "مباراة دخولها $entryCoins Coins"
                    },
                    color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                )
                val status = when {
                    gameOver && isDraw -> if (english) "Draw" else "تعادل"
                    gameOver && winnerMark == myMark -> if (english) "You won!" else "فزت بالمباراة!"
                    gameOver -> if (english) "You lost" else "خسرت المباراة"
                    inMatch && currentMark == myMark -> if (english) "Your turn — $secondsLeft s" else "دورك — $secondsLeft ثانية"
                    inMatch -> if (english) "Opponent turn — $secondsLeft s" else "دور الخصم — $secondsLeft ثانية"
                    queueStatus -> if (english) "Searching for an opponent..." else "جارٍ البحث عن خصم..."
                    queueExpired -> if (english) "No opponent found within three minutes." else "لم نعثر على خصم خلال ثلاث دقائق."
                    connectionStatus == "connecting" -> if (english) "Connecting..." else "جارٍ الاتصال..."
                    connectionStatus == "unauthorized" -> if (english) "Session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجددًا."
                    connectionStatus == "failed" || connectionStatus == "reconnecting" -> if (english) "Reconnecting and restoring match..." else "جارٍ إعادة الاتصال واستعادة المباراة..."
                    connectionStatus == "replaced" -> if (english) "This account is active in another app session." else "الحساب يعمل الآن في جلسة تطبيق أخرى."
                    else -> if (english) "Starting matchmaking..." else "جارٍ بدء المطابقة..."
                }
                Text(status, color = if (gameOver && winnerMark == myMark) Emerald else GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (opponent.isNotBlank()) {
                    Text(
                        if (english) "Opponent: $opponent" else "الخصم: $opponent",
                        color = TextMuted,
                        fontSize = 11.sp,
                    )
                }
                if (entryCoins > 0 && inMatch) {
                    Text(
                        if (english) "Prize $prizeCoins Coins • Platform fee $feeCoins" else "الجائزة $prizeCoins Coins • رسم المنصة $feeCoins",
                        color = TextMuted,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("X  $xPlayer", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("O  $oPlayer", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        if (opponent.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayerAvatar(
                    userId = opponentId,
                    username = opponent,
                    avatarUpdatedAt = opponentAvatarUpdatedAt,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (english) "Opponent" else "الخصم", color = TextMuted, fontSize = 10.sp)
                    Text(opponent, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                TextButton(onClick = { showReportDialog = true }) {
                    Text(if (english) "Report player" else "إبلاغ عن اللاعب", color = AccentPink, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (reportMessage.isNotBlank()) {
            Text(reportMessage, color = AccentCyan, fontSize = 11.sp)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(ONLINE_BOARD_SIZE),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF0A102A))
                .border(2.dp, Brush.linearGradient(listOf(AccentBlue, AccentViolet, AccentPink)), RoundedCornerShape(9.dp))
                .padding(2.dp),
            userScrollEnabled = false,
        ) {
            items(ONLINE_BOARD_CELLS) { index ->
                val mark = board[index]
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .padding(0.6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if ((index / ONLINE_BOARD_SIZE + index % ONLINE_BOARD_SIZE) % 2 == 0) Color(0xFF17234A) else Color(0xFF202C59))
                        .clickable(enabled = inMatch && !gameOver && currentMark == myMark && mark.isBlank()) {
                            send("move", JSONObject().put("index", index))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (mark == "X" || mark == "O") {
                        Text(
                            mark,
                            color = if (mark == "X") AccentCyan else AccentPink,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        if (settlementMessage.isNotBlank()) {
            Text(settlementMessage, color = Emerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        if (errorMessage.isNotBlank()) {
            Text(errorMessage, color = Gold, fontSize = 12.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (queueStatus) {
                OutlinedButton(onClick = ::cancelSearch, modifier = Modifier.weight(1f)) {
                    Text(if (english) "Cancel search" else "إلغاء البحث", color = Gold)
                }
            } else if (inMatch && !gameOver) {
                OutlinedButton(onClick = { showResignDialog = true }, modifier = Modifier.weight(1f)) {
                    Text(if (english) "Resign" else "انسحاب", color = Color(0xFFFF9A8F))
                }
            } else if (queueExpired) {
                OutlinedButton(onClick = ::startSearch, modifier = Modifier.weight(1f)) {
                    Text(if (english) "Search again" else "إعادة البحث", color = AccentCyan)
                }
            }
            Button(
                onClick = onBack,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = PanelRaised),
            ) {
                Text(if (english) "Back" else "رجوع")
            }
        }
    }

    if (queueStatus) {
        MatchmakingOverlay(
            english = english,
            title = if (entryCoins > 0) {
                if (english) "$entryCoins Coins table · finding an opponent" else "طاولة $entryCoins Coins · البحث عن خصم"
            } else if (english) "Finding your XO opponent" else "نبحث عن خصم للعبة XO",
            subtitle = if (english) "Players are matched by game mode and the selected entry table." else "تتم مطابقة اللاعبين حسب نمط اللعبة وطاولة الدخول المختارة.",
            leftGlyph = if (myMark == "O") "O" else "X",
            rightGlyph = if (myMark == "O") "X" else "O",
            secondsRemaining = queueSecondsLeft,
            onCancel = ::cancelSearch,
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            containerColor = Panel,
            title = { Text(if (english) "Resign this match?" else "هل تريد الانسحاب من المباراة؟", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (english) "Once confirmed, the match ends immediately and your opponent is declared the winner. Coins results are settled by the server."
                    else "بعد التأكيد ستنتهي المباراة فوراً ويُعلن خصمك فائزاً، وتتم تسوية طاولة Coins من الخادم.",
                    color = TextMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = { send("resign"); showResignDialog = false }) {
                    Text(if (english) "Confirm resignation" else "تأكيد الانسحاب", color = Color(0xFFFF9A8F), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignDialog = false }) {
                    Text(if (english) "Continue playing" else "متابعة اللعب", color = TextMuted)
                }
            },
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { if (!reportBusy) showReportDialog = false },
            title = { Text(if (english) "Report player" else "الإبلاغ عن لاعب", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (english) "Choose the reason for reporting $opponent."
                        else "اختر سبب الإبلاغ عن $opponent.",
                        color = TextMuted,
                    )
                    TextButton(
                        onClick = { submitPlayerReport("inappropriate_name") },
                        enabled = !reportBusy,
                    ) {
                        Text(if (english) "Inappropriate username" else "اسم مستخدم غير لائق", color = AccentPink)
                    }
                    TextButton(
                        onClick = { submitPlayerReport("inappropriate_avatar") },
                        enabled = !reportBusy,
                    ) {
                        Text(if (english) "Inappropriate profile photo" else "صورة شخصية غير لائقة", color = AccentPink)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReportDialog = false }, enabled = !reportBusy) {
                    Text(if (english) "Cancel" else "إلغاء", color = TextMuted)
                }
            },
        )
    }
}

@Composable
private fun PlayerAvatar(
    userId: String,
    username: String,
    avatarUpdatedAt: String,
) {
    var avatar by remember(userId, username, avatarUpdatedAt) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(userId, username, avatarUpdatedAt) {
        avatar = null
        val version = Uri.encode(
            avatarUpdatedAt.ifBlank { System.currentTimeMillis().toString() },
        )
        var loaded: ImageBitmap? = null
        if (userId.isNotBlank() && userId != "null") {
            try {
                val bytes = ShamApi.getBytes("/api/users/${Uri.encode(userId)}/avatar?v=$version")
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null) {
                    loaded = bitmap.asImageBitmap()
                    Log.d("ShamPlayAvatar", "Loaded opponent avatar by ID; bytes=${bytes.size}")
                } else {
                    Log.e("ShamPlayAvatar", "Avatar response decode failed for user $userId")
                }
            } catch (error: Exception) {
                Log.w("ShamPlayAvatar", "Avatar lookup by ID failed: $userId", error)
            }
        }
        if (loaded == null && username.isNotBlank() && username != "null") {
            try {
                val bytes = ShamApi.getBytes("/api/players/${Uri.encode(username)}/avatar?v=$version")
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null) {
                    loaded = bitmap.asImageBitmap()
                    Log.d("ShamPlayAvatar", "Loaded opponent avatar by username; bytes=${bytes.size}")
                } else {
                    Log.e("ShamPlayAvatar", "Username avatar response decode failed for $username")
                }
            } catch (error: Exception) {
                Log.e("ShamPlayAvatar", "Avatar lookup by username failed: $username", error)
            }
        }
        if (loaded == null) {
            Log.w(
                "ShamPlayAvatar",
                "No opponent avatar loaded: userId='$userId', username='$username', version='$avatarUpdatedAt'",
            )
        }
        avatar = loaded
    }
    Box(
        modifier = Modifier.size(42.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(AccentBlue, AccentViolet, AccentPink))),
        contentAlignment = Alignment.Center,
    ) {
        if (avatar != null) {
            Image(
                bitmap = avatar!!,
                contentDescription = "Opponent avatar",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Text("?", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
}


private fun translateMatchError(code: String, english: Boolean): String {
    if (english) return when (code) {
        "unauthorized" -> "Your session expired. Sign in again."
        "already-in-match" -> "You are already in another match or queue."
        "invalid-match-table" -> "Invalid Coin table."
        "paid-matches-disabled" -> "Coin matches are currently unavailable."
        "match-balance-check-failed" -> "Not enough Coins for this table."
        "match-not-found-refunded" -> "No opponent was found in time. Your entry Coins were refunded."
        "insufficient-balance" -> "Insufficient balance."
        "not-your-turn" -> "It is not your turn."
        "cell-occupied" -> "This cell is already occupied."
        "computer-playing" -> "The computer is currently playing this turn."
        "settlement-pending" -> "The match ended; the server is confirming the settlement."
        else -> "Match error: $code"
    }
    return when (code) {
        "unauthorized" -> "انتهت الجلسة. سجّل الدخول مجددًا."
        "already-in-match" -> "أنت في مباراة أو قائمة انتظار أخرى بالفعل."
        "invalid-match-table" -> "طاولة Coins غير صالحة."
        "paid-matches-disabled" -> "مباريات Coins غير متاحة حاليًا."
        "match-balance-check-failed" -> "رصيد Coins غير كافٍ لهذه الطاولة."
        "match-not-found-refunded" -> "لم يتم العثور على خصم خلال المهلة. أُعيدت Coins الدخول إلى رصيدك."
        "insufficient-balance" -> "رصيدك غير كافٍ."
        "not-your-turn" -> "ليس دورك الآن."
        "cell-occupied" -> "هذه الخانة مشغولة."
        "computer-playing" -> "الكمبيوتر يلعب هذه الحركة حاليًا."
        "settlement-pending" -> "انتهت المباراة والخادم يؤكد التسوية."
        else -> "خطأ في المباراة: $code"
    }
}
