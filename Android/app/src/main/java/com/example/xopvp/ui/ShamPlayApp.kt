package com.example.xopvp.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.legacy.LegacyTarget
import com.example.xopvp.ui.legacy.LegacyWebView
import com.example.xopvp.ui.games.xo.GomokuScreen
import com.example.xopvp.ui.screens.GameHubScreen
import com.example.xopvp.ui.screens.GamesScreen
import com.example.xopvp.ui.screens.HomeScreen
import com.example.xopvp.ui.screens.AccountScreen
import com.example.xopvp.ui.screens.WalletScreen
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary

private enum class AppRoute {
    HOME, GAMES, WALLET, PROFILE, XO_HUB, XO_LOCAL, XO_ONLINE, XO_PAID
}

private val AppRoute.isMainTab: Boolean
    get() = this == AppRoute.HOME ||
        this == AppRoute.GAMES ||
        this == AppRoute.WALLET ||
        this == AppRoute.PROFILE

@Composable
fun ShamPlayApp() {
    var route by rememberSaveable { mutableStateOf(AppRoute.HOME) }

    BackHandler(enabled = !route.isMainTab) {
        route = if (route == AppRoute.XO_LOCAL || route == AppRoute.XO_ONLINE || route == AppRoute.XO_PAID) {
            AppRoute.XO_HUB
        } else {
            AppRoute.GAMES
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Ink,
        topBar = {
            AppTopBar(
                route = route,
                onBack = {
                    route = if (route == AppRoute.XO_LOCAL || route == AppRoute.XO_ONLINE || route == AppRoute.XO_PAID) {
                        AppRoute.XO_HUB
                    } else {
                        AppRoute.GAMES
                    }
                },
                onWallet = { route = AppRoute.WALLET },
                onProfile = { route = AppRoute.PROFILE },
            )
        },
        bottomBar = {
            if (route.isMainTab) {
                MainBottomBar(route = route, onSelect = { route = it })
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
                    onOpenGames = { route = AppRoute.GAMES },
                    onOpenWallet = { route = AppRoute.WALLET },
                )
                AppRoute.GAMES -> GamesScreen(onOpenXo = { route = AppRoute.XO_HUB })
                AppRoute.WALLET -> WalletScreen(onOpenAccount = { route = AppRoute.PROFILE })
                AppRoute.PROFILE -> AccountScreen()
                AppRoute.XO_HUB -> GameHubScreen(
                    onPlayLocal = { route = AppRoute.XO_LOCAL },
                    onPlayOnline = { route = AppRoute.XO_ONLINE },
                    onPlayPaid = { route = AppRoute.XO_PAID },
                )
                AppRoute.XO_LOCAL -> GomokuScreen(onBack = { route = AppRoute.XO_HUB })
                AppRoute.XO_ONLINE -> LegacyWebView(LegacyTarget.ONLINE_GAME)
                AppRoute.XO_PAID -> LegacyWebView(LegacyTarget.PAID_TABLES)
            }
        }
    }
}

@Composable
private fun AppTopBar(
    route: AppRoute,
    onBack: () -> Unit,
    onWallet: () -> Unit,
    onProfile: () -> Unit,
) {
    Surface(color = Ink) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    IconButton(onClick = onWallet) {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = "المحفظة", tint = Gold)
                    }
                    IconButton(onClick = onProfile) {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = "حسابي", tint = TextPrimary)
                    }
                }
            } else {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "رجوع", tint = Gold)
                    }
                    androidx.compose.foundation.layout.Column {
                        Text(route.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("SHAM PLAY", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
                Surface(shape = CircleShape, color = Panel) {
                    Text("XO", color = Gold, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}

private val AppRoute.title: String
    get() = when (this) {
        AppRoute.HOME -> "الرئيسية"
        AppRoute.GAMES -> "مركز الألعاب"
        AppRoute.WALLET -> "المحفظة"
        AppRoute.PROFILE -> "حسابي"
        AppRoute.XO_HUB -> "خمسة متتالية"
        AppRoute.XO_LOCAL -> "اللعب المجاني"
        AppRoute.XO_ONLINE -> "اللعب أونلاين"
        AppRoute.XO_PAID -> "مباريات Coins"
    }

@Composable
private fun MainBottomBar(
    route: AppRoute,
    onSelect: (AppRoute) -> Unit,
) {
    Surface(color = Panel) {
        NavigationBar(
            containerColor = Panel,
            modifier = Modifier.navigationBarsPadding(),
        ) {
            val items = listOf(
                Triple(AppRoute.HOME, "الرئيسية", Icons.Outlined.Home),
                Triple(AppRoute.GAMES, "الألعاب", Icons.Outlined.SportsEsports),
                Triple(AppRoute.WALLET, "المحفظة", Icons.Outlined.AccountBalanceWallet),
                Triple(AppRoute.PROFILE, "حسابي", Icons.Outlined.PersonOutline),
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
