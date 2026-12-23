package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.PreferencesManager
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.signOut
import com.example.data.AiService
import com.example.data.AppRepository
import com.example.i18n.StringsCatalog
import com.example.model.AppLanguage
import com.example.model.DataState
import com.example.model.StudioType
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BotsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.AiMasterTheme
import com.example.ui.theme.SpaceGroteskFamily
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.ChatViewModel
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory: Configure App Check with launch intent before setContent, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AiMasterRoot()
        }
    }
}

private data class NavDestination(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

@Composable
fun AiMasterRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PreferencesManager(context.applicationContext) }
    val languageCode by prefs.languageFlow.collectAsStateWithLifecycle(initialValue = "ar")
    val themeMode by prefs.themeFlow.collectAsStateWithLifecycle(initialValue = "dark")

    val language = AppLanguage.fromCode(languageCode)
    val strings = StringsCatalog.get(language)
    val layoutDir = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    val credentialManager = remember { CredentialManager.create(context) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            kotlinx.coroutines.delay(350L)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = { /* Stay on AuthScreen with interactive button */ }
            )
        }
    }

    AiMasterTheme(themeMode = themeMode) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (currentUser == null) {
                    AuthScreen(
                        language = language,
                        strings = strings,
                        onSelectLanguage = { lang -> scope.launch { prefs.setLanguage(lang.code) } },
                        onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                    )
                } else {
                    val uid = currentUser!!.uid
                    key(uid) {
                        AuthenticatedAppShell(
                            uid = uid,
                            language = language,
                            themeMode = themeMode,
                            strings = strings,
                            prefs = prefs,
                            credentialManager = credentialManager,
                            onSignedOut = { currentUser = null }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    uid: String,
    language: AppLanguage,
    themeMode: String,
    strings: com.example.i18n.AppStrings,
    prefs: PreferencesManager,
    credentialManager: CredentialManager,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(uid) { AppRepository(context.applicationContext) }
    val aiService = remember(uid) { AiService() }

    val mainVm: MainViewModel = viewModel(
        key = "main_$uid",
        factory = MainViewModel.provideFactory(uid, repository, prefs)
    )
    val chatVm: ChatViewModel = viewModel(
        key = "chat_$uid",
        factory = ChatViewModel.provideFactory(uid, repository, aiService)
    )
    val studioVm: StudioViewModel = viewModel(
        key = "studio_$uid",
        factory = StudioViewModel.provideFactory(uid, repository, aiService)
    )

    val profileState by mainVm.profileState.collectAsStateWithLifecycle()
    val appConfig by mainVm.appConfig.collectAsStateWithLifecycle()
    val conversationsState by mainVm.conversationsState.collectAsStateWithLifecycle()
    val projectsState by mainVm.projectsState.collectAsStateWithLifecycle()

    val profile = (profileState as? DataState.Success)?.data
    val savedProjectsCount = (projectsState as? DataState.Success)?.data?.size ?: 0

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showBotDirectory by rememberSaveable { mutableStateOf(true) }
    var selectedStudio by rememberSaveable { mutableStateOf(StudioType.IMAGE.key) }
    var showAdminScreen by rememberSaveable { mutableStateOf(false) }

    if (showAdminScreen && mainVm.isAdmin) {
        val adminVm: AdminViewModel = viewModel(
            key = "admin_$uid",
            factory = AdminViewModel.provideFactory(uid, repository)
        )
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            AdminScreen(
                language = language,
                strings = strings,
                appConfig = appConfig,
                adminViewModel = adminVm,
                onBack = { showAdminScreen = false }
            )
        }
        return
    }

    val destinations = listOf(
        NavDestination(0, strings.navHome, Icons.Default.Home, "nav_home"),
        NavDestination(1, strings.navBots, Icons.AutoMirrored.Filled.Chat, "nav_bots"),
        NavDestination(2, strings.navStudio, Icons.Default.AutoAwesome, "nav_studio"),
        NavDestination(3, strings.navLibrary, Icons.Default.FolderCopy, "nav_library"),
        NavDestination(4, strings.navProfile, Icons.Default.Person, "nav_profile")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(R.drawable.app_icon_ai_master)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = strings.appName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = SpaceGroteskFamily),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        destinations.forEach { dest ->
                            NavigationBarItem(
                                selected = selectedTab == dest.index,
                                onClick = { selectedTab = dest.index },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        destinations.forEach { dest ->
                            NavigationRailItem(
                                selected = selectedTab == dest.index,
                                onClick = { selectedTab = dest.index },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        0 -> HomeScreen(
                            language = language,
                            strings = strings,
                            profile = profile,
                            appConfig = appConfig,
                            savedProjectsCount = savedProjectsCount,
                            onOpenBot = { bot ->
                                chatVm.selectBot(bot)
                                showBotDirectory = false
                                selectedTab = 1
                            },
                            onOpenBotsDirectory = {
                                showBotDirectory = true
                                selectedTab = 1
                            },
                            onOpenStudio = { type ->
                                selectedStudio = type.key
                                selectedTab = 2
                            }
                        )
                        1 -> BotsScreen(
                            language = language,
                            strings = strings,
                            appConfig = appConfig,
                            chatViewModel = chatVm,
                            showDirectoryInitially = showBotDirectory,
                            onExitChatToDirectory = { showBotDirectory = true },
                            onEnterChat = { showBotDirectory = false }
                        )
                        2 -> StudioScreen(
                            language = language,
                            strings = strings,
                            appConfig = appConfig,
                            selectedStudio = StudioType.fromKey(selectedStudio),
                            onSelectStudio = { selectedStudio = it.key },
                            studioViewModel = studioVm
                        )
                        3 -> LibraryScreen(
                            language = language,
                            strings = strings,
                            conversationsState = conversationsState,
                            projectsState = projectsState,
                            onOpenConversation = { conv ->
                                chatVm.openConversationById(conv.id, conv.botId)
                                showBotDirectory = false
                                selectedTab = 1
                            },
                            onDeleteConversation = { mainVm.deleteConversation(it) },
                            onDeleteProject = { mainVm.deleteProject(it) }
                        )
                        4 -> ProfileScreen(
                            language = language,
                            themeMode = themeMode,
                            strings = strings,
                            profile = profile,
                            isAdmin = mainVm.isAdmin,
                            onSelectLanguage = { mainVm.setLanguage(it) },
                            onSelectTheme = { mainVm.setThemeMode(it) },
                            onOpenAdmin = { showAdminScreen = true },
                            onSignOut = {
                                signOut(credentialManager, scope) {
                                    onSignedOut()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
