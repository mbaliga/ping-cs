package com.asoc.ping.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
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
import com.asoc.ping.ui.projects.ProjectsViewModel
import com.asoc.ping.ui.reply.ReplyScreen
import com.asoc.ping.ui.reply.ReplyViewModel
import com.asoc.ping.ui.settings.SettingsRoom
import com.asoc.ping.ui.rooms.*
import com.asoc.ping.ui.settings.SettingsViewModel
import com.asoc.ping.ui.vmFactory
import com.asoc.ping.widget.WidgetTap

/**
 * Hardware-keyboard navigation for desktop-mode windows (see [RoomShortcuts]). Navigation only: no
 * shortcut reaches confirm, send or accept. Returns true when the event was consumed.
 */
fun NavHostController.handleShortcut(event: KeyEvent, rooms: RoomState, rtl: Boolean): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val digit = when (event.key) { Key.One -> 1; Key.Two -> 2; Key.Three -> 3; Key.Four -> 4; else -> null }
    val arrow = when (event.key) { Key.DirectionUp -> Arrow.UP; Key.DirectionDown -> Arrow.DOWN; Key.DirectionLeft -> Arrow.LEFT; Key.DirectionRight -> Arrow.RIGHT; else -> null }
    val sc = RoomShortcuts.resolve(event.key == Key.Escape, digit, event.key == Key.Comma, event.key == Key.N, arrow, event.isCtrlPressed, event.isAltPressed) ?: return false
    val atRooms = currentDestination?.route == Destinations.HOME
    when (sc) {
        // Never pop the start destination: that would leave an empty NavHost.
        Shortcut.Back -> return when {
            previousBackStackEntry != null -> popBackStack()
            atRooms && rooms.room != RoomMap.origin -> { rooms.open(RoomMap.origin); true }
            else -> false
        }
        is Shortcut.OpenRoom -> { popBackStack(Destinations.HOME, inclusive = false); rooms.open(sc.room) }
        is Shortcut.Move -> if (atRooms) rooms.go(sc.dir, rtl) else return false
        Shortcut.NewSignal -> navigate(Destinations.NEW_SIGNAL) { launchSingleTop = true }
    }
    return true
}

@Composable
fun CsAppNavHost(
    container: AppContainer,
    nav: NavHostController = rememberNavController(),
    widgetTap: WidgetTap? = null,
    onWidgetTapHandled: () -> Unit = {},
    rooms: RoomState = rememberRoomState(),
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
            WidgetTap.Projects -> rooms.open(Room.PROJECTS)
        }
        onWidgetTapHandled()
    }
    NavHost(navController = nav, startDestination = startDestination) {
        composable(Destinations.FIRST_RUN) {
            val vm: FirstRunViewModel = viewModel(factory = vmFactory { FirstRunViewModel(container) })
            FirstRunScreen(vm, onDone = { nav.navigate(Destinations.HOME) { popUpTo(Destinations.FIRST_RUN) { inclusive = true } } })
        }
        composable(Destinations.HOME) {
            val inbox: InboxViewModel = viewModel(factory = vmFactory { InboxViewModel(container) })
            val incidents: HomeViewModel = viewModel(factory = vmFactory { HomeViewModel(container) })
            val projects: ProjectsViewModel = viewModel(factory = vmFactory { ProjectsViewModel(container) })
            val replies: RepliesViewModel = viewModel(factory = vmFactory { RepliesViewModel(container) })
            val settings: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container) })
            val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val openIncident: (String) -> Unit = { nav.navigate(Destinations.incidentDetail(it)) }
            val openReply: (String) -> Unit = { nav.navigate(Destinations.reply(it)) }
            val newSignal = { nav.navigate(Destinations.NEW_SIGNAL) }
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                RoomShell(rooms, onZoomOut = { nav.navigate(Destinations.PULSE) { launchSingleTop = true } }) { room, drag ->
                    when (room) {
                        Room.INBOX -> InboxRoom(inbox, drag, openIncident, openReply, onOverview = { nav.navigate(Destinations.PULSE) { launchSingleTop = true } },
                            onNewSignal = newSignal, onOpenProjects = { rooms.open(Room.PROJECTS) }, onMessage = { m -> scope.launch { snackbar.showSnackbar(m) } })
                        Room.INCIDENTS -> IncidentsRoom(incidents, drag, openIncident, newSignal)
                        Room.PROJECTS -> ProjectsRoom(projects, drag, onOpenProject = { nav.navigate(Destinations.project(it)) })
                        Room.REPLIES -> RepliesRoom(replies, drag, openReply, openIncident)
                        Room.SETTINGS -> SettingsRoom(settings, drag, onOpenModels = { nav.navigate(Destinations.MODELS) { launchSingleTop = true } })
                    }
                }
                androidx.compose.material3.SnackbarHost(snackbar, androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
            }
        }
        composable(Destinations.MODELS) {
            val vm: com.asoc.ping.ui.models.ModelsViewModel = viewModel(factory = vmFactory { com.asoc.ping.ui.models.ModelsViewModel(container) })
            val settings: SettingsViewModel = viewModel(key = "models-settings", factory = vmFactory { SettingsViewModel(container) })
            com.asoc.ping.ui.models.ModelsScreen(vm, settings, onBack = { nav.popBackStack() })
        }
        composable(Destinations.PULSE) {
            val vm: PulseViewModel = viewModel(factory = vmFactory { PulseViewModel(container) })
            PulseScreen(vm, onBack = { nav.popBackStack() }, onOpenIncident = { nav.navigate(Destinations.incidentDetail(it)) })
        }
        composable(Destinations.INCIDENT_DETAIL, arguments = listOf(navArgument("incidentId") { type = NavType.StringType })) { e ->
            val id = e.arguments?.getString("incidentId").orEmpty()
            val vm: IncidentDetailViewModel = viewModel(key = "inc-$id", factory = vmFactory { IncidentDetailViewModel(id, container) })
            IncidentDetailScreen(
                vm, onBack = { nav.popBackStack() },
                onOpenReply = { nav.navigate(Destinations.reply(it)) },
                onCreateIssue = { nav.navigate(Destinations.createIssueRoute(it)) },
                onReplyAll = { nav.navigate(Destinations.replyAll(it)) },
                onOpenIncident = { nav.navigate(Destinations.incidentDetail(it)) },
            )
        }
        composable(Destinations.CREATE_ISSUE, arguments = listOf(navArgument("incidentId") { type = NavType.StringType })) { e ->
            val id = android.net.Uri.decode(e.arguments?.getString("incidentId").orEmpty())
            val vm: CreateIssueViewModel = viewModel(key = "create-$id", factory = vmFactory { CreateIssueViewModel(id, container) })
            CreateIssueScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Destinations.REPLY_ALL, arguments = listOf(navArgument("incidentId") { type = NavType.StringType })) { e ->
            val id = android.net.Uri.decode(e.arguments?.getString("incidentId").orEmpty())
            val vm: com.asoc.ping.ui.incident.ClusterReplyViewModel = viewModel(key = "all-$id", factory = vmFactory { com.asoc.ping.ui.incident.ClusterReplyViewModel(id, container) })
            com.asoc.ping.ui.incident.ClusterReplyScreen(vm, onBack = { nav.popBackStack() }, onOpenReply = { nav.navigate(Destinations.reply(it)) })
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
        composable(Destinations.PROJECT_DETAIL, arguments = listOf(navArgument("projectId") { type = NavType.StringType })) { e ->
            val id = android.net.Uri.decode(e.arguments?.getString("projectId").orEmpty())
            val vm: ProjectDetailViewModel = viewModel(key = "proj-$id", factory = vmFactory { ProjectDetailViewModel(id, container) })
            ProjectDetailScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}
