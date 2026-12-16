package cc.stkmn.shareparser

import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import cc.stkmn.shareparser.data.readProfileImport
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cc.stkmn.shareparser.data.EditorModeStore
import cc.stkmn.shareparser.data.PendingShareStore
import cc.stkmn.shareparser.data.Profile
import cc.stkmn.shareparser.data.ProfileRepository
import cc.stkmn.shareparser.data.SharedPayload
import cc.stkmn.shareparser.ui.AdditionalShareSettingsScreen
import cc.stkmn.shareparser.ui.AppearanceSettingsScreen
import cc.stkmn.shareparser.ui.FailureScreen
import cc.stkmn.shareparser.ui.HomeScreen
import cc.stkmn.shareparser.ui.LanguageSettingsScreen
import cc.stkmn.shareparser.ui.ProfileEditorScreen
import cc.stkmn.shareparser.ui.RegionalSettingsScreen
import cc.stkmn.shareparser.ui.SettingsHomeScreen
import cc.stkmn.shareparser.ui.localized
import cc.stkmn.shareparser.ui.SharedScreen
import cc.stkmn.shareparser.ui.ShareParserTheme

class MainActivity : ComponentActivity() {
    private val latestIntent = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashRecorder.install(this)
        val startupSettings = ProfileRepository(this).settings()
        AppLocale.apply(this, startupSettings.appLanguage)
        val pendingCrash = CrashRecorder.consumePending(this)
        latestIntent.value = if (pendingCrash && intent.action == Intent.ACTION_MAIN) {
            Intent(Intent.ACTION_VIEW, Uri.parse("shareparser://failure/crash"))
        } else {
            intent
        }
        setContent {
            ShareParserApp(
                startIntent = latestIntent.value,
                onIntentConsumed = ::clearIncomingIntent
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntent.value = intent
    }

    private fun clearIncomingIntent() {
        latestIntent.value = null
        setIntent(Intent())
    }

    companion object {
        const val ACTION_OPEN_PENDING_SHARE = "cc.stkmn.shareparser.OPEN_PENDING_SHARE"
        const val EXTRA_PENDING_SHARE_ID = "pending_share_id"
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data object AppearanceSettings : Screen
    data object AdditionalShareSettings : Screen
    data object LanguageSettings : Screen
    data object RegionalSettings : Screen
    data class Editor(
        val profile: Profile?,
        val sample: SharedPayload? = null,
        val highlightField: String? = null
    ) : Screen
    data class Shared(val payload: SharedPayload) : Screen
    data object Failure : Screen
}

private fun previousScreen(screen: Screen): Screen = when (screen) {
    Screen.RegionalSettings, Screen.LanguageSettings, Screen.AppearanceSettings, Screen.AdditionalShareSettings -> Screen.Settings
    Screen.Settings, is Screen.Editor, is Screen.Shared, Screen.Failure -> Screen.Home
    Screen.Home -> Screen.Home
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareParserApp(startIntent: Intent?, onIntentConsumed: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { ProfileRepository(context) }
    var appSettings by remember { mutableStateOf(repository.settings()) }
    val editorMode = remember { EditorModeStore(context) }
    val pendingShareStore = remember { PendingShareStore(context) }
    var profiles by remember { mutableStateOf(emptyList<Profile>()) }
    val profileScope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf<Screen>(if (startIntent?.isFailureLink() == true) Screen.Failure else Screen.Home) }
    var importError by remember { mutableStateOf<String?>(null) }
    var editorDirty by remember { mutableStateOf(false) }
    var editorExitRequest by remember { mutableIntStateOf(0) }
    var editorUndoRequest by remember { mutableIntStateOf(0) }
    var editorRedoRequest by remember { mutableIntStateOf(0) }
    var editorCanUndo by remember { mutableStateOf(false) }
    var editorCanRedo by remember { mutableStateOf(false) }

    fun requestBack() {
        if (screen is Screen.Editor && editorDirty) {
            editorExitRequest += 1
        } else {
            if (screen is Screen.Editor) editorMode.clear()
            screen = previousScreen(screen)
        }
    }

    suspend fun refreshProfiles() {
        profiles = withContext(Dispatchers.IO) { repository.readProfiles() }
    }

    LaunchedEffect(Unit) {
        try {
            refreshProfiles()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            importError = "Profile nicht lesbar. Die gespeicherten Daten bleiben erhalten."
        }
        ready = true
    }

    fun changeProfiles(operation: () -> Profile?) {
        if (busy) return
        busy = true
        profileScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) { operation() }
                refreshProfiles()
                if (imported != null && screen == Screen.Home) screen = Screen.Editor(imported)
                importError = null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: IllegalArgumentException) {
                importError = "Ungültiges Profil oder Datei größer als 4 MiB."
            } catch (_: Exception) {
                importError = "Profil konnte nicht gelesen oder gespeichert werden."
            } finally {
                busy = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) changeProfiles {
            val text = context.contentResolver.openInputStream(uri)?.use { readProfileImport(it) }
                ?: error("Datei konnte nicht gelesen werden")
            repository.import(text)
        }
    }

    if (!ready) return
    if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        androidx.compose.material3.CircularProgressIndicator()
    }
    LaunchedEffect(startIntent) {
        if (startIntent == null) return@LaunchedEffect
        when {
            startIntent.isFailureLink() -> screen = Screen.Failure
            startIntent.action == MainActivity.ACTION_OPEN_PENDING_SHARE -> {
                val id = startIntent.getStringExtra(MainActivity.EXTRA_PENDING_SHARE_ID).orEmpty()
                val payload = pendingShareStore.get(id)?.payload
                if (payload != null) {
                    val activeProfileId = editorMode.activeProfileId()
                    val currentEditor = screen as? Screen.Editor
                    screen = when {
                        activeProfileId != null && currentEditor != null -> currentEditor.copy(sample = payload, highlightField = null)
                        activeProfileId != null -> profiles.firstOrNull { it.id == activeProfileId }
                            ?.let { Screen.Editor(it, sample = payload) }
                            ?: if (profiles.isEmpty()) Screen.Editor(null, sample = payload) else Screen.Shared(payload)
                        profiles.isEmpty() -> Screen.Editor(null, sample = payload)
                        else -> Screen.Shared(payload)
                    }
                    pendingShareStore.remove(id)
                }
            }
            cc.stkmn.shareparser.BuildConfig.FULL_SHARE_TARGETS && startIntent.isExternalTarget() -> {
                val payload = startIntent.externalTargetPayload()
                if (payload != null) {
                    screen = if (profiles.isEmpty()) Screen.Editor(null, sample = payload) else Screen.Shared(payload)
                }
            }
        }
        onIntentConsumed()
    }

    BackHandler(enabled = screen !is Screen.Home) {
        requestBack()
    }

    ShareParserTheme(settings = appSettings) {
        Scaffold(
            topBar = {
                androidx.compose.material3.CenterAlignedTopAppBar(
                    title = {
                        Text(
                            localized(when (val current = screen) {
                                Screen.Home -> cc.stkmn.shareparser.BuildConfig.APP_VARIANT_TITLE
                                Screen.Settings -> "Einstellungen"
                                Screen.AppearanceSettings -> "Darstellung"
                                Screen.AdditionalShareSettings -> "Zusätzliche Teiloptionen"
                                Screen.LanguageSettings -> "App-Sprache"
                                Screen.RegionalSettings -> "Datum und Uhrzeit"
                                is Screen.Editor -> if (current.profile == null) "Profil erstellen" else "Profil bearbeiten"
                                is Screen.Shared -> "Geteilter Inhalt"
                                Screen.Failure -> "Fehlerbericht"
                            })
                        )
                    },
                    navigationIcon = {
                        if (screen !is Screen.Home) {
                            IconButton(onClick = { requestBack() }) {
                                Icon(Icons.Outlined.ArrowBack, "Zurück")
                            }
                        }
                    },
                    actions = {
                        if (screen is Screen.Editor) {
                            IconButton(
                                onClick = { editorUndoRequest += 1 },
                                enabled = editorCanUndo
                            ) {
                                Icon(Icons.Outlined.Undo, "Änderung rückgängig")
                            }
                            IconButton(
                                onClick = { editorRedoRequest += 1 },
                                enabled = editorCanRedo
                            ) {
                                Icon(Icons.Outlined.Redo, "Änderung wiederholen")
                            }
                        }
                        if (screen is Screen.Home) {
                            IconButton(onClick = { screen = Screen.Settings }) {
                                Icon(Icons.Outlined.Settings, "Einstellungen")
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                if (screen is Screen.Home) {
                    FloatingActionButton(onClick = { screen = Screen.Editor(null) }) {
                        Icon(Icons.Outlined.Add, "Profil erstellen")
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (val current = screen) {
                    Screen.Home -> HomeScreen(
                        profiles = profiles,
                        importError = importError,
                        onEdit = { screen = Screen.Editor(it) },
                        onCreate = { screen = Screen.Editor(null) },
                        onImport = { importLauncher.launch(arrayOf("application/json", "text/json", "text/plain")) },
                        onToggle = { profile, enabled ->
                            changeProfiles { repository.setEnabled(profile.id, enabled); null }
                        },
                        onDelete = { profile ->
                            changeProfiles { repository.delete(profile.id); null }
                        }
                    )
                    Screen.Settings -> SettingsHomeScreen(
                        repository = repository,
                        onRegionalSettings = { screen = Screen.RegionalSettings },
                        onLanguageSettings = { screen = Screen.LanguageSettings },
                        onAppearanceSettings = { screen = Screen.AppearanceSettings },
                        onAdditionalShareSettings = { screen = Screen.AdditionalShareSettings },
                        onSettingsChanged = { appSettings = it }
                    )
                    Screen.AppearanceSettings -> AppearanceSettingsScreen(
                        settings = appSettings,
                        onSettingsChanged = { changed ->
                            appSettings = changed
                            repository.saveSettings(changed)
                        }
                    )
                    Screen.AdditionalShareSettings -> AdditionalShareSettingsScreen(
                        repository = repository,
                        onSettingsChanged = { appSettings = it }
                    )
                    Screen.LanguageSettings -> LanguageSettingsScreen(
                        repository = repository,
                        onSettingsChanged = { appSettings = it }
                    )
                    Screen.RegionalSettings -> RegionalSettingsScreen(
                        repository = repository,
                        onSettingsChanged = { appSettings = it }
                    )
                    is Screen.Editor -> ProfileEditorScreen(
                        existing = current.profile,
                        sample = current.sample,
                        highlightField = current.highlightField,
                        repository = repository,
                        onSaved = {
                            editorMode.clear()
                            editorDirty = false
                            changeProfiles { null }
                            screen = Screen.Home
                        },
                        onDeleted = {
                            editorMode.clear()
                            editorDirty = false
                            changeProfiles { null }
                            screen = Screen.Home
                        },
                        exitRequest = editorExitRequest,
                        undoRequest = editorUndoRequest,
                        redoRequest = editorRedoRequest,
                        onDirtyChanged = { editorDirty = it },
                        onHistoryChanged = { canUndo, canRedo ->
                            editorCanUndo = canUndo
                            editorCanRedo = canRedo
                        },
                        onExitRequestHandled = { editorExitRequest = 0 },
                        onHistoryRequestHandled = {
                            editorUndoRequest = 0
                            editorRedoRequest = 0
                        },
                        onDiscarded = {
                            editorMode.clear()
                            editorDirty = false
                            screen = Screen.Home
                        }
                    )
                    is Screen.Shared -> SharedScreen(
                        payload = current.payload,
                        profiles = profiles,
                        repository = repository,
                        onEditProfile = { screen = Screen.Editor(it, sample = current.payload) },
                        onCreateFromSample = { screen = Screen.Editor(null, sample = current.payload) }
                    )
                    Screen.Failure -> {
                        val report = repository.lastFailure()
                        FailureScreen(
                            report = report,
                            profile = report?.profileId?.let { id -> profiles.firstOrNull { it.id == id } },
                            onEdit = { profile, field -> screen = Screen.Editor(profile, highlightField = field) }
                        )
                    }
                }
            }
        }
    }
}


private fun Intent.isExternalTarget(): Boolean {
    if (action != Intent.ACTION_VIEW) return false
    val scheme = data?.scheme?.lowercase().orEmpty()
    return scheme in setOf("http", "https", "geo", "tel", "mailto")
}

private fun Intent.externalTargetPayload(): cc.stkmn.shareparser.data.SharedPayload? {
    if (!isExternalTarget()) return null
    val value = data?.toString().orEmpty()
    if (value.isBlank()) return null
    val kind = when (data?.scheme?.lowercase()) {
        "http", "https" -> "web"
        "geo" -> "map"
        "tel" -> "phone"
        "mailto" -> "email"
        else -> return null
    }
    return cc.stkmn.shareparser.data.SharedPayload(
        text = value,
        mimeType = "text/uri-list",
        target = value,
        targetType = kind
    )
}

private fun Intent.isFailureLink(): Boolean =
    data?.scheme == "shareparser" && data?.host == "failure"

