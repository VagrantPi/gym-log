package io.github.vagrantpi.gymlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.vagrantpi.gymlog.GymApp
import io.github.vagrantpi.gymlog.data.GymData
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

data class WorkoutTarget(val sessionId: Long, val exerciseId: Long)

private val TABS = listOf(Triple("calendar", "📅", "日曆"), Triple("menus", "📋", "菜單"), Triple("library", "🏋️", "器材"), Triple("settings", "⚙️", "設定"))

@Composable
fun GymTheme(content: @Composable () -> Unit) = MaterialTheme(
    darkColorScheme(
        primary = Palette.Accent, background = Palette.Background, surface = Palette.Background, onSurface = Palette.Text,
        surfaceContainerLow = Palette.Background, surfaceContainerHigh = Palette.Card,
    ),
) { Surface(Modifier.fillMaxSize(), color = Palette.Background, contentColor = Palette.Text, content = content) }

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

    Column(Modifier.fillMaxSize()) {
        val id = listOf(navArgument("id") { type = NavType.LongType })
        NavHost(nav, "calendar", Modifier.weight(1f)) {
            composable("calendar") { CalendarScreen(app, data, ::openWorkout) }
            composable("menus") { MenuListScreen(app, data, { nav.navigate("menu/$it") }, { nav.navigate("menuEdit/$it") }) }
            composable("menu/{id}", id) {
                MenuDetailScreen(app, data, it.arguments!!.getLong("id"), nav::navigateUp, { m -> nav.navigate("menuEdit/$m") }, ::openWorkout)
            }
            composable("menuEdit/{id}", id) {
                MenuEditScreen(app, data, it.arguments!!.getLong("id"), nav::navigateUp) { nav.popBackStack("menus", false) }
            }
            composable("library") { LibraryScreen(app, data) { nav.navigate("exercise/$it") } }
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
            Row(Modifier.fillMaxWidth().background(Palette.Card).navigationBarsPadding()) {
                TABS.forEach { (tab, icon, label) ->
                    val selected = route == tab
                    Column(
                        Modifier.weight(1f).selectable(selected, role = Role.Tab) {
                            nav.navigate(tab) { popUpTo("calendar"); launchSingleTop = true }
                        }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box { Text(icon, fontSize = 20.sp) }
                        Text(label, fontSize = 12.sp, color = if (selected) Palette.Accent else Palette.Dim)
                    }
                }
            }
        }
    }
}
