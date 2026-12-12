package com.example.xopvp.ui

import androidx.activity.compose.BackHandler
import com.example.xopvp.data.session.SessionStore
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SportsEsports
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.games.xo.GomokuScreen
import com.example.xopvp.ui.games.xo.OnlineMatchScreen
import com.example.xopvp.ui.games.xo.PaidMatchSetup
import com.example.xopvp.ui.screens.AccountScreen
import com.example.xopvp.ui.screens.GameHubScreen
import com.example.xopvp.ui.screens.GamesScreen
import com.example.xopvp.ui.screens.HomeScreen
import com.example.xopvp.ui.screens.WalletScreen
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

private enum class AppRoute {
    HOME, GAMES, WALLET, PROFILE, XO_HUB, XO_LOCAL, XO_ONLINE, XO_PAID_SETUP, XO_PAID_MATCH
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
    var route by rememberSaveable { mutableStateOf(AppRoute.HOME) }
    var selectedEntryCoins by rememberSaveable { mutableIntStateOf(2) }
    val resumeScope = androidx.compose.runtime.rememberCoroutineScope()
    val resumeClient = androidx.compose.runtime.remember {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    // Authenticate once on launch (and after sign-in). The lobby reattaches an
    // account to its unfinished room; use that response to reopen the right table.
    androidx.compose.runtime.LaunchedEffect(activeSessionToken) {
        if (activeSessionToken.isBlank()) return@LaunchedEffect
        val resolved = CompletableDeferred<Unit>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "auth").put("token", activeSessionToken).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (event.optString("type")) {
                    "authenticated" -> {
                        if (!event.optBoolean("resumed", false)) resolved.complete(Unit)
                    }
                    "match_found" -> {
                        if (event.optBoolean("resumed", false)) {
                            val entry = event.optInt("entryCoins", 0).coerceAtLeast(0)
                            resumeScope.launch(Dispatchers.Main.immediate) {
                                if (entry > 0) {
                                    selectedEntryCoins = entry
                                    route = AppRoute.XO_PAID_MATCH
                                } else {
                                    route = AppRoute.XO_ONLINE
                                }
                            }
                            resolved.complete(Unit)
                        }
                    }
                    "error" -> resolved.complete(Unit)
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
    }

    androidx.compose.runtime.DisposableEffect(resumeClient) {
        onDispose {
            resumeClient.dispatcher.executorService.shutdown()
            resumeClient.connectionPool.evictAll()
        }
    }

    fun backFromGame() {
        route = when (route) {
            AppRoute.XO_LOCAL, AppRoute.XO_ONLINE, AppRoute.XO_PAID_MATCH -> AppRoute.XO_HUB
            AppRoute.XO_PAID_SETUP -> AppRoute.XO_HUB
            else -> AppRoute.GAMES
        }
    }

    BackHandler(enabled = !route.isMainTab) { backFromGame() }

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
                    onBack = ::backFromGame,
                    onWallet = { route = AppRoute.WALLET },
                    onProfile = { route = AppRoute.PROFILE },
                    onToggleLanguage = {
                        english = !english
                        languagePrefs.edit().putBoolean("english", english).apply()
                    },
                )
            },
            bottomBar = {
                if (route.isMainTab) {
                    MainBottomBar(route = route, english = english, onSelect = { route = it })
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                when (route) {
                    AppRoute.HOME -> HomeScreen(
                        english = english,
                        onOpenGames = { route = AppRoute.GAMES },
                        onOpenWallet = { route = AppRoute.WALLET },
                    )
                    AppRoute.GAMES -> GamesScreen(english = english, onOpenXo = { route = AppRoute.XO_HUB })
                    AppRoute.WALLET -> WalletScreen(english = english, onOpenAccount = { route = AppRoute.PROFILE })
                    AppRoute.PROFILE -> AccountScreen(english = english, onSessionChanged = { activeSessionToken = it?.token.orEmpty() })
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
                        onChoose = {
                            selectedEntryCoins = it
                            route = AppRoute.XO_PAID_MATCH
                        },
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
    }
}

@Composable
private fun AppTopBar(
    route: AppRoute,
    english: Boolean,
    onBack: () -> Unit,
    onWallet: () -> Unit,
    onProfile: () -> Unit,
    onToggleLanguage: () -> Unit,
) {
    Surface(color = Ink) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (route.isMainTab) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = Panel,
                        modifier = Modifier.clip(RoundedCornerShape(13.dp)),
                    ) {
                        Text(
                            "SP",
                            color = Gold,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        )
                    }
                    androidx.compose.foundation.layout.Column(modifier = Modifier.padding(start = 9.dp)) {
                        Text("SHAM PLAY", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.2.sp)
                        Text("GAMES • COMPETE • WIN", color = TextMuted, fontSize = 8.sp, letterSpacing = 1.sp)
                    }
                }
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onToggleLanguage) {
                        Text(if (english) "عربي" else "EN", color = Gold, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onWallet) {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = if (english) "Wallet" else "المحفظة", tint = Gold)
                    }
                    IconButton(onClick = onProfile) {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = if (english) "Account" else "حسابي", tint = TextPrimary)
                    }
                }
            } else {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = if (english) "Back" else "رجوع", tint = Gold)
                    }
                    androidx.compose.foundation.layout.Column {
                        Text(route.title(english), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("SHAM PLAY", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onToggleLanguage) {
                        Text(if (english) "عربي" else "EN", color = Gold, fontWeight = FontWeight.Bold)
                    }
                    Surface(shape = CircleShape, color = Panel) {
                        Text("XO", color = Gold, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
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
    AppRoute.XO_HUB -> if (english) "Five in a Row" else "خمسة متتالية"
    AppRoute.XO_LOCAL -> if (english) "Play vs computer" else "اللعب المجاني"
    AppRoute.XO_ONLINE -> if (english) "Online match" else "اللعب أونلاين"
    AppRoute.XO_PAID_SETUP, AppRoute.XO_PAID_MATCH -> if (english) "Coin matches" else "مباريات Coins"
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
                        selectedIconColor = Gold,
                        selectedTextColor = Gold,
                        indicatorColor = Gold.copy(alpha = 0.13f),
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                    ),
                )
            }
        }
    }
}
