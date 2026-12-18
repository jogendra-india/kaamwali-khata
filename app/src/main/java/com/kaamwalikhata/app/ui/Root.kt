package com.kaamwalikhata.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.notify.Reminders
import java.time.YearMonth

object Routes {
    const val TODAY = "today"
    const val MONTH = "month"
    const val SETTINGS = "settings"
    const val PAST = "past"
    const val BACKUP = "backup"
    fun person(id: String, month: YearMonth? = null) = "person/$id?m=${month?.let { it.year * 100 + it.monthValue } ?: 0}"
    fun form(id: String? = null) = "form?id=${id ?: ""}"
    fun pay(id: String, month: YearMonth) = "pay/$id/${month.year * 100 + month.monthValue}"
    fun slip(id: String, month: YearMonth) = "slip/$id/${month.year * 100 + month.monthValue}"
}

/** Navigation callbacks passed to screens, so screens never hold the controller. */
class Nav(private val nav: NavHostController) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Navigation must run on the main thread; a save can finish on a database thread. */
    private fun ui(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else main.post(block)
    }

    fun back() = ui { nav.popBackStack() }
    fun person(id: String, month: YearMonth? = null) = ui { nav.navigate(Routes.person(id, month)) { launchSingleTop = true } }
    fun addPerson() = ui { nav.navigate(Routes.form()) { launchSingleTop = true } }
    fun editPerson(id: String) = ui { nav.navigate(Routes.form(id)) { launchSingleTop = true } }
    fun pay(id: String, month: YearMonth) = ui { nav.navigate(Routes.pay(id, month)) { launchSingleTop = true } }
    fun slip(id: String, month: YearMonth, replacePay: Boolean = false) = ui {
        if (replacePay) nav.popBackStack()
        nav.navigate(Routes.slip(id, month)) { launchSingleTop = true }
    }
    fun past() = ui { nav.navigate(Routes.PAST) { launchSingleTop = true } }
    fun backup() = ui { nav.navigate(Routes.BACKUP) { launchSingleTop = true } }
    fun tab(route: String) = ui {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}

private fun Int.ym(): YearMonth? = if (this <= 0) null else YearMonth.of(this / 100, this % 100)

@Composable
fun KhataRoot(
    openRequest: String?,
    onOpenHandled: () -> Unit,
    onLockTurnedOn: () -> Unit,
    onLanguage: (String) -> Unit,
) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tabs = listOf(
        Triple(Routes.TODAY, R.string.tab_today, Icons.Filled.Today),
        Triple(Routes.MONTH, R.string.tab_month, Icons.Filled.AccountBalanceWallet),
        Triple(Routes.SETTINGS, R.string.tab_settings, Icons.Filled.Settings),
    )
    LaunchedEffect(openRequest) {
        when (openRequest) {
            Reminders.OPEN_TODAY -> nav.tab(Routes.TODAY)
            Reminders.OPEN_MONTH -> nav.tab(Routes.MONTH)
            Reminders.OPEN_BACKUP -> { nav.tab(Routes.SETTINGS); nav.backup() }
        }
        if (openRequest != null) onOpenHandled()
    }
    ProvideUndo(snack, scope) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (route in tabs.map { it.first }) {
                    NavigationBar {
                        tabs.forEach { (r, label, icon) ->
                            NavigationBarItem(
                                selected = route == r,
                                onClick = { nav.tab(r) },
                                icon = { Icon(icon, null) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            NavHost(controller, startDestination = Routes.TODAY, modifier = Modifier.padding(pad)) {
                composable(Routes.TODAY) { TodayScreen(nav) }
                composable(Routes.MONTH) { MonthScreen(nav) }
                composable(Routes.SETTINGS) { SettingsScreen(nav, onLanguage, onLockTurnedOn) }
                composable(Routes.PAST) { PastScreen(nav) }
                composable(Routes.BACKUP) { BackupScreen(nav) }
                composable(
                    "person/{id}?m={m}",
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("m") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) { e ->
                    PersonScreen(nav, e.arguments?.getString("id").orEmpty(), e.arguments?.getInt("m")?.ym())
                }
                composable(
                    "form?id={id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType; defaultValue = "" }),
                ) { e ->
                    PersonFormScreen(nav, e.arguments?.getString("id")?.ifBlank { null })
                }
                composable(
                    "pay/{id}/{m}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("m") { type = NavType.IntType }),
                ) { e ->
                    val m = e.arguments?.getInt("m")?.ym() ?: YearMonth.now()
                    PayScreen(nav, e.arguments?.getString("id").orEmpty(), m)
                }
                composable(
                    "slip/{id}/{m}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("m") { type = NavType.IntType }),
                ) { e ->
                    val m = e.arguments?.getInt("m")?.ym() ?: YearMonth.now()
                    SlipScreen(nav, e.arguments?.getString("id").orEmpty(), m)
                }
            }
        }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.lock_unlock))
        }
    }
}
