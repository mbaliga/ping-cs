package com.asoc.ping.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.asoc.ping.di.AppContainer
import com.asoc.ping.ui.dashboard.HomeScreen
import com.asoc.ping.ui.firstrun.FirstRunPolicy
import com.asoc.ping.ui.firstrun.FirstRunScreen
import com.asoc.ping.ui.firstrun.FirstRunViewModel
import com.asoc.ping.ui.dashboard.HomeViewModel
import com.asoc.ping.ui.incident.CreateIssueScreen
import com.asoc.ping.ui.incident.CreateIssueViewModel
import com.asoc.ping.ui.incident.IncidentDetailScreen
import com.asoc.ping.ui.incident.IncidentDetailViewModel
import com.asoc.ping.ui.incident.ManualSignalScreen
import com.asoc.ping.ui.projects.ProjectDetailScreen
import com.asoc.ping.ui.projects.ProjectDetailViewModel
import com.asoc.ping.ui.projects.ProjectsScreen
import com.asoc.ping.ui.projects.ProjectsViewModel
import com.asoc.ping.ui.reply.ReplyScreen
import com.asoc.ping.ui.reply.ReplyViewModel
import com.asoc.ping.ui.settings.SettingsScreen
import com.asoc.ping.ui.settings.SettingsViewModel
import com.asoc.ping.ui.vmFactory
import com.asoc.ping.widget.WidgetTap

/**
 * Hardware-keyboard navigation for desktop-mode windows: Esc goes back, Ctrl+, opens Settings,
 * Ctrl+1 / Ctrl+2 switch between Home and Projects, Ctrl+N opens the new-signal screen.
 * Navigation only: no shortcut reaches confirm, send or accept; replies still go through the
 * dialog button (ReplyViewModel.confirmAndSend). Returns true when the event was consumed.
 */
fun NavHostController.handleShortcut(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.key == Key.Escape && !event.isCtrlPressed) {
        // Never pop the start destination: that would leave an empty NavHost.
        return previousBackStackEntry != null && popBackStack()
    }
    if (!event.isCtrlPressed) return false
    when (event.key) {
        Key.Comma -> navigate(Destinations.SETTINGS) { launchSingleTop = true }
        Key.One -> popBackStack(Destinations.HOME, inclusive = false)
        Key.Two -> navigate(Destinations.PROJECTS) {
            popUpTo(Destinations.HOME)
            launchSingleTop = true
        }
        Key.N -> navigate(Destinations.NEW_SIGNAL) { launchSingleTop = true }
        else -> return false
    }
    return true
}

@Composable
fun CsAppNavHost(
    container: AppContainer,
    nav: NavHostController = rememberNavController(),
    widgetTap: WidgetTap? = null,
    onWidgetTapHandled: () -> Unit = {},
) {
    // Decide once, before the first frame of the graph, whether this is a fresh install.
    val start by produceState<String?>(null) { value = FirstRunPolicy.startDestination(container.needsFirstRun()) }
    val startDestination = start ?: return
    // A home-screen widget tap only ever opens a screen; it never acts on anything.
    LaunchedEffect(widgetTap) {
        val tap = widgetTap ?: return@LaunchedEffect
        nav.popBackStack(Destinations.HOME, inclusive = false)
        when (tap) {
            // MainActivity is exported, so the id may come from anywhere (or name a project archived
            // since the widget was drawn): select only an existing, active project.
            is WidgetTap.Home -> tap.projectId
                ?.takeIf { pid -> container.projectRepository.find(pid)?.archived == false }
                ?.let { container.selectProject(it) }
            is WidgetTap.Incident -> nav.navigate(Destinations.incidentDetail(tap.incidentId))
            is WidgetTap.Reply -> nav.navigate(Destinations.reply(tap.sourceKey))
            WidgetTap.Projects -> nav.navigate(Destinations.PROJECTS)
        }
        onWidgetTapHandled()
    }
    NavHost(navController = nav, startDestination = startDestination) {
        composable(Destinations.FIRST_RUN) {
            val vm: FirstRunViewModel = viewModel(factory = vmFactory { FirstRunViewModel(container) })
            FirstRunScreen(vm, onDone = { nav.navigate(Destinations.HOME) { popUpTo(Destinations.FIRST_RUN) { inclusive = true } } })
        }
        composable(Destinations.HOME) {
            val vm: HomeViewModel = viewModel(factory = vmFactory { HomeViewModel(container) })
            HomeScreen(
                vm,
                onOpenIncident = { nav.navigate(Destinations.incidentDetail(it)) },
                onNewSignal = { nav.navigate(Destinations.NEW_SIGNAL) },
                onOpenProjects = { nav.navigate(Destinations.PROJECTS) },
                onOpenSettings = { nav.navigate(Destinations.SETTINGS) },
            )
        }
        composable(Destinations.INCIDENT_DETAIL, arguments = listOf(navArgument("incidentId") { type = NavType.StringType })) { e ->
            val id = e.arguments?.getString("incidentId").orEmpty()
            val vm: IncidentDetailViewModel = viewModel(key = "inc-$id", factory = vmFactory { IncidentDetailViewModel(id, container) })
            IncidentDetailScreen(
                vm, onBack = { nav.popBackStack() },
                onOpenReply = { nav.navigate(Destinations.reply(it)) },
                onCreateIssue = { nav.navigate(Destinations.createIssueRoute(it)) },
                onOpenIncident = { nav.navigate(Destinations.incidentDetail(it)) },
            )
        }
        composable(Destinations.CREATE_ISSUE, arguments = listOf(navArgument("incidentId") { type = NavType.StringType })) { e ->
            val id = android.net.Uri.decode(e.arguments?.getString("incidentId").orEmpty())
            val vm: CreateIssueViewModel = viewModel(key = "create-$id", factory = vmFactory { CreateIssueViewModel(id, container) })
            CreateIssueScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Destinations.NEW_SIGNAL) {
            ManualSignalScreen(container, onBack = { nav.popBackStack() }, onCreated = { id ->
                nav.popBackStack()
                if (id != null) nav.navigate(Destinations.incidentDetail(id))
            })
        }
        composable(Destinations.REPLY, arguments = listOf(navArgument("sourceKey") { type = NavType.StringType })) { e ->
            val key = android.net.Uri.decode(e.arguments?.getString("sourceKey").orEmpty())
            val vm: ReplyViewModel = viewModel(key = "reply-$key", factory = vmFactory { ReplyViewModel(key, container) })
            ReplyScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Destinations.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container) })
            SettingsScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Destinations.PROJECTS) {
            val vm: ProjectsViewModel = viewModel(factory = vmFactory { ProjectsViewModel(container) })
            ProjectsScreen(vm, onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Destinations.project(it)) })
        }
        composable(Destinations.PROJECT_DETAIL, arguments = listOf(navArgument("projectId") { type = NavType.StringType })) { e ->
            val id = android.net.Uri.decode(e.arguments?.getString("projectId").orEmpty())
            val vm: ProjectDetailViewModel = viewModel(key = "proj-$id", factory = vmFactory { ProjectDetailViewModel(id, container) })
            ProjectDetailScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}
