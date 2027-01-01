package com.poketa.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.poketa.app.ui.components.LocalAppSnackbarHostState
import com.poketa.app.ui.components.PoketaSnackbarHost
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
import com.poketa.app.ui.theme.PoketaPalette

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
    val message = vm.message.collectAsState().value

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
    val snackbarFabClearance = when (route) {
        "transactions", "plan/{tab}", "categories" -> 80.dp
        else -> 0.dp
    }

    CompositionLocalProvider(LocalAppSnackbarHostState provides snackbarHostState) {
        Scaffold(
            containerColor = PoketaPalette.mint,
            snackbarHost = {
                PoketaSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = snackbarFabClearance)
                )
            },
            bottomBar = {
                if (isBottomRoute(route)) {
                    PoketaBottomBar(
                        currentRoute = route,
                        onSelect = { target -> navigateBottom(navController, target) }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = if (startOnboarding) "onboarding" else "home",
                modifier = Modifier.fillMaxSize().padding(innerPadding)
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
                    DashboardScreen(
                        vm = vm,
                        onOpenInsights = { navController.navigate("insights") },
                        onOpenTransactions = { navigateBottom(navController, "transactions") },
                        onOpenAssistant = { navigateBottom(navController, "assistant") },
                        onOpenMemory = { navController.navigate("memory") },
                        onOpenPlanTab = { tab -> navigateBottom(navController, "plan/$tab") }
                    )
                }
                composable("transactions") { TransactionsScreen(vm = vm) }
                composable("assistant") {
                    AssistantScreen(
                        vm = vm,
                        onOpenMemory = { navController.navigate("memory") },
                        onOpenModels = { navController.navigate("models") }
                    )
                }
                composable(
                    route = "plan/{tab}",
                    arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                ) { entry ->
                    val tab = entry.arguments?.getInt("tab") ?: 0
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
                composable("settings") {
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
                composable("insights") {
                    InsightsScreen(vm = vm, onBack = { navController.popBackStack() })
                }
                composable("memory") {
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
                composable("models") {
                    ModelsScreen(vm = vm, onBack = { navController.popBackStack() })
                }
                composable("categories") {
                    CategoriesScreen(vm = vm, onBack = { navController.popBackStack() })
                }
                composable("backup") {
                    BackupScreen(vm = vm, onBack = { navController.popBackStack() })
                }
            }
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
private fun PoketaBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(PoketaPalette.mint)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = PoketaPalette.card,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, PoketaPalette.outlineSoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                bottomItems.forEach { item ->
                    val selected = isItemSelected(item, currentRoute)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSelect(item.route) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 30.dp)
                                .clip(CircleShape)
                                .background(if (selected) PoketaPalette.lime else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (selected) PoketaPalette.ink else PoketaPalette.inkSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) PoketaPalette.ink else PoketaPalette.inkSoft,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
