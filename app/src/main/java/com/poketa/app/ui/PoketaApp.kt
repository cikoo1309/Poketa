package com.poketa.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.poketa.app.ui.components.GlassSurface
import com.poketa.app.ui.components.LocalAppSnackbarHostState
import com.poketa.app.ui.components.PoketaAtmosphereBackground
import com.poketa.app.ui.components.PoketaSnackbarHost
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.screens.AssistantScreen
import com.poketa.app.ui.screens.BackupScreen
import com.poketa.app.ui.screens.CategoriesScreen
import com.poketa.app.ui.screens.DashboardScreen
import com.poketa.app.ui.screens.InsightsScreen
import com.poketa.app.ui.screens.MemoryScreen
import com.poketa.app.ui.screens.ModelsScreen
import com.poketa.app.ui.screens.OnboardingScreen
import com.poketa.app.ui.screens.PlanScreen
import com.poketa.app.ui.screens.SettingsScreen
import com.poketa.app.ui.screens.TransactionsScreen
import com.poketa.app.ui.theme.LocalHazeState
import com.poketa.app.ui.theme.PoketaMotion
import com.poketa.app.ui.theme.PoketaSpacing
import com.poketa.app.ui.theme.PoketaTheme
import com.poketa.app.ui.theme.poketaPressScale
import com.poketa.app.ui.theme.rememberMotionEnabled
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem("home", "Beranda", Icons.Rounded.Home),
    BottomItem("transactions", "Transaksi", Icons.AutoMirrored.Rounded.ReceiptLong),
    BottomItem("assistant", "Asisten", Icons.Rounded.AutoAwesome),
    BottomItem("plan/0", "Rencana", Icons.Rounded.TrackChanges),
    BottomItem("settings", "Pengaturan", Icons.Rounded.Settings)
)

private fun isBottomRoute(route: String?): Boolean =
    route == "home" || route == "transactions" || route == "assistant" || route == "settings" || route == "plan/{tab}"

private fun isItemSelected(item: BottomItem, route: String?): Boolean = when {
    item.route == "plan/0" -> route == "plan/{tab}"
    else -> route == item.route
}

@Composable
fun PoketaApp(
    vm: PoketaViewModel,
    startOnboarding: Boolean,
    openInsightId: Long? = null,
    onInsightConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberHazeState()
    val motionEnabled = rememberMotionEnabled(pauseWhenAiBusy = true)
    val message = vm.message.collectAsState().value

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val useRail = screenWidthDp >= 600

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = text,
            withDismissAction = true,
            duration = SnackbarDuration.Short
        )
        vm.clearMessage()
    }

    LaunchedEffect(openInsightId) {
        val id = openInsightId ?: return@LaunchedEffect
        navController.navigate("insights") { launchSingleTop = true }
        onInsightConsumed()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showNav = isBottomRoute(route)

    val snackbarFabClearance = when {
        !showNav -> if (route == "categories") 84.dp else 16.dp
        useRail -> if (route == "transactions" || route == "plan/{tab}") 84.dp else 16.dp
        route == "transactions" || route == "plan/{tab}" -> 172.dp
        else -> 92.dp
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val legacyBottomInset = if (showNav && !useRail) 88.dp + navBottomInset else navBottomInset

    CompositionLocalProvider(
        LocalAppSnackbarHostState provides snackbarHostState,
        LocalHazeState provides hazeState
    ) {
        PoketaAtmosphereBackground {
            Box(modifier = Modifier.fillMaxSize()) {
                val navHostContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    NavHost(
                        navController = navController,
                        startDestination = if (startOnboarding) "onboarding" else "home",
                        modifier = contentModifier.hazeSource(hazeState),
                        enterTransition = {
                            if (motionEnabled) {
                                fadeIn(PoketaMotion.enterTween(280)) +
                                    slideInVertically(PoketaMotion.enterTween(280)) { it / 28 }
                            } else {
                                EnterTransition.None
                            }
                        },
                        exitTransition = {
                            if (motionEnabled) {
                                fadeOut(PoketaMotion.exitTween(180)) +
                                    slideOutVertically(PoketaMotion.exitTween(180)) { -it / 40 }
                            } else {
                                ExitTransition.None
                            }
                        },
                        popEnterTransition = {
                            if (motionEnabled) {
                                fadeIn(PoketaMotion.enterTween(260))
                            } else {
                                EnterTransition.None
                            }
                        },
                        popExitTransition = {
                            if (motionEnabled) {
                                fadeOut(PoketaMotion.exitTween(180))
                            } else {
                                ExitTransition.None
                            }
                        }
                    ) {
                        composable("onboarding") {
                            OnboardingScreen(
                                vm = vm,
                                onFinished = {
                                    navController.navigate("home") {
                                        popUpTo("onboarding") { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable("home") {
                            // Pilot screen: full edge-to-edge scrolling behind floating glass nav bar.
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                DashboardScreen(
                                    vm = vm,
                                    bottomContentPadding = if (showNav && !useRail) {
                                        PoketaSpacing.floatingBarClearance + navBottomInset
                                    } else {
                                        PoketaSpacing.xxl + navBottomInset
                                    },
                                    onOpenInsights = { navController.navigate("insights") },
                                    onOpenTransactions = { navigateBottom(navController, "transactions") },
                                    onOpenAssistant = { navigateBottom(navController, "assistant") },
                                    onOpenMemory = { navController.navigate("memory") },
                                    onOpenPlanTab = { tab -> navigateBottom(navController, "plan/$tab") },
                                    modifier = Modifier.widthIn(max = PoketaSpacing.maxContentWidth)
                                )
                            }
                        }
                        composable("transactions") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                TransactionsScreen(vm = vm)
                            }
                        }
                        composable("assistant") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                AssistantScreen(
                                    vm = vm,
                                    onOpenMemory = { navController.navigate("memory") },
                                    onOpenModels = { navController.navigate("models") }
                                )
                            }
                        }
                        composable(
                            route = "plan/{tab}",
                            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                        ) { entry ->
                            val tab = entry.arguments?.getInt("tab") ?: 0
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                PlanScreen(
                                    vm = vm,
                                    tab = tab,
                                    onSelectTab = { newTab ->
                                        if (newTab != tab) {
                                            navController.navigate("plan/$newTab") {
                                                popUpTo("plan/{tab}") { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        composable("settings") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                SettingsScreen(
                                    vm = vm,
                                    onOpenCategories = { navController.navigate("categories") },
                                    onOpenBackup = { navController.navigate("backup") },
                                    onOpenModels = { navController.navigate("models") },
                                    onOpenMemory = { navController.navigate("memory") },
                                    onOpenInsights = { navController.navigate("insights") },
                                    onDataWiped = {
                                        navController.navigate("onboarding") {
                                            popUpTo(navController.graph.id) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                        }
                        composable("insights") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                InsightsScreen(vm = vm, onBack = { navController.popBackStack() })
                            }
                        }
                        composable("memory") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                MemoryScreen(
                                    vm = vm,
                                    onBack = { navController.popBackStack() },
                                    onOpenAssistant = {
                                        navController.navigate("assistant") {
                                            popUpTo(navController.graph.findStartDestination().id)
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                        }
                        composable("models") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                ModelsScreen(vm = vm, onBack = { navController.popBackStack() })
                            }
                        }
                        composable("categories") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                CategoriesScreen(vm = vm, onBack = { navController.popBackStack() })
                            }
                        }
                        composable("backup") {
                            LegacyRouteContainer(bottomPadding = legacyBottomInset) {
                                BackupScreen(vm = vm, onBack = { navController.popBackStack() })
                            }
                        }
                    }
                }

                if (useRail && showNav) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        PoketaNavRail(
                            currentRoute = route,
                            onSelect = { target -> navigateBottom(navController, target) },
                            modifier = Modifier
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(start = PoketaSpacing.md, top = PoketaSpacing.md, bottom = PoketaSpacing.md)
                        )
                        navHostContent(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    navHostContent(Modifier.fillMaxSize())
                    if (showNav) {
                        PoketaBottomBar(
                            currentRoute = route,
                            onSelect = { target -> navigateBottom(navController, target) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = PoketaSpacing.lg, vertical = PoketaSpacing.sm)
                        )
                    }
                }

                PoketaSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = snackbarFabClearance)
                )
            }
        }
    }
}

/**
 * Temporary inset wrapper for unmigrated routes during Phase 4 rollout so nothing overlaps
 * the system bars or floating glass bottom bar before each screen gets its own edge-to-edge layout.
 */
@Composable
private fun LegacyRouteContainer(
    bottomPadding: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = bottomPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(modifier = Modifier.fillMaxSize().widthIn(max = PoketaSpacing.maxContentWidth)) {
            content()
        }
    }
}

private fun navigateBottom(navController: NavHostController, target: String) {
    val current = navController.currentBackStackEntry?.destination?.route
    if (current == target) return
    if (target == "plan/0" && current == "plan/{tab}") {
        navController.navigate("plan/0") {
            popUpTo("plan/{tab}") { inclusive = true }
            launchSingleTop = true
        }
        return
    }
    if (target.startsWith("plan/") && current == "plan/{tab}") {
        navController.navigate(target) {
            popUpTo("plan/{tab}") { inclusive = true }
            launchSingleTop = true
        }
        return
    }
    navController.navigate(target) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = false }
        launchSingleTop = true
    }
}

@Composable
private fun PoketaBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PoketaTheme.colors
    val feedback = rememberFeedback()
    val motionEnabled = rememberMotionEnabled()

    GlassSurface(
        modifier = modifier.fillMaxWidth().widthIn(max = 560.dp),
        shape = RoundedCornerShape(28.dp),
        tintColor = colors.glassTint,
        fallbackColor = colors.glassFallback,
        borderColor = colors.glassBorder,
        shadowElevation = 12.dp,
        blurRadius = 22.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PoketaSpacing.sm - 2.dp, vertical = PoketaSpacing.xs + 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomItems.forEach { item ->
                val selected = isItemSelected(item, currentRoute)
                val interactionSource = remember { MutableInteractionSource() }
                val indicatorColor by animateColorAsState(
                    targetValue = if (selected) colors.lime else Color.Transparent,
                    animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                    label = "nav-indicator"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) colors.onLime else colors.inkSoft,
                    animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                    label = "nav-content"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PoketaSpacing.minTouchTarget)
                        .poketaPressScale(interactionSource)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!selected) feedback.tap()
                            onSelect(item.route)
                        }
                        .padding(vertical = PoketaSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 30.dp)
                            .clip(CircleShape)
                            .background(indicatorColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = contentTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(PoketaSpacing.xxs))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.ink else colors.inkSoft,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PoketaNavRail(
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PoketaTheme.colors
    val feedback = rememberFeedback()
    val motionEnabled = rememberMotionEnabled()

    GlassSurface(
        modifier = modifier.fillMaxHeight().width(88.dp),
        shape = RoundedCornerShape(28.dp),
        tintColor = colors.glassTint,
        fallbackColor = colors.glassFallback,
        borderColor = colors.glassBorder,
        shadowElevation = 10.dp,
        blurRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = PoketaSpacing.lg, horizontal = PoketaSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PoketaSpacing.sm, Alignment.CenterVertically)
        ) {
            bottomItems.forEach { item ->
                val selected = isItemSelected(item, currentRoute)
                val interactionSource = remember { MutableInteractionSource() }
                val indicatorColor by animateColorAsState(
                    targetValue = if (selected) colors.lime else Color.Transparent,
                    animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                    label = "rail-indicator"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) colors.onLime else colors.inkSoft,
                    animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                    label = "rail-content"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .poketaPressScale(interactionSource)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!selected) feedback.tap()
                            onSelect(item.route)
                        }
                        .padding(vertical = PoketaSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 32.dp)
                            .clip(CircleShape)
                            .background(indicatorColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = contentTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(PoketaSpacing.xxs))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.ink else colors.inkSoft,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
