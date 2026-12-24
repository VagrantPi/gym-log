package io.github.vagrantpi.gymlog.ui

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.R
import io.github.vagrantpi.gymlog.data.GymData
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

data class WorkoutTarget(val sessionId: Long, val exerciseId: Long)

private data class Tab(val route: String, val icon: Int, val label: String)

private val TABS = listOf(
    Tab("calendar", R.drawable.ic_calendar, "日曆"), Tab("menus", R.drawable.ic_menus, "菜單"),
    Tab("library", R.drawable.ic_equipment, "器材"), Tab("settings", R.drawable.ic_settings, "設定"),
)

@Composable
fun GymAppUi(app: GymApp, target: WorkoutTarget?, onTargetOpened: () -> Unit) = GymTheme {
    val source = remember { flow { app.repository.seedIfEmpty(); emitAll(app.repository.data) } }
    val loaded by source.collectAsStateWithLifecycle(null)
    val data: GymData = loaded ?: return@GymTheme
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val inWorkout = route?.startsWith("workout") == true

    fun openWorkout(sessionId: Long, exerciseId: Long = 0) = nav.navigate("workout/$sessionId?exercise=$exerciseId") {
        popUpTo("calendar")
    }
    LaunchedEffect(target) {
        if (target != null) {
            if (data.session(target.sessionId) != null) openWorkout(target.sessionId, target.exerciseId)
            onTargetOpened()
        }
    }

    // 計時中的那一段被刪掉或已經完成（例如清除那天、匯入備份），碼表跟著停
    val run by app.cardioTimer.state.collectAsStateWithLifecycle()
    LaunchedEffect(run, data) {
        if (run != null && data.logs.none { it.id == run?.logId && !it.done }) app.cardioTimer.cancel()
    }

    Column(Modifier.fillMaxSize()) {
        val id = listOf(navArgument("id") { type = NavType.LongType })
        NavHost(nav, "calendar", Modifier.weight(1f)) {
            composable("calendar") { CalendarScreen(app, data, ::openWorkout) }
            composable("menus") { MenuListScreen(app, data, { nav.navigate("menu/$it") }) { nav.navigate("menuNew") } }
            composable("menuNew") {
                MenuNewScreen(app, data, nav::navigateUp) { m -> nav.navigate("menuEdit/$m") { popUpTo("menuNew") { inclusive = true } } }
            }
            composable("menu/{id}", id) {
                MenuDetailScreen(app, data, it.arguments!!.getLong("id"), nav::navigateUp, { m -> nav.navigate("menuEdit/$m") }, ::openWorkout)
            }
            composable("menuEdit/{id}", id) {
                val m = it.arguments!!.getLong("id")
                MenuEditScreen(app, data, m, nav::navigateUp, { nav.navigate("exerciseNew?menu=$m") }) { nav.popBackStack("menus", false) }
            }
            composable("library") { LibraryScreen(app, data, { nav.navigate("exercise/$it") }) { q -> nav.navigate("exerciseNew?name=${Uri.encode(q)}") } }
            composable(
                "exerciseNew?name={name}&menu={menu}",
                listOf(
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("menu") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) {
                val menu = it.arguments!!.getLong("menu").takeIf { m -> m > 0 }
                ExerciseNewScreen(app, data, it.arguments!!.getString("name").orEmpty(), menu, nav::navigateUp)
            }
            composable("exercise/{id}", id) { ExerciseEditScreen(app, data, it.arguments!!.getLong("id"), nav::navigateUp) }
            composable("settings") { SettingsScreen(app, data) { nav.navigate("menu/$it") } }
            composable(
                "workout/{id}?exercise={exercise}",
                id + navArgument("exercise") { type = NavType.LongType; defaultValue = 0L },
            ) {
                WorkoutScreen(app, data, it.arguments!!.getLong("id"), it.arguments!!.getLong("exercise")) { nav.popBackStack("calendar", false) }
            }
        }
        if (!inWorkout) {
            RestBar(app)
            ShortNavigationBar {
                TABS.forEach { tab ->
                    ShortNavigationBarItem(
                        selected = route == tab.route,
                        onClick = { nav.navigate(tab.route) { popUpTo("calendar"); launchSingleTop = true } },
                        icon = { Icon(painterResource(tab.icon), null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        }
    }
}
