package com.example.xopvp.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.R
import com.example.xopvp.data.remote.ShamApi
import com.example.xopvp.data.remote.ShamApiException
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.domain.games.hasEnoughCoins
import com.example.xopvp.service.MatchNotifications
import com.example.xopvp.ui.games.chess.ChessHubScreen
import com.example.xopvp.ui.games.chess.ChessLocalScreen
import com.example.xopvp.ui.games.chess.ChessOnlineScreen
import com.example.xopvp.ui.games.xo.GomokuScreen
import com.example.xopvp.ui.games.xo.OnlineMatchScreen
import com.example.xopvp.ui.games.trix.TrixHubScreen
import com.example.xopvp.ui.games.trix.TrixLocalScreen
import com.example.xopvp.ui.games.trix.TrixPaidTableSetup
import com.example.xopvp.ui.games.trix.TrixOnlineScreen
import com.example.xopvp.ui.games.xo.PaidMatchSetup
import com.example.xopvp.ui.screens.AccountScreen
import com.example.xopvp.ui.screens.GameHubScreen
import com.example.xopvp.ui.screens.GamesScreen
import com.example.xopvp.ui.screens.HomeScreen
import com.example.xopvp.ui.screens.WalletScreen
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private enum class AppRoute {
    HOME, GAMES, WALLET, PROFILE,
    CHESS, CHESS_LOCAL, CHESS_COMPUTER, CHESS_ONLINE, CHESS_PAID_SETUP, CHESS_PAID_MATCH,
    XO_HUB, XO_LOCAL, XO_ONLINE, XO_PAID_SETUP, XO_PAID_MATCH,
    TRIX_HUB, TRIX_LOCAL, TRIX_ONLINE, TRIX_PAID_SETUP, TRIX_PAID_MATCH,
}

private val AppRoute.isMainTab: Boolean
    get() = this == AppRoute.HOME ||
        this == AppRoute.GAMES ||
        this == AppRoute.WALLET ||
        this == AppRoute.PROFILE

@Composable
fun ShamPlayApp() {
    val context = LocalContext.current
    val languagePrefs = context.getSharedPreferences("sham_play_preferences", android.content.Context.MODE_PRIVATE)
    val sessionStore = androidx.compose.runtime.remember { SessionStore(context.applicationContext) }
    var activeSessionToken by rememberSaveable { mutableStateOf(sessionStore.load()?.token.orEmpty()) }
    var english by rememberSaveable { mutableStateOf(languagePrefs.getBoolean("english", false)) }
    var route by rememberSaveable {
        mutableStateOf(if (activeSessionToken.isBlank()) AppRoute.PROFILE else AppRoute.HOME)
    }
    var selectedEntryCoins by rememberSaveable { mutableIntStateOf(2) }
    var selectedEntryGame by rememberSaveable { mutableStateOf("gomoku") }
    var entryCheckInProgress by rememberSaveable { mutableStateOf(false) }
    var entryGateDialog by rememberSaveable { mutableStateOf("") }
    var requiredEntryCoins by rememberSaveable { mutableIntStateOf(0) }
    var entryBalanceCoins by rememberSaveable { mutableStateOf("0") }
    var entryCheckError by rememberSaveable { mutableStateOf("") }
    val resumeScope = androidx.compose.runtime.rememberCoroutineScope()
    val resumeClient = androidx.compose.runtime.remember {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }
    val openSupport: () -> Unit = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Nmr14725")))
        } catch (_: Exception) {
            // The support shortcut remains optional when no browser is available.
        }
    }

    // Do not open the paid match screen until the current wallet balance has
    // been fetched and confirmed to cover this table's entry fee.
    fun checkPaidEntry(entryCoins: Int, chess: Boolean = false, trix: Boolean = false) {
        if (entryCheckInProgress) return
        val token = activeSessionToken
        if (token.isBlank()) {
            route = AppRoute.PROFILE
            return
        }
        entryCheckInProgress = true
        entryGateDialog = ""
        resumeScope.launch {
            try {
                val response = ShamApi.get("/api/wallet", token)
                val wallet = response.optJSONObject("wallet")
                    ?: throw IllegalStateException("wallet-data-unavailable")
                val balanceText = wallet.optString("balanceCoins", "")
                val enoughCoins = hasEnoughCoins(balanceText, entryCoins)
                if (activeSessionToken != token) return@launch

                entryBalanceCoins = balanceText
                if (!enoughCoins) {
                    requiredEntryCoins = entryCoins
                    entryGateDialog = "insufficient"
                } else {
                    selectedEntryCoins = entryCoins
                    selectedEntryGame = when { trix -> "trix"; chess -> "chess"; else -> "gomoku" }
                    route = when { trix -> AppRoute.TRIX_PAID_MATCH; chess -> AppRoute.CHESS_PAID_MATCH; else -> AppRoute.XO_PAID_MATCH }
                }
            } catch (error: Exception) {
                if (activeSessionToken == token) {
                    entryCheckError = when {
                        error is ShamApiException && error.code == "unauthorized" ->
                            if (english) "Your session expired. Sign in again." else "انتهت الجلسة. سجّل الدخول مجدداً."
                        else ->
                            if (english) "We couldn't verify your balance. No match search was started. Please try again."
                            else "تعذر التحقق من رصيدك. لم يبدأ البحث عن مباراة. حاول مرة أخرى."
                    }
                    entryGateDialog = "error"
                }
            } finally {
                entryCheckInProgress = false
            }
        }
    }

    // A user without a saved session always starts at the sign-in/create-account screen.
    // The lobby attaches a valid signed-in user to an unfinished match on authentication.
    androidx.compose.runtime.LaunchedEffect(activeSessionToken) {
        if (activeSessionToken.isBlank()) {
            route = AppRoute.PROFILE
            return@LaunchedEffect
        }

        val tokenAtStart = activeSessionToken
        val resolved = CompletableDeferred<Unit>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "auth").put("token", tokenAtStart).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (event.optString("type")) {
                    "authenticated" -> {
                        if (!event.optBoolean("resumed", false)) resolved.complete(Unit)
                    }
                    "queue" -> {
                        if (event.optString("status") == "waiting") {
                            val entry = event.optInt("entryCoins", 0).coerceAtLeast(0)
                            
                            resumeScope.launch(Dispatchers.Main.immediate) {
                                if (activeSessionToken == tokenAtStart) {
                                    selectedEntryCoins = entry
                                    selectedEntryGame = if (event.optString("gameType") == "chess") "chess" else "gomoku"
                                    route = when {
                                        selectedEntryGame == "chess" && entry > 0 -> AppRoute.CHESS_PAID_MATCH
                                        selectedEntryGame == "chess" -> AppRoute.CHESS_ONLINE
                                        entry > 0 -> AppRoute.XO_PAID_MATCH
                                        else -> AppRoute.XO_ONLINE
                                    }
                                }
                            }
                            resolved.complete(Unit)
                        }
                    }
                    "match_found" -> {
                        val entry = event.optInt("entryCoins", 0).coerceAtLeast(0)
                        val opponent = event.optString("opponent")
                        
                        val resumed = event.optBoolean("resumed", false)
                        resumeScope.launch(Dispatchers.Main.immediate) {
                            if (activeSessionToken == tokenAtStart) {
                                selectedEntryGame = if (event.optString("gameType") == "chess") "chess" else "gomoku"
                                if (entry > 0) selectedEntryCoins = entry
                                route = when {
                                    selectedEntryGame == "chess" && entry > 0 -> AppRoute.CHESS_PAID_MATCH
                                    selectedEntryGame == "chess" -> AppRoute.CHESS_ONLINE
                                    entry > 0 -> AppRoute.XO_PAID_MATCH
                                    else -> AppRoute.XO_ONLINE
                                }
                                if (!resumed) {
                                    MatchNotifications.showGameStarted(context, opponent, english)
                                }
                            }
                        }
                        resolved.complete(Unit)
                    }
                    "error" -> {
                        if (event.optString("code") == "unauthorized" && activeSessionToken == tokenAtStart) {
                            resumeScope.launch(Dispatchers.Main.immediate) {
                                sessionStore.clear()
                                activeSessionToken = ""
                                route = AppRoute.PROFILE
                            }
                        }
                        resolved.complete(Unit)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                resolved.complete(Unit)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                resolved.complete(Unit)
            }
        }
        val probe = resumeClient.newWebSocket(
            Request.Builder().url("wss://sham-play-api.odayveo1.workers.dev/api/game/ws").build(),
            listener,
        )
        try {
            withTimeoutOrNull(12_000) { resolved.await() }
        } finally {
            probe.close(1000, "resume-check-complete")
        }

        val trixResolved = CompletableDeferred<Unit>()
        val trixListener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "auth").put("token", tokenAtStart).put("gameType", "trix").toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (event.optString("type")) {
                    "authenticated" -> if (!event.optBoolean("resumed", false)) trixResolved.complete(Unit)
                    "match_found" -> {
                        val entry = event.optInt("entryCoins", 0).coerceAtLeast(0)
                        val resumed = event.optBoolean("resumed", false)
                        resumeScope.launch(Dispatchers.Main.immediate) {
                            if (activeSessionToken == tokenAtStart) {
                                selectedEntryGame = "trix"
                                if (entry > 0) selectedEntryCoins = entry
                                route = if (entry > 0) AppRoute.TRIX_PAID_MATCH else AppRoute.TRIX_ONLINE
                                if (!resumed) MatchNotifications.showGameStarted(context, "Trix table", english)
                            }
                        }
                        trixResolved.complete(Unit)
                    }
                    "error" -> {
                        if (event.optString("code") == "unauthorized" && activeSessionToken == tokenAtStart) {
                            resumeScope.launch(Dispatchers.Main.immediate) {
                                sessionStore.clear()
                                activeSessionToken = ""
                                route = AppRoute.PROFILE
                            }
                        }
                        trixResolved.complete(Unit)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                trixResolved.complete(Unit)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                trixResolved.complete(Unit)
            }
        }
        val trixProbe = resumeClient.newWebSocket(
            Request.Builder().url("wss://sham-play-api.odayveo1.workers.dev/api/trix/ws").build(),
            trixListener,
        )
        try {
            withTimeoutOrNull(12_000) { trixResolved.await() }
        } finally {
            trixProbe.close(1000, "trix-resume-check-complete")
        }

    }

    androidx.compose.runtime.DisposableEffect(resumeClient) {
        onDispose {
            resumeClient.dispatcher.executorService.shutdown()
            resumeClient.connectionPool.evictAll()
        }
    }

    fun backFromGame() {
        route = when (route) {
            AppRoute.CHESS -> AppRoute.GAMES
            AppRoute.CHESS_LOCAL, AppRoute.CHESS_COMPUTER, AppRoute.CHESS_ONLINE,
            AppRoute.CHESS_PAID_SETUP, AppRoute.CHESS_PAID_MATCH -> AppRoute.CHESS
            AppRoute.XO_LOCAL, AppRoute.XO_ONLINE, AppRoute.XO_PAID_MATCH -> AppRoute.XO_HUB
            AppRoute.XO_PAID_SETUP -> AppRoute.XO_HUB
            AppRoute.TRIX_LOCAL, AppRoute.TRIX_ONLINE, AppRoute.TRIX_PAID_SETUP, AppRoute.TRIX_PAID_MATCH -> AppRoute.TRIX_HUB
            AppRoute.TRIX_HUB -> AppRoute.GAMES
            else -> AppRoute.GAMES
        }
    }

    BackHandler(enabled = activeSessionToken.isNotBlank() && !route.isMainTab) { backFromGame() }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (english) LayoutDirection.Ltr else LayoutDirection.Rtl,
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Ink,
            topBar = {
                AppTopBar(
                    route = route,
                    english = english,
                    authenticated = activeSessionToken.isNotBlank(),
                    onBack = ::backFromGame,
                    onOpenSupport = openSupport,
                    onToggleLanguage = {
                        english = !english
                        languagePrefs.edit().putBoolean("english", english).apply()
                    },
                )
            },
            bottomBar = {
                if (activeSessionToken.isNotBlank() && route.isMainTab) {
                    MainBottomBar(route = route, english = english, onSelect = { route = it })
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                when (route) {
                    AppRoute.HOME -> HomeScreen(
                        english = english,
                        onOpenGames = { route = AppRoute.GAMES },
                        onOpenWallet = { route = AppRoute.WALLET },
                        onOpenSupport = openSupport,
                    )
                    AppRoute.GAMES -> GamesScreen(
                        english = english,
                        onOpenXo = { route = AppRoute.XO_HUB },
                        onOpenChess = { route = AppRoute.CHESS },
                        onOpenTrix = { route = AppRoute.TRIX_HUB },
                    )
                    AppRoute.WALLET -> WalletScreen(english = english, onOpenAccount = { route = AppRoute.PROFILE })
                    AppRoute.PROFILE -> AccountScreen(
                        english = english,
                        onSessionChanged = { user ->
                            activeSessionToken = user?.token.orEmpty()
                            route = if (user == null) AppRoute.PROFILE else AppRoute.HOME
                        },
                        onOpenSupport = openSupport,
                    )
                    AppRoute.CHESS -> ChessHubScreen(
                        english = english,
                        onBack = { route = AppRoute.GAMES },
                        onLocalPlayers = { route = AppRoute.CHESS_LOCAL },
                        onComputer = { route = AppRoute.CHESS_COMPUTER },
                        onOnlineFree = { route = AppRoute.CHESS_ONLINE },
                        onOnlinePaid = { route = AppRoute.CHESS_PAID_SETUP },
                    )
                    AppRoute.CHESS_LOCAL -> ChessLocalScreen(
                        onBack = { route = AppRoute.CHESS }, english = english, againstComputer = false,
                    )
                    AppRoute.CHESS_COMPUTER -> ChessLocalScreen(
                        onBack = { route = AppRoute.CHESS }, english = english, againstComputer = true,
                    )
                    AppRoute.CHESS_ONLINE -> ChessOnlineScreen(
                        entryCoins = 0, english = english,
                        onBack = { route = AppRoute.CHESS },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                    AppRoute.CHESS_PAID_SETUP -> PaidMatchSetup(
                        english = english,
                        onBack = { route = AppRoute.CHESS },
                        checkingBalance = entryCheckInProgress,
                        onChoose = { checkPaidEntry(it, chess = true) },
                        gameTitleArabic = "الشطرنج",
                        gameTitleEnglish = "Chess",
                    )
                    AppRoute.CHESS_PAID_MATCH -> ChessOnlineScreen(
                        entryCoins = selectedEntryCoins, english = english,
                        onBack = { route = AppRoute.CHESS },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                    AppRoute.TRIX_HUB -> TrixHubScreen(
                        english = english,
                        onBack = { route = AppRoute.GAMES },
                        onPractice = { route = AppRoute.TRIX_LOCAL },
                        onOnline = { route = AppRoute.TRIX_ONLINE },
                        onPaid = { route = AppRoute.TRIX_PAID_SETUP },
                    )
                    AppRoute.TRIX_LOCAL -> TrixLocalScreen(
                        english = english,
                        onBack = { route = AppRoute.TRIX_HUB },
                    )
                    AppRoute.TRIX_PAID_SETUP -> TrixPaidTableSetup(
                        english = english,
                        checkingBalance = entryCheckInProgress,
                        onBack = { route = AppRoute.TRIX_HUB },
                        onChoose = { checkPaidEntry(it, trix = true) },
                    )
                    AppRoute.TRIX_ONLINE -> TrixOnlineScreen(
                        entryCoins = 0,
                        english = english,
                        onBack = { route = AppRoute.TRIX_HUB },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                    AppRoute.TRIX_PAID_MATCH -> TrixOnlineScreen(
                        entryCoins = selectedEntryCoins,
                        english = english,
                        onBack = { route = AppRoute.TRIX_HUB },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                    AppRoute.XO_HUB -> GameHubScreen(
                        english = english,
                        onPlayLocal = { route = AppRoute.XO_LOCAL },
                        onPlayOnline = { route = AppRoute.XO_ONLINE },
                        onPlayPaid = { route = AppRoute.XO_PAID_SETUP },
                    )
                    AppRoute.XO_LOCAL -> GomokuScreen(onBack = { route = AppRoute.XO_HUB }, english = english)
                    AppRoute.XO_ONLINE -> OnlineMatchScreen(
                        entryCoins = 0,
                        english = english,
                        onBack = { route = AppRoute.XO_HUB },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                    AppRoute.XO_PAID_SETUP -> PaidMatchSetup(
                        english = english,
                        onBack = { route = AppRoute.XO_HUB },
                        checkingBalance = entryCheckInProgress,
                        onChoose = { checkPaidEntry(it) },
                    )
                    AppRoute.XO_PAID_MATCH -> OnlineMatchScreen(
                        entryCoins = selectedEntryCoins,
                        english = english,
                        onBack = { route = AppRoute.XO_PAID_SETUP },
                        onOpenAccount = { route = AppRoute.PROFILE },
                    )
                }
            }
        }
        if (entryGateDialog.isNotBlank()) {
            CompositionLocalProvider(LocalLayoutDirection provides if (english) LayoutDirection.Ltr else LayoutDirection.Rtl) {
            AlertDialog(
                onDismissRequest = { entryGateDialog = "" },
                title = {
                    Text(
                        when (entryGateDialog) {
                            "insufficient" -> if (english) "Insufficient balance" else "رصيد غير كافٍ"
                            else -> if (english) "Could not verify balance" else "تعذر التحقق من الرصيد"
                        },
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        when (entryGateDialog) {
                            "insufficient" -> if (english) {
                                "This table requires $requiredEntryCoins Coins. Your current balance is $entryBalanceCoins Coins. Please add Coins before entering."
                            } else {
                                "هذه الطاولة تتطلب $requiredEntryCoins Coins، ورصيدك الحالي $entryBalanceCoins Coins. اشحن المحفظة أولاً قبل الدخول."
                            }
                            else -> entryCheckError
                        },
                        color = TextMuted,
                        textAlign = TextAlign.Start,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val needsTopUp = entryGateDialog == "insufficient"
                            entryGateDialog = ""
                            if (needsTopUp) route = AppRoute.WALLET
                        },
                    ) {
                        Text(
                            if (entryGateDialog == "insufficient") {
                                if (english) "Top up wallet" else "شحن الرصيد"
                            } else {
                                if (english) "OK" else "حسناً"
                            },
                            color = Gold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                dismissButton = {
                    if (entryGateDialog == "insufficient") {
                        TextButton(onClick = { entryGateDialog = "" }) {
                            Text(if (english) "Cancel" else "إلغاء", color = TextMuted)
                        }
                    }
                },
                containerColor = Panel,
            )
            }
        }
    }
}

@Composable
private fun AppTopBar(
    route: AppRoute,
    english: Boolean,
    authenticated: Boolean,
    onBack: () -> Unit,
    onOpenSupport: () -> Unit,
    onToggleLanguage: () -> Unit,
) {
    Surface(color = Panel, shadowElevation = 8.dp) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF111C3B), Panel, Color(0xFF211B48)))).statusBarsPadding().padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (route.isMainTab || !authenticated) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.sham_play_emblem),
                        contentDescription = "Sham Play",
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
                    )
                    androidx.compose.foundation.layout.Column(modifier = Modifier.padding(start = 9.dp)) {
                        Text("SHAM PLAY", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp, letterSpacing = 1.1.sp)
                        Text("PLAY • COMPETE • ENJOY", color = TextMuted, fontSize = 8.sp, letterSpacing = 0.8.sp)
                    }
                }
            } else {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = if (english) "Back" else "رجوع", tint = Gold)
                    }
                    Image(
                        painter = painterResource(R.drawable.sham_play_emblem),
                        contentDescription = null,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Text(
                        route.title(english),
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onToggleLanguage) {
                    Text(if (english) "عربي" else "EN", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                IconButton(onClick = onOpenSupport) {
                    Icon(
                        Icons.Outlined.HelpOutline,
                        contentDescription = if (english) "Contact support" else "تواصل مع الدعم",
                        tint = AccentViolet,
                    )
                }
            }
        }
    }
}

private fun AppRoute.title(english: Boolean): String = when (this) {
    AppRoute.HOME -> if (english) "Home" else "الرئيسية"
    AppRoute.GAMES -> if (english) "Games" else "مركز الألعاب"
    AppRoute.WALLET -> if (english) "Wallet" else "المحفظة"
    AppRoute.PROFILE -> if (english) "Account" else "حسابي"
    AppRoute.CHESS -> if (english) "Chess" else "الشطرنج"
    AppRoute.CHESS_LOCAL -> if (english) "Local chess" else "شطرنج محلي"
    AppRoute.CHESS_COMPUTER -> if (english) "Chess vs computer" else "الشطرنج ضد الكمبيوتر"
    AppRoute.CHESS_ONLINE -> if (english) "Online chess" else "الشطرنج أونلاين"
    AppRoute.CHESS_PAID_SETUP, AppRoute.CHESS_PAID_MATCH -> if (english) "Chess Coins tables" else "طاولات الشطرنج Coins"
    AppRoute.XO_HUB -> if (english) "Five in a Row" else "خمسة متتالية"
    AppRoute.XO_LOCAL -> if (english) "Play vs computer" else "اللعب المجاني"
    AppRoute.XO_ONLINE -> if (english) "Online match" else "اللعب أونلاين"
    AppRoute.XO_PAID_SETUP, AppRoute.XO_PAID_MATCH -> if (english) "Coin matches" else "مباريات Coins"
    AppRoute.TRIX_HUB, AppRoute.TRIX_LOCAL -> if (english) "Trix" else "تركس"
    AppRoute.TRIX_ONLINE -> if (english) "Online Trix" else "تركس أونلاين"
    AppRoute.TRIX_PAID_SETUP, AppRoute.TRIX_PAID_MATCH -> if (english) "Trix Coins tables" else "طاولات تركس Coins"
}

@Composable
private fun MainBottomBar(
    route: AppRoute,
    english: Boolean,
    onSelect: (AppRoute) -> Unit,
) {
    Surface(color = Panel) {
        NavigationBar(
            containerColor = Panel,
            modifier = Modifier.navigationBarsPadding(),
            tonalElevation = 8.dp,
        ) {
            val items = listOf(
                Triple(AppRoute.HOME, if (english) "Home" else "الرئيسية", Icons.Outlined.Home),
                Triple(AppRoute.GAMES, if (english) "Games" else "الألعاب", Icons.Outlined.SportsEsports),
                Triple(AppRoute.WALLET, if (english) "Wallet" else "المحفظة", Icons.Outlined.AccountBalanceWallet),
                Triple(AppRoute.PROFILE, if (english) "Account" else "حسابي", Icons.Outlined.PersonOutline),
            )
            items.forEach { (itemRoute, label, icon) ->
                NavigationBarItem(
                    selected = route == itemRoute,
                    onClick = { onSelect(itemRoute) },
                    icon = { Icon(icon, contentDescription = label) },
                    label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        indicatorColor = AccentViolet.copy(alpha = 0.24f),
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                    ),
                )
            }
        }
    }
}
