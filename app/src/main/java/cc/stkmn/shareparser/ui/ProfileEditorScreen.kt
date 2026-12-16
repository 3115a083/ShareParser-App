package cc.stkmn.shareparser.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.Checkbox
import cc.stkmn.shareparser.data.ActionChainMode
import cc.stkmn.shareparser.engine.ActionChainRunner
import cc.stkmn.shareparser.engine.SafeRegex
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cc.stkmn.shareparser.ShareSourceAppCatalog
import cc.stkmn.shareparser.calendar.CalendarCatalog
import cc.stkmn.shareparser.data.ActionCondition
import cc.stkmn.shareparser.data.ActionConditionClause
import cc.stkmn.shareparser.data.ActionConditionMode
import cc.stkmn.shareparser.data.CalendarTargetMode
import cc.stkmn.shareparser.data.CaseMode
import cc.stkmn.shareparser.data.EditorModeStore
import cc.stkmn.shareparser.data.EmptyValuePolicy
import cc.stkmn.shareparser.data.ExtractorRule
import cc.stkmn.shareparser.data.InputSource
import cc.stkmn.shareparser.data.MatcherJoin
import cc.stkmn.shareparser.data.MatcherRule
import cc.stkmn.shareparser.data.MatcherValueMode
import cc.stkmn.shareparser.data.ParseDirection
import cc.stkmn.shareparser.data.ProcessingAction
import cc.stkmn.shareparser.data.Profile
import cc.stkmn.shareparser.data.ProfileRepository
import cc.stkmn.shareparser.data.SharedPayload
import cc.stkmn.shareparser.data.TextFileMode
import cc.stkmn.shareparser.data.TargetType
import cc.stkmn.shareparser.data.UrlOpenMode
import cc.stkmn.shareparser.data.ValueTransform
import cc.stkmn.shareparser.data.WebhookMode
import cc.stkmn.shareparser.engine.ActionConditionEvaluator
import cc.stkmn.shareparser.engine.GuidedRuleFactory
import cc.stkmn.shareparser.engine.ParserEngine
import cc.stkmn.shareparser.engine.TemplateEngine
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val reservedVariables = setOf(
    "input",
    "text",
    "subject",
    "source_app",
    "source_package",
    "file_name",
    "mime_type",
    "target",
    "target_type",
    "shared_address",
    "shared_web",
    "shared_phone",
    "shared_email"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProfileEditorScreen(
    existing: Profile?,
    sample: SharedPayload?,
    highlightField: String?,
    repository: ProfileRepository,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    exitRequest: Int = 0,
    undoRequest: Int = 0,
    redoRequest: Int = 0,
    onDirtyChanged: (Boolean) -> Unit = {},
    onHistoryChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
    onExitRequestHandled: () -> Unit = {},
    onHistoryRequestHandled: () -> Unit = {},
    onDiscarded: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val parser = remember { ParserEngine() }
    val navigationScope = rememberCoroutineScope()
    val editorListState = rememberLazyListState()
    val profileId = remember(existing?.id) { existing?.id ?: UUID.randomUUID().toString() }
    val editorModeStore = remember { EditorModeStore(context) }

    DisposableEffect(profileId) {
        editorModeStore.activate(profileId)
        onDispose { editorModeStore.clear(profileId) }
    }

    val initialActions = remember(existing?.id) {
        existing?.actions?.takeIf { it.isNotEmpty() } ?: listOf(defaultCalendarAction())
    }
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var enabled by remember(existing?.id) { mutableStateOf(existing?.enabled ?: true) }
    var parseDirection by remember(existing?.id) { mutableStateOf(existing?.parseDirection ?: ParseDirection.TOP_DOWN) }
    val matchers = remember(existing?.id) {
        mutableStateListOf<MatcherRule>().apply {
            addAll(existing?.matchers.orEmpty().map { matcher ->
                matcher.copy(variableKey = matcher.variableKey.lowercase())
            })
        }
    }
    val extractors = remember(existing?.id) {
        mutableStateListOf<ExtractorRule>().apply {
            addAll(existing?.extractors.orEmpty().map { rule ->
                rule.copy(
                    key = GuidedRuleFactory.sanitizeKey(rule.key),
                    sourceVariableKey = if (rule.sourceVariableKey.isBlank()) "" else GuidedRuleFactory.sanitizeKey(rule.sourceVariableKey)
                )
            })
        }
    }
    val actions = remember(existing?.id) { mutableStateListOf<ProcessingAction>().apply { addAll(initialActions) } }
    val initialProfile = remember(existing?.id, profileId) {
        Profile(
            id = profileId,
            name = existing?.name.orEmpty().trim(),
            enabled = existing?.enabled ?: true,
            matchers = existing?.matchers.orEmpty(),
            extractors = existing?.extractors.orEmpty(),
            actions = initialActions,
            parseDirection = existing?.parseDirection ?: ParseDirection.TOP_DOWN
        )
    }
    val undoStack = remember(existing?.id) { mutableStateListOf<Profile>() }
    val redoStack = remember(existing?.id) { mutableStateListOf<Profile>() }
    var lastObserved by remember(existing?.id) { mutableStateOf(initialProfile) }
    var restoringHistory by remember(existing?.id) { mutableStateOf(false) }
    var showExitDialog by remember(existing?.id) { mutableStateOf(false) }
    var exitValidationError by remember(existing?.id) { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember(existing?.id) { mutableStateOf(false) }

    var advanced by remember { mutableStateOf(false) }
    var advancedJson by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf("") }
    var addActionMenu by remember { mutableStateOf(false) }
    var customMatcher by remember { mutableStateOf("") }
    var variableMatcherExpanded by remember { mutableStateOf(false) }
    val selectedMatcherVariables = remember { mutableStateListOf<String>() }
    var variableMatcherMode by remember { mutableStateOf(MatcherValueMode.NOT_EMPTY) }
    var matcherPatternKind by remember { mutableStateOf("contains") }
    var matcherPatternValue by remember { mutableStateOf("") }
    var sourceAppMenu by remember { mutableStateOf(false) }
    var sourceAppsLoading by remember { mutableStateOf(false) }
    var sourceApps by remember(existing?.id) { mutableStateOf(emptyList<cc.stkmn.shareparser.ShareSourceApp>()) }
    var sourceAppNegated by remember(existing?.id) {
        mutableStateOf(existing?.matchers?.firstOrNull { it.variableKey == "source_package" }?.negate ?: false)
    }

    var subjectSelection by remember(sample?.subject) { mutableStateOf(TextFieldValue(sample?.subject.orEmpty())) }
    var bodySelection by remember(sample?.text) { mutableStateOf(TextFieldValue(sample?.text.orEmpty())) }
    var pendingSelection by remember { mutableStateOf<SelectionDraft?>(null) }
    var pendingCandidate by remember { mutableStateOf<GuidedRuleFactory.Candidate?>(null) }
    var variableName by remember { mutableStateOf("") }
    var variableRequired by remember { mutableStateOf(false) }
    var variableConflict by remember { mutableStateOf<VariableConflict?>(null) }
    val variableConflictQueue = remember { mutableStateListOf<VariableConflict>() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && pendingExport.isNotBlank()) {
            val content = pendingExport
            navigationScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                            ?: error("Datei konnte nicht geöffnet werden")
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    validationMessage = "Export fehlgeschlagen. Bitte Ziel und Speicherplatz prüfen."
                }
            }
        }
    }

    fun buildProfile() = Profile(
        id = profileId,
        name = name.trim(),
        enabled = enabled,
        matchers = matchers.toList(),
        extractors = extractors.toList(),
        actions = actions.toList(),
        parseDirection = parseDirection
    )

    fun restoreProfile(profile: Profile) {
        restoringHistory = true
        name = profile.name
        enabled = profile.enabled
        parseDirection = profile.parseDirection
        matchers.clear(); matchers.addAll(profile.matchers)
        extractors.clear(); extractors.addAll(profile.extractors)
        actions.clear(); actions.addAll(profile.actions)
    }

    fun validate(profile: Profile): String? {
        if (profile.name.isBlank()) return "Bitte einen Profilnamen eingeben."
        val keys = profile.extractors.map { it.key }
        if (keys.any { it.isBlank() }) return "Jede Variable braucht einen Namen."
        if (keys.any { key -> reservedVariables.any { it.equals(key, ignoreCase = true) } }) {
            return "Ein Variablenname ist bereits für eine eingebaute Variable reserviert."
        }
        if (keys.size != keys.map { it.lowercase() }.distinct().size) {
            return "Jeder Variablenname darf nur einmal vorkommen."
        }

        val variablesAvailableAtStep = reservedVariables.toMutableSet()
        profile.extractors.forEach { rule ->
            runCatching { Regex(rule.regex) }.getOrElse { return "Erkennungsregel für '${rule.key}' ist ungültig: ${it.message}" }
            if (rule.sourceVariableKey.isNotBlank() && rule.sourceVariableKey !in variablesAvailableAtStep) {
                return "Variable '${rule.key}' nutzt '${rule.sourceVariableKey}' als Quelle. Die Quellvariable muss vorher definiert sein."
            }
            variablesAvailableAtStep += rule.key
        }

        val available = reservedVariables + keys
        profile.matchers.forEach { matcher ->
            if (matcher.valueMode == MatcherValueMode.REGEX) {
                runCatching { Regex(matcher.regex) }.getOrElse { return "Ein Profilmerkmal ist ungültig: ${it.message}" }
            }
            if (matcher.variableKey.isNotBlank() && matcher.variableKey !in available) {
                return "Profilmerkmal verweist auf unbekannte Variable '${matcher.variableKey}'."
            }
        }
        profile.actions.forEach { action ->
            if (action is ProcessingAction.Chain) runCatching { ActionChainRunner.validate(action, profile.actions) }.exceptionOrNull()?.let { return it.message ?: "Ungültige Aktionskette." }
            actionTemplates(action).forEach { (field, template) ->
                val unknown = TemplateEngine.variables(template) - available.map { it.lowercase() }.toSet()
                if (unknown.isNotEmpty()) return "$field verwendet unbekannte Variable: ${unknown.joinToString()}"
            }
            val condition = ActionConditionEvaluator.condition(action)
            condition?.clauses?.forEach { clause ->
                if (clause.variableKey.lowercase() !in available.map { it.lowercase() }.toSet()) {
                    return "Bedingung für '${action.friendlyName}' verwendet unbekannte Variable '${clause.variableKey}'."
                }
                if (clause.mode == ActionConditionMode.REGEX && runCatching { Regex(clause.regex) }.isFailure) {
                    return "Bedingung für '${action.friendlyName}' enthält einen ungültigen Regex."
                }
            }
            val elseOf = ActionConditionEvaluator.elseOf(action)
            if (elseOf.isNotBlank()) {
                val parent = profile.actions.firstOrNull { it.id == elseOf }
                    ?: return "Sonst-Zweig '${action.friendlyName}' verweist auf eine nicht vorhandene Aktion."
                if (ActionConditionEvaluator.condition(parent) == null) {
                    return "Sonst-Zweig '${action.friendlyName}' braucht eine vorherige Aktion mit Bedingung."
                }
            }
        }
        if (profile.actions.isEmpty()) return "Mindestens eine Aktion hinzufügen."
        return null
    }

    fun uniqueVariableKey(base: String, skipIndex: Int? = null): String {
        val used = extractors.mapIndexedNotNull { index, rule ->
            rule.key.takeIf { index != skipIndex && it.isNotBlank() }?.lowercase()
        }.toSet()
        if (base.lowercase() !in used) return base
        var number = 2
        while (("${base}_${number}").lowercase() in used) number += 1
        return "${base}_${number}"
    }

    fun finishVariableConflict() {
        variableConflict = if (variableConflictQueue.isNotEmpty()) {
            variableConflictQueue.removeAt(0)
        } else {
            null
        }
    }

    fun renameVariableReferences(oldKey: String, newKey: String, sourceIndex: Int) {
        if (oldKey.isBlank() || oldKey == newKey) return
        for (i in matchers.indices) {
            if (matchers[i].variableKey.equals(oldKey, ignoreCase = true)) {
                val matcher = matchers[i]
                matchers[i] = matcher.copy(
                    variableKey = newKey,
                    friendlyText = when (matcher.valueMode) {
                        MatcherValueMode.EMPTY -> newKey + " ist leer"
                        MatcherValueMode.NOT_EMPTY -> newKey + " ist nicht leer"
                        MatcherValueMode.REGEX -> newKey + " erfüllt die Inhaltsprüfung"
                    }
                )
            }
        }
        for (i in (sourceIndex + 1) until extractors.size) {
            if (extractors[i].sourceVariableKey.equals(oldKey, ignoreCase = true)) {
                extractors[i] = extractors[i].copy(sourceVariableKey = newKey)
            }
        }
        for (i in actions.indices) {
            val condition = ActionConditionEvaluator.condition(actions[i]) ?: continue
            val clauses = condition.clauses.map { clause ->
                if (clause.variableKey.equals(oldKey, ignoreCase = true)) clause.copy(variableKey = newKey)
                else clause
            }
            actions[i] = ActionConditionEvaluator.withCondition(actions[i], condition.copy(clauses = clauses))
        }
    }

    fun applyExtractor(proposed: ExtractorRule, index: Int? = null) {
        val conflictIndex = extractors.indexOfFirst { it.key.equals(proposed.key, ignoreCase = true) }
            .takeIf { it >= 0 && it != index }
        if (proposed.key.isNotBlank() && conflictIndex != null) {
            val conflict = VariableConflict(proposed, index)
            if (variableConflict == null) variableConflict = conflict else variableConflictQueue += conflict
            return
        }
        if (index == null) {
            extractors += proposed
        } else if (index in extractors.indices) {
            val oldKey = extractors[index].key
            extractors[index] = proposed
            renameVariableReferences(oldKey, proposed.key, index)
        }
    }

    fun overwriteConflict(conflict: VariableConflict) {
        val target = extractors.indexOfFirst { it.key.equals(conflict.proposed.key, ignoreCase = true) }
        val source = conflict.index
        val oldKey = source?.takeIf { it in extractors.indices }?.let { extractors[it].key }.orEmpty()
        var finalIndex = source ?: target
        when {
            target < 0 && source == null -> {
                extractors += conflict.proposed
                finalIndex = extractors.lastIndex
            }
            target < 0 && source != null && source in extractors.indices -> extractors[source] = conflict.proposed
            source == null -> extractors[target] = conflict.proposed
            source == target -> extractors[source] = conflict.proposed
            source < target -> {
                extractors[source] = conflict.proposed
                extractors.removeAt(target)
                finalIndex = source
            }
            else -> {
                extractors.removeAt(target)
                val adjusted = source - 1
                if (adjusted in extractors.indices) {
                    extractors[adjusted] = conflict.proposed
                    finalIndex = adjusted
                }
            }
        }
        if (source != null) renameVariableReferences(oldKey, conflict.proposed.key, finalIndex.coerceAtLeast(0))
        finishVariableConflict()
    }

    fun incrementConflict(conflict: VariableConflict) {
        val changed = conflict.proposed.copy(key = uniqueVariableKey(conflict.proposed.key, conflict.index))
        if (conflict.index == null) {
            extractors += changed
        } else if (conflict.index in extractors.indices) {
            val oldKey = extractors[conflict.index].key
            extractors[conflict.index] = changed
            renameVariableReferences(oldKey, changed.key, conflict.index)
        }
        finishVariableConflict()
    }

    fun addCandidate(candidate: GuidedRuleFactory.Candidate) {
        if (variableName.isBlank()) return
        applyExtractor(GuidedRuleFactory.extractor(candidate, variableName, variableRequired))
        pendingCandidate = null
        variableName = ""
        variableRequired = false
    }

    fun addSelection(draft: SelectionDraft) {
        if (variableName.isBlank()) return
        applyExtractor(
            GuidedRuleFactory.extractorFromSelection(
                sourceText = draft.sourceText,
                selectionStart = draft.start,
                selectionEnd = draft.end,
                key = variableName,
                source = draft.source,
                required = variableRequired
            )
        )
        pendingSelection = null
        variableName = ""
        variableRequired = false
    }

    fun addMatcherSelection(sourceText: String, selection: TextRange) {
        if (selection.collapsed) return
        val matcher = GuidedRuleFactory.matcherFromSelection(sourceText, selection.start, selection.end)
        if (matcher.friendlyText.isNotBlank() && matchers.none { it.variableKey.isBlank() && it.regex == matcher.regex }) {
            matchers += matcher
        }
    }

    LaunchedEffect(advanced) {
        if (advanced) advancedJson = repository.export(buildProfile())
    }

    val currentDraft = buildProfile()
    LaunchedEffect(currentDraft) {
        onDirtyChanged(currentDraft != initialProfile)
        if (restoringHistory) {
            restoringHistory = false
            lastObserved = currentDraft
        } else if (currentDraft != lastObserved) {
            undoStack += lastObserved
            while (undoStack.size > 60) undoStack.removeAt(0)
            redoStack.clear()
            lastObserved = currentDraft
        }
        onHistoryChanged(undoStack.isNotEmpty(), redoStack.isNotEmpty())
    }

    LaunchedEffect(undoRequest, redoRequest) {
        when {
            undoRequest > 0 && undoStack.isNotEmpty() -> {
                redoStack += buildProfile()
                restoreProfile(undoStack.removeAt(undoStack.lastIndex))
                onHistoryChanged(undoStack.isNotEmpty(), redoStack.isNotEmpty())
            }
            redoRequest > 0 && redoStack.isNotEmpty() -> {
                undoStack += buildProfile()
                restoreProfile(redoStack.removeAt(redoStack.lastIndex))
                onHistoryChanged(undoStack.isNotEmpty(), redoStack.isNotEmpty())
            }
        }
        if (undoRequest > 0 || redoRequest > 0) onHistoryRequestHandled()
    }

    LaunchedEffect(exitRequest) {
        if (exitRequest > 0) {
            if (buildProfile() == initialProfile) onDiscarded() else showExitDialog = true
            onExitRequestHandled()
        }
    }

    var writing by remember { mutableStateOf(false) }
    fun writeProfile(operation: () -> Unit, done: () -> Unit) {
        if (writing) return
        writing = true
        navigationScope.launch {
            try {
                withContext(Dispatchers.IO) { operation() }
                done()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val message = "Profiländerung fehlgeschlagen. Bitte Speicher und Profildaten prüfen."
                validationMessage = message
                exitValidationError = message
                showDeleteDialog = false
            } finally {
                writing = false
            }
        }
    }

    if (showDeleteDialog && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Profil löschen?") },
            text = { Text("Das Profil '${existing.name}' wird dauerhaft gelöscht.") },
            confirmButton = {
                Button(onClick = {
                    writeProfile({ repository.delete(existing.id) }) {
                        showDeleteDialog = false
                        onDeleted()
                    }
                }) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    if (writing) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        androidx.compose.material3.CircularProgressIndicator()
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false; exitValidationError = null },
            title = { Text("Ungespeicherte Änderungen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Möchtest du die Änderungen am Profil anwenden oder verwerfen?")
                    exitValidationError?.let { error ->
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Korrigiere den Fehler und tippe anschließend erneut auf Anwenden. Das Fenster bleibt geöffnet, bis die Änderungen wirklich gespeichert wurden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val profile = buildProfile()
                    val error = validate(profile)
                    if (error == null) {
                        writeProfile({ repository.save(profile) }) {
                            exitValidationError = null
                            showExitDialog = false
                            onSaved()
                        }
                    } else {
                        validationMessage = error
                        exitValidationError = error
                    }
                }) { Text("Anwenden") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showExitDialog = false; exitValidationError = null }) { Text("Abbrechen") }
                    TextButton(onClick = {
                        showExitDialog = false
                        onDiscarded()
                    }) { Text("Verwerfen") }
                }
            }
        )
    }


    variableConflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = { finishVariableConflict() },
            title = { Text("Variable bereits vorhanden") },
            text = {
                Text("Die Variable '${conflict.proposed.key}' existiert bereits. Wähle, wie ShareParser fortfahren soll.")
            },
            confirmButton = {
                TextButton(onClick = { overwriteConflict(conflict) }) { Text("Überschreiben") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { incrementConflict(conflict) }) { Text("Mit Nummer speichern") }
                    TextButton(onClick = { finishVariableConflict() }) { Text("Verwerfen") }
                }
            }
        )
    }

    pendingCandidate?.let { candidate ->
        VariableDialog(
            title = "„${candidate.value.take(48)}“ als Variable",
            suggestedName = if (candidate.suggestedKey in reservedVariables) "${candidate.suggestedKey}_part" else candidate.suggestedKey,
            currentName = variableName,
            required = variableRequired,
            onNameChange = { variableName = it },
            onRequiredChange = { variableRequired = it },
            onConfirm = { addCandidate(candidate) },
            onDismiss = { pendingCandidate = null; variableName = ""; variableRequired = false }
        )
    }
    pendingSelection?.let { draft ->
        VariableDialog(
            title = "Markierten Text als Variable verwenden",
            suggestedName = "field${extractors.size + 1}",
            currentName = variableName,
            required = variableRequired,
            onNameChange = { variableName = it },
            onRequiredChange = { variableRequired = it },
            onConfirm = { addSelection(draft) },
            onDismiss = { pendingSelection = null; variableName = ""; variableRequired = false }
        )
    }

    val previewExtractors = extractors.toList()
    val actionPreviewValues by produceState<Map<String, String>>(emptyMap(), sample, previewExtractors, parseDirection) {
        value = withContext(Dispatchers.Default) {
            sample?.let { currentSample -> runCatching {
                parser.extract(currentSample, Profile("preview", "preview", extractors = previewExtractors, parseDirection = parseDirection))
            }.getOrNull() }.orEmpty()
        }
    }
    val sampleCandidates by produceState<List<GuidedRuleFactory.Candidate>>(emptyList(), sample) {
        value = withContext(Dispatchers.Default) {
            sample?.let { GuidedRuleFactory.candidates(it).filter { candidate -> candidate.source != InputSource.SUBJECT }.take(40) }.orEmpty()
        }
    }
    val recognitionIndex = 6 + if (highlightField != null) 1 else 0
    val sampleRecognitionCount = if (sample == null) 0 else {
        (if (sample.fileName.isNotBlank()) 1 else 0) +
            (if (sample.subject.isNotBlank()) 1 else 0) +
            3
    }
    val variableMatcherItemCount = if (extractors.any { it.key.isNotBlank() }) 1 else 0
    val activeMatcherItemCount = if (matchers.isNotEmpty()) 1 + matchers.size else 1
    val recognitionLayoutExtras = 2 + if (sample != null) 1 else 0
    val recognitionEndIndex = recognitionIndex + 6 + recognitionLayoutExtras +
        sampleRecognitionCount + variableMatcherItemCount + activeMatcherItemCount
    val exampleIndex = recognitionEndIndex
    val variablesIndex = if (sample != null) {
        exampleIndex + 1 + 1 + sampleCandidates.size
    } else {
        recognitionEndIndex
    }
    val actionsIndex = variablesIndex + 1 + extractors.size
    var navigationTarget by remember { mutableStateOf<String?>(null) }
    var navigationPosition by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var navigationJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val activeEditorSection by remember(editorListState, exampleIndex, variablesIndex, actionsIndex, sample, navigationTarget, navigationPosition) {
        derivedStateOf {
            val position = editorListState.firstVisibleItemIndex to editorListState.firstVisibleItemScrollOffset
            val selectedByClick = navigationTarget?.takeIf { navigationPosition == null || navigationPosition == position }
            selectedByClick ?: when {
                !editorListState.canScrollForward && editorListState.layoutInfo.visibleItemsInfo.any { it.index >= actionsIndex } -> "actions"
                position.first >= actionsIndex -> "actions"
                position.first >= (if (sample != null) exampleIndex else variablesIndex) -> "variables"
                else -> "recognition"
            }
        }
    }
    LaunchedEffect(editorListState) {
        editorListState.interactionSource.interactions.collect { interaction ->
            if (interaction is androidx.compose.foundation.interaction.DragInteraction.Start) {
                navigationJob?.cancel()
                navigationTarget = null
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("recognition", "Erkennung", recognitionIndex),
                    Triple("variables", "Variablen", if (sample != null) exampleIndex else variablesIndex),
                    Triple("actions", "Aktionen", actionsIndex)
                ).forEach { (key, label, index) ->
                    FilterChip(
                        modifier = Modifier.weight(1f), selected = activeEditorSection == key,
                        onClick = {
                            navigationJob?.cancel()
                            navigationTarget = key
                            navigationPosition = null
                            navigationJob = navigationScope.launch {
                                editorListState.animateScrollToItem(index)
                                navigationPosition = editorListState.firstVisibleItemIndex to editorListState.firstVisibleItemScrollOffset
                            }
                        },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = editorListState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(0.dp)) }
        item {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Share, null)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Bearbeitungsmodus aktiv", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Neue Nachrichten oder Textdateien, die du jetzt an ShareParser teilst, werden direkt als Beispiel in dieses Profil geladen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (highlightField != null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Fehlerstelle hervorgehoben", fontWeight = FontWeight.SemiBold)
                            Text(highlightField, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item { EditorSectionHeader("Profil") }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Profilname") },
                placeholder = { Text("z. B. FairEmail Termin") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(enabled, { enabled = it })
                Spacer(Modifier.width(10.dp))
                Text(if (enabled) "Profil aktiv" else "Profil deaktiviert")
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Parsing-Reihenfolge", fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(parseDirection == ParseDirection.TOP_DOWN, { parseDirection = ParseDirection.TOP_DOWN })
                    Text("Von oben nach unten")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(parseDirection == ParseDirection.BOTTOM_UP, { parseDirection = ParseDirection.BOTTOM_UP })
                    Text("Von unten nach oben")
                }
                Text(
                    if (parseDirection == ParseDirection.BOTTOM_UP)
                        "Nimmt bei mehrfach vorkommenden Feldern den letzten Treffer. Sinnvoll, wenn die ursprüngliche Mail unter einer Antwort oder Weiterleitung steht."
                    else "Nimmt bei mehrfach vorkommenden Feldern den ersten Treffer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            EditorSectionHeader("Profil erkennen")
        }
        item {
            Text(
                "Kombiniere feste Textteile, teilende App und Variablen. Ab dem zweiten Merkmal kannst du UND oder ODER wählen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Text("Filter-Bausteine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        item {
            val activeAppMatcher = matchers.firstOrNull { it.variableKey == "source_package" }
            val selectedSourceApps by produceState<List<cc.stkmn.shareparser.ShareSourceApp>>(emptyList(), activeAppMatcher, sourceApps) {
                value = withContext(Dispatchers.Default) {
                    activeAppMatcher?.let { matcher -> sourceApps.filter { app -> runCatching {
                        SafeRegex(matcher.regex).matches(app.packageName)
                    }.getOrDefault(false) } }.orEmpty()
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Teilende App", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Optional. Wähle eine installierte App und ob geteilte Inhalte von dieser App stammen sollen oder nicht.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = !sourceAppNegated,
                            onClick = {
                                sourceAppNegated = false
                                val currentIndex = matchers.indexOfFirst { it.variableKey == "source_package" }
                                if (currentIndex >= 0) {
                                    val current = matchers[currentIndex]
                                    matchers[currentIndex] = current.copy(
                                        negate = false,
                                        friendlyText = current.friendlyText.replace("ist nicht ", "ist ")
                                    )
                                }
                            }
                        )
                        Text("Ist")
                        Spacer(Modifier.width(12.dp))
                        RadioButton(
                            selected = sourceAppNegated,
                            onClick = {
                                sourceAppNegated = true
                                val currentIndex = matchers.indexOfFirst { it.variableKey == "source_package" }
                                if (currentIndex >= 0) {
                                    val current = matchers[currentIndex]
                                    matchers[currentIndex] = current.copy(
                                        negate = true,
                                        friendlyText = if ("ist nicht " in current.friendlyText) current.friendlyText
                                            else current.friendlyText.replace("ist ", "ist nicht ")
                                    )
                                }
                            }
                        )
                        Text("Ist nicht")
                    }
                    OutlinedButton(
                        onClick = {
                            sourceAppMenu = true
                            if (sourceApps.isEmpty() && !sourceAppsLoading) {
                                sourceAppsLoading = true
                                navigationScope.launch {
                                    sourceApps = withContext(Dispatchers.IO) {
                                        ShareSourceAppCatalog.list(
                                            context,
                                            includePackage = sample?.sourcePackage.orEmpty(),
                                            includeLabel = sample?.sourceApp.orEmpty()
                                        )
                                    }
                                    sourceAppsLoading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                sourceAppsLoading -> "Apps werden geladen…"
                                selectedSourceApps.isNotEmpty() -> selectedSourceApps.joinToString(", ") { it.label }
                                activeAppMatcher != null -> activeAppMatcher.friendlyText
                                    .removePrefix("Teilende App ist nicht ")
                                    .removePrefix("Teilende App ist ")
                                else -> "Apps auswählen"
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = sourceAppMenu, onDismissRequest = { sourceAppMenu = false }) {
                        sourceApps.forEach { app ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(app.label)
                                        MaterialText(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    val join = activeAppMatcher?.join ?: MatcherJoin.AND
                                    val current = selectedSourceApps.map { it.packageName }.toMutableSet()
                                    if (app.packageName in current) current.remove(app.packageName) else current.add(app.packageName)
                                    matchers.removeAll { it.variableKey == "source_package" }
                                    if (current.isNotEmpty()) {
                                        val chosen = sourceApps.filter { it.packageName in current }
                                        val regex = current.joinToString(
                                            prefix = "^(?:",
                                            postfix = ")$",
                                            separator = "|"
                                        ) { Regex.escape(it) }
                                        matchers += MatcherRule(
                                            regex = regex,
                                            ignoreCase = false,
                                            friendlyText = "Teilende App " +
                                                (if (sourceAppNegated) "ist nicht " else "ist ") +
                                                chosen.joinToString(" oder ") { it.label },
                                            variableKey = "source_package",
                                            join = join,
                                            valueMode = MatcherValueMode.REGEX,
                                            negate = sourceAppNegated
                                        )
                                    }
                                }
                            )
                        }
                    }
                    if (selectedSourceApps.isNotEmpty()) {
                        selectedSourceApps.forEach { selectedApp ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(selectedApp.label, fontWeight = FontWeight.SemiBold)
                                    MaterialText(
                                        text = selectedApp.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val join = activeAppMatcher?.join ?: MatcherJoin.AND
                                        val current = selectedSourceApps.map { it.packageName }
                                            .filterNot { it == selectedApp.packageName }
                                            .toSet()
                                        matchers.removeAll { it.variableKey == "source_package" }
                                        if (current.isNotEmpty()) {
                                            val chosen = sourceApps.filter { it.packageName in current }
                                            val regex = current.joinToString(
                                                prefix = "^(?:",
                                                postfix = ")$",
                                                separator = "|"
                                            ) { Regex.escape(it) }
                                            matchers += MatcherRule(
                                                regex = regex,
                                                ignoreCase = false,
                                                friendlyText = "Teilende App " +
                                                    (if (sourceAppNegated) "ist nicht " else "ist ") +
                                                    chosen.joinToString(" oder ") { it.label },
                                                variableKey = "source_package",
                                                join = join,
                                                valueMode = MatcherValueMode.REGEX,
                                                negate = sourceAppNegated
                                            )
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.Delete, "App aus Auswahl entfernen")
                                }
                            }
                        }
                    }
                    if (activeAppMatcher != null) {
                        TextButton(onClick = { matchers.remove(activeAppMatcher) }) {
                            Text("App-Filter entfernen")
                        }
                    }
                }
            }
        }

        if (extractors.any { it.key.isNotBlank() }) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { variableMatcherExpanded = !variableMatcherExpanded }
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Variablen als Profilmerkmal", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Wähle bei Bedarf eine oder mehrere Variablen und lege fest, was geprüft werden soll.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(
                                if (variableMatcherExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                null
                            )
                        }
                        if (variableMatcherExpanded) {
                            Text("Variablen auswählen", fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(extractors.filter { it.key.isNotBlank() }, key = { it.id }) { rule ->
                                    val selected = rule.key in selectedMatcherVariables
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (selected) selectedMatcherVariables.remove(rule.key)
                                            else selectedMatcherVariables.add(rule.key)
                                        },
                                        label = { Text(variableLabel(rule.key)) }
                                    )
                                }
                            }

                            Text("Prüfung", fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(variableMatcherMode == MatcherValueMode.EMPTY, { variableMatcherMode = MatcherValueMode.EMPTY })
                                Text("Ist leer")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(variableMatcherMode == MatcherValueMode.NOT_EMPTY, { variableMatcherMode = MatcherValueMode.NOT_EMPTY })
                                Text("Ist nicht leer")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(variableMatcherMode == MatcherValueMode.REGEX, { variableMatcherMode = MatcherValueMode.REGEX })
                                Text("Inhalt prüfen")
                            }

                            if (variableMatcherMode == MatcherValueMode.REGEX) {
                                Text(
                                    "Du musst keinen Regex schreiben. Wähle zuerst die Art der Prüfung und gib anschließend nur den Vergleichswert ein.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item { FilterChip(matcherPatternKind == "contains", { matcherPatternKind = "contains" }, label = { Text("Enthält") }) }
                                    item { FilterChip(matcherPatternKind == "starts", { matcherPatternKind = "starts" }, label = { Text("Beginnt mit") }) }
                                    item { FilterChip(matcherPatternKind == "ends", { matcherPatternKind = "ends" }, label = { Text("Endet mit") }) }
                                    item { FilterChip(matcherPatternKind == "exact", { matcherPatternKind = "exact" }, label = { Text("Exakt") }) }
                                    item { FilterChip(matcherPatternKind == "digits", { matcherPatternKind = "digits" }, label = { Text("Nur Ziffern") }) }
                                    item { FilterChip(matcherPatternKind == "digit_count", { matcherPatternKind = "digit_count" }, label = { Text("Anzahl Ziffern") }) }
                                    item { FilterChip(matcherPatternKind == "custom", { matcherPatternKind = "custom" }, label = { Text("Eigener Regex") }) }
                                }
                                if (matcherPatternKind != "digits") {
                                    OutlinedTextField(
                                        value = matcherPatternValue,
                                        onValueChange = { matcherPatternValue = it },
                                        label = {
                                            Text(
                                                if (matcherPatternKind == "digit_count") "Anzahl der Ziffern"
                                                else if (matcherPatternKind == "custom") "Regex"
                                                else "Vergleichswert"
                                            )
                                        },
                                        supportingText = {
                                            Text(
                                                when (matcherPatternKind) {
                                                    "contains" -> "Beispiel: ABC findet jeden Inhalt, der ABC enthält."
                                                    "starts" -> "Der Inhalt muss mit diesem Text beginnen."
                                                    "ends" -> "Der Inhalt muss mit diesem Text enden."
                                                    "exact" -> "Der komplette Inhalt muss exakt übereinstimmen."
                                                    "digit_count" -> "Beispiel: 5 für eine fünfstellige PLZ."
                                                    "custom" -> "Für Sonderfälle. Regex wird vor dem Speichern geprüft."
                                                    else -> ""
                                                }
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = matcherPatternKind != "custom"
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val regex = when (matcherPatternKind) {
                                        "contains" -> Regex.escape(matcherPatternValue)
                                        "starts" -> "^" + Regex.escape(matcherPatternValue)
                                        "ends" -> Regex.escape(matcherPatternValue) + "$"
                                        "exact" -> "^" + Regex.escape(matcherPatternValue) + "$"
                                        "digits" -> "^\\d+$"
                                        "digit_count" -> matcherPatternValue.toIntOrNull()?.takeIf { it in 1..50 }?.let { "^\\d{" + it + "}$" }.orEmpty()
                                        "custom" -> matcherPatternValue
                                        else -> ""
                                    }
                                    val validRegex = variableMatcherMode != MatcherValueMode.REGEX ||
                                        (regex.isNotBlank() && runCatching { Regex(regex) }.isSuccess)
                                    if (selectedMatcherVariables.isNotEmpty() && validRegex) {
                                        selectedMatcherVariables.toList().forEach { key ->
                                            val oldJoin = matchers.firstOrNull { it.variableKey == key }?.join ?: MatcherJoin.AND
                                            matchers.removeAll { it.variableKey == key }
                                            val text = when (variableMatcherMode) {
                                                MatcherValueMode.EMPTY -> key + " ist leer"
                                                MatcherValueMode.NOT_EMPTY -> key + " ist nicht leer"
                                                MatcherValueMode.REGEX -> key + " erfüllt die Inhaltsprüfung"
                                            }
                                            matchers += MatcherRule(
                                                regex = if (variableMatcherMode == MatcherValueMode.REGEX) regex else "",
                                                ignoreCase = true,
                                                friendlyText = text,
                                                variableKey = key,
                                                join = oldJoin,
                                                valueMode = variableMatcherMode
                                            )
                                        }
                                        selectedMatcherVariables.clear()
                                    } else if (!validRegex) {
                                        validationMessage = "Die gewählte Inhaltsprüfung ist noch unvollständig oder der Regex ist ungültig."
                                    }
                                },
                                enabled = selectedMatcherVariables.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Prüfung übernehmen") }
                        }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fester Text", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Optional. Verwende einen möglichst stabilen Textteil, der in allen passenden Beispielen vorkommt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customMatcher,
                        onValueChange = { customMatcher = it },
                        label = { Text("Textmerkmal") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (customMatcher.isNotBlank()) {
                                matchers += GuidedRuleFactory.matcherFromText(customMatcher)
                                customMatcher = ""
                            }
                        },
                        enabled = customMatcher.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Merkmal hinzufügen") }
                }
            }
        }
        if (sample != null) {
            item {
                Text("Vorschläge aus aktuellem Beispiel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (sample.fileName.isNotBlank()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val fileActive = matchers.any { it.variableKey == "file_name" && it.regex == Regex.escape(sample.fileName) }
                        FilterChip(
                            selected = fileActive,
                            onClick = {
                                if (fileActive) matchers.removeAll { it.variableKey == "file_name" && it.regex == Regex.escape(sample.fileName) }
                                else matchers += MatcherRule(
                                    regex = Regex.escape(sample.fileName),
                                    friendlyText = "Dateiname ${sample.fileName}",
                                    variableKey = "file_name"
                                )
                            },
                            label = { Text("Datei: ${sample.fileName.take(32)}") }
                        )
                        val mimeActive = matchers.any { it.variableKey == "mime_type" && it.regex == Regex.escape(sample.mimeType) }
                        FilterChip(
                            selected = mimeActive,
                            onClick = {
                                if (mimeActive) matchers.removeAll { it.variableKey == "mime_type" && it.regex == Regex.escape(sample.mimeType) }
                                else matchers += MatcherRule(
                                    regex = Regex.escape(sample.mimeType),
                                    friendlyText = "Dateityp ${sample.mimeType}",
                                    variableKey = "mime_type"
                                )
                            },
                            label = { Text(sample.mimeType) }
                        )
                    }
                }
            }
            if (sample.subject.isNotBlank()) {
                item {
                    SelectionSourceCard(
                        title = "Betreff",
                        fixedText = sample.subject,
                        value = subjectSelection,
                        source = InputSource.SUBJECT,
                        extractors = extractors,
                        onValueChange = { subjectSelection = it.copy(text = sample.subject) },
                        onVariable = {
                            val s = subjectSelection.selection
                            if (!s.collapsed) {
                                variableName = "field${extractors.size + 1}"
                                pendingSelection = SelectionDraft(sample.subject, s.start, s.end, InputSource.SUBJECT)
                            }
                        },
                        onMatcher = { addMatcherSelection(sample.subject, subjectSelection.selection) }
                    )
                }
            }
            item {
                SelectionSourceCard(
                    title = if (sample.fileName.isBlank()) "Nachrichtentext" else "Dateiinhalt",
                    fixedText = sample.text,
                    value = bodySelection,
                    source = InputSource.TEXT,
                    extractors = extractors,
                    onValueChange = { bodySelection = it.copy(text = sample.text) },
                    onVariable = {
                        val s = bodySelection.selection
                        if (!s.collapsed) {
                            variableName = "field${extractors.size + 1}"
                            pendingSelection = SelectionDraft(sample.text, s.start, s.end, InputSource.TEXT)
                        }
                    },
                    onMatcher = { addMatcherSelection(sample.text, bodySelection.selection) }
                )
            }
            item { Text("Automatische Vorschläge", style = MaterialTheme.typography.labelLarge) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GuidedRuleFactory.suggestedMatchers(sample)) { suggestion ->
                        val regex = Regex.escape(suggestion)
                        val active = matchers.any { it.variableKey.isBlank() && it.regex == regex }
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active) matchers.removeAll { it.variableKey.isBlank() && it.regex == regex }
                                else matchers += GuidedRuleFactory.matcherFromText(suggestion)
                            },
                            label = { Text(suggestion.take(36)) }
                        )
                    }
                }
            }
        }

        item { HorizontalDivider() }
        item {
            Text("Angewendete Filter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (matchers.isNotEmpty()) {
            item { Text("Aktive Merkmale", style = MaterialTheme.typography.labelLarge) }
            itemsIndexed(matchers, key = { index, matcher -> matcher.variableKey + "-" + matcher.regex + "-" + matcher.valueMode + "-" + index }) { index, matcher ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (index > 0) {
                            OutlinedButton(
                                onClick = {
                                    val currentIndex = matchers.indexOf(matcher)
                                    if (currentIndex >= 0) {
                                        matchers[currentIndex] = matcher.copy(
                                            join = if (matcher.join == MatcherJoin.AND) MatcherJoin.OR else MatcherJoin.AND
                                        )
                                    }
                                }
                            ) { Text(if (matcher.join == MatcherJoin.AND) "UND" else "ODER") }
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(matcher.friendlyText.ifBlank { matcher.regex }, modifier = Modifier.weight(1f))
                        IconButton(onClick = { matchers.remove(matcher) }) {
                            Icon(Icons.Outlined.Delete, "Merkmal entfernen")
                        }
                    }
                }
            }
        } else {
            item { Text("Noch kein Merkmal. Ohne Merkmale dient dieses Profil nur als Fallback.", style = MaterialTheme.typography.bodySmall) }
        }

        if (sample != null) {
            item {
                EditorSectionHeader(
                    "Variablen aus dem Beispiel",
                    Modifier
                )
            }
            item { Text("Markiere einen veränderlichen Wert oben und tippe auf „Als Variable“. Bereits definierte Variablen werden im Beispiel farbig markiert. Beispielwerte lassen sich kopieren und anschließend in Umwandlungen verwenden.") }
            items(sampleCandidates) { candidate ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(candidate.label, fontWeight = FontWeight.SemiBold)
                            Text(
                                candidate.value,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.clickable { clipboard.setText(AnnotatedString(candidate.value)) }
                            )
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(candidate.value)) }) {
                            Icon(Icons.Outlined.ContentCopy, "Beispielwert kopieren")
                        }
                        OutlinedButton(onClick = {
                            variableName = if (candidate.suggestedKey in reservedVariables) "${candidate.suggestedKey}_part" else candidate.suggestedKey
                            pendingCandidate = candidate
                        }) { Text("Variable") }
                    }
                }
            }
        }

        item {
            EditorSectionHeader("Variablen") {
                TextButton(onClick = {
                    applyExtractor(ExtractorRule(key = "", regex = "(.+)", required = false))
                }) {
                    Icon(Icons.Outlined.Add, null)
                    Text("Manuell")
                }
            }
        }
        items(extractors, key = { it.id }) { rule ->
            val index = extractors.indexOfFirst { it.id == rule.id }
            val previewRules = if (index >= 0) extractors.take(index + 1) else listOf(rule)
            val availableSourceVariables = buildList {
                addAll(reservedVariables)
                if (index > 0) addAll(extractors.take(index).map { it.key }.filter { it.isNotBlank() })
            }.distinct()
            ExtractorCard(
                rule = rule,
                sample = sample,
                parser = parser,
                parseDirection = parseDirection,
                previewRules = previewRules,
                availableSourceVariables = availableSourceVariables,
                highlighted = highlightField == rule.key,
                advanced = advanced,
                onChange = { changed ->
                    if (index >= 0) applyExtractor(changed, index)
                },
                onSplit = { keys, separator ->
                    if (index >= 0 && rule.key.isNotBlank() && keys.size >= 2) {
                        val splitRegex = if (separator.isBlank()) {
                            buildString {
                                append("^\\s*")
                                keys.indices.forEach { childIndex ->
                                    if (childIndex == keys.lastIndex) append("(.+?)\\s*$")
                                    else append("(\\S+)\\s+")
                                }
                            }
                        } else {
                            val escaped = Regex.escape(separator)
                            buildString {
                                append("^\\s*")
                                keys.indices.forEach { childIndex ->
                                    if (childIndex == keys.lastIndex) append("(.+?)\\s*$")
                                    else append("(.*?)\\s*").append(escaped).append("\\s*")
                                }
                            }
                        }
                        keys.forEachIndexed { childIndex, key ->
                            applyExtractor(
                                ExtractorRule(
                                    key = key,
                                    regex = splitRegex,
                                    group = childIndex + 1,
                                    required = rule.required,
                                    sourceVariableKey = rule.key,
                                    transforms = listOf(ValueTransform.Trim)
                                )
                            )
                        }
                    }
                },
                onDelete = {
                    if (index >= 0) {
                        val key = extractors[index].key
                        extractors.removeAt(index)
                        matchers.removeAll { it.variableKey == key }
                        for (i in extractors.indices) {
                            if (extractors[i].sourceVariableKey == key) {
                                extractors[i] = extractors[i].copy(sourceVariableKey = "")
                            }
                        }
                    }
                }
            )
        }

        item {
            EditorSectionHeader("Aktionen") {
                Column {
                    TextButton(onClick = { addActionMenu = true }) {
                        Icon(Icons.Outlined.Add, null)
                        Text("Aktion")
                    }
                    DropdownMenu(expanded = addActionMenu, onDismissRequest = { addActionMenu = false }) {
                        DropdownMenuItem(text = { Text("Kalendereintrag") }, onClick = { actions += defaultCalendarAction(); addActionMenu = false })
                        DropdownMenuItem(text = { Text("URL öffnen") }, onClick = { actions += defaultUrlAction(); addActionMenu = false })
                        DropdownMenuItem(text = { Text("Text oder Textdatei") }, onClick = { actions += defaultShareAction(); addActionMenu = false })
                        DropdownMenuItem(text = { Text("Ziel öffnen") }, onClick = { actions += defaultTargetAction(); addActionMenu = false })
                        DropdownMenuItem(text = { Text("Aktionskette") }, onClick = { actions += ProcessingAction.Chain(UUID.randomUUID().toString(), "Aktionskette"); addActionMenu = false })
                        DropdownMenuItem(text = { Text("Webhook") }, onClick = { actions += defaultWebhookAction(); addActionMenu = false })
                    }
                }
            }
        }
        item {
            Text(
                "Die Reihenfolge bestimmt auch die Auswahl beim Teilen. Benachrichtigungen zeigen die ersten 3 Aktionen, das Overlay die ersten 4. In der App bleibt die vollständige Liste verfügbar.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        val variables = listOf("subject", "text", "input", "source_app", "source_package", "file_name", "mime_type", "target", "target_type", "shared_address", "shared_web", "shared_phone", "shared_email") + extractors.map { it.key.lowercase() }.filter { it.isNotBlank() }
        items(actions, key = { it.id }) { action ->
            val index = actions.indexOfFirst { it.id == action.id }
            ActionEditorCard(
                action = action,
                position = index + 1,
                allActions = actions.toList(),
                variables = variables,
                previewValues = actionPreviewValues,
                highlighted = highlightField?.startsWith(actionHighlightPrefix(action)) == true || highlightField == action.id,
                canMoveUp = index > 0,
                canMoveDown = index >= 0 && index < actions.lastIndex,
                onMoveUp = {
                    if (index > 0) {
                        val previous = actions[index - 1]
                        actions[index - 1] = actions[index]
                        actions[index] = previous
                    }
                },
                onMoveDown = {
                    if (index >= 0 && index < actions.lastIndex) {
                        val next = actions[index + 1]
                        actions[index + 1] = actions[index]
                        actions[index] = next
                    }
                },
                onChange = { changed -> if (index >= 0) actions[index] = changed },
                onAddElse = {
                    if (actions.none { ActionConditionEvaluator.elseOf(it) == action.id }) {
                        actions += duplicateAsElse(action)
                    }
                },
                onDuplicate = { actions.add(index + 1, duplicateAction(action)) },
                onDelete = { if (index >= 0) actions.removeAt(index) }
            )
        }

        item { ProfileChecksPanel(buildProfile(), sample, existing != null) }

        item { HorizontalDivider() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(advanced, { advanced = it })
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Erweiterter Modus")
                    Text("Zeigt Regex-Details und erlaubt direkte Bearbeitung des Profil-JSON.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (advanced) {
            item {
                OutlinedTextField(
                    value = advancedJson,
                    onValueChange = { advancedJson = it },
                    label = { Text("Profil-JSON") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 10
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val decoded = repository.decodeBundle(advancedJson).copy(id = profileId)
                            validate(decoded)?.let { error(it) }
                            restoreProfile(decoded)
                        }.onSuccess {
                            validationMessage = "JSON übernommen. Speichere das Profil, um die Änderungen anzuwenden."
                        }.onFailure { validationMessage = "JSON konnte nicht angewendet werden: ${it.message}" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("JSON anwenden") }
            }
        }

        validationMessage?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        item {
            Button(
                onClick = {
                    val profile = buildProfile()
                    val error = validate(profile)
                    if (error == null) {
                        writeProfile({ repository.save(profile) }, onSaved)
                    } else validationMessage = error
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Profil speichern") }
        }
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth().widthIn(max = 620.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(repository.export(buildProfile()))) },
                        modifier = Modifier.width(188.dp).height(52.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null)
                        Spacer(Modifier.width(6.dp))
                        Text("JSON kopieren", maxLines = 1, softWrap = false)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            val json = repository.export(buildProfile())
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_TEXT, json)
                                            putExtra(Intent.EXTRA_SUBJECT, "ShareParser Profil: ${name.ifBlank { "Profil" }}")
                                        },
                                        "Profil teilen"
                                    )
                                )
                            }.onFailure { validationMessage = "Teilen fehlgeschlagen: ${it.message}" }
                        },
                        modifier = Modifier.width(188.dp).height(52.dp)
                    ) {
                        Icon(Icons.Outlined.Share, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Teilen", maxLines = 1, softWrap = false)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            pendingExport = repository.export(buildProfile())
                            exportLauncher.launch("${safeFileName(name.ifBlank { "shareparser-profile" })}.json")
                        },
                        modifier = Modifier.width(188.dp).height(52.dp)
                    ) {
                        Icon(Icons.Outlined.Download, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Speichern", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        if (existing != null) {
            item {
                TextButton(onClick = { showDeleteDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Delete, null)
                    Text("Profil löschen")
                }
            }
        }
        item { Spacer(Modifier.height(36.dp)) }
        }
    }
}

private data class VariableConflict(
    val proposed: ExtractorRule,
    val index: Int?
)

private data class SelectionDraft(
    val sourceText: String,
    val start: Int,
    val end: Int,
    val source: InputSource
)

@Composable
private fun VariableDialog(
    title: String,
    suggestedName: String,
    currentName: String,
    required: Boolean,
    onNameChange: (String) -> Unit,
    onRequiredChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Gib der Information einen Namen. Das Feld darf beim Bearbeiten vollständig geleert werden.")
                OutlinedTextField(
                    value = currentName,
                    onValueChange = { onNameChange(GuidedRuleFactory.sanitizeKey(it)) },
                    label = { Text("Variablenname") },
                    placeholder = { Text(suggestedName) },
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(required, onRequiredChange)
                    Text("Pflichtfeld")
                }
            }
        },
        confirmButton = { Button(onClick = onConfirm, enabled = currentName.isNotBlank()) { Text("Variable erstellen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun SplitVariableDialog(
    sourceKey: String,
    preview: String,
    onConfirm: (List<String>, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sourceLower = sourceKey.lowercase()
    val initialKeys = if (sourceLower.contains("plz") && sourceLower.contains("ort")) {
        listOf("PLZ", "Ort")
    } else {
        listOf("${sourceKey}_1", "${sourceKey}_2")
    }
    val keys = remember(sourceKey) {
        mutableStateListOf<String>().apply {
            addAll(initialKeys.map(GuidedRuleFactory::sanitizeKey))
        }
    }
    var separator by remember(sourceKey) { mutableStateOf(" ") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${variableLabel(sourceKey)} aufteilen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview.isNotBlank()) Text("Beispiel: $preview", style = MaterialTheme.typography.bodySmall)
                Text("Lege ein Trennzeichen fest und füge so viele Untervariablen hinzu wie benötigt. Bei leerem Trennzeichen wird nach Leerraum getrennt.")
                OutlinedTextField(
                    value = separator,
                    onValueChange = { separator = it },
                    label = { Text("Trennzeichen") },
                    placeholder = { Text("Leerraum") },
                    singleLine = true
                )
                keys.forEachIndexed { index, key ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = key,
                            onValueChange = { keys[index] = GuidedRuleFactory.sanitizeKey(it) },
                            label = { Text("Untervariable ${index + 1}") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        if (keys.size > 2) {
                            IconButton(onClick = { keys.removeAt(index) }) {
                                Icon(Icons.Outlined.Delete, "Untervariable entfernen")
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { keys += GuidedRuleFactory.sanitizeKey("${sourceKey}_${keys.size + 1}") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, null)
                    Text("Untervariable hinzufügen")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(keys.toList(), separator); onDismiss() },
                enabled = keys.size >= 2 &&
                    keys.all { it.isNotBlank() } &&
                    keys.distinct().size == keys.size
            ) { Text("Aufteilen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun SelectionSourceCard(
    title: String,
    fixedText: String,
    value: TextFieldValue,
    source: InputSource,
    extractors: List<ExtractorRule>,
    onValueChange: (TextFieldValue) -> Unit,
    onVariable: () -> Unit,
    onMatcher: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val selected = selectedText(fixedText, value.selection)
    var expanded by remember(title) { mutableStateOf(false) }
    val (visualTransformation, highlights) = rememberVariableHighlighting(source, extractors, fixedText)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, if (expanded) "Textfeld verkleinern" else "Textfeld maximieren")
                }
                IconButton(onClick = { clipboard.setText(AnnotatedString(fixedText)) }) {
                    Icon(Icons.Outlined.ContentCopy, "Text kopieren")
                }
            }
            Text("Text gedrückt halten und einen Bereich markieren. Der Text ist kopierbar. Bereits erkannte Variablen sind farbig hinterlegt.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                readOnly = true,
                visualTransformation = visualTransformation,
                modifier = Modifier.fillMaxWidth(),
                minLines = if (expanded) 18 else if (title == "Nachrichtentext" || title == "Dateiinhalt") 5 else 1,
                maxLines = if (expanded) 32 else if (title == "Nachrichtentext" || title == "Dateiinhalt") 14 else 3
            )
            if (highlights.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(highlights, key = { it.key }) { highlight ->
                        AssistChip(
                            onClick = { },
                            label = { Text(variableLabel(highlight.key)) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = highlight.color)
                        )
                    }
                }
            }
            if (selected.isNotBlank()) Text("Markiert: $selected", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onVariable, enabled = selected.isNotBlank()) { Text("Als Variable") }
                OutlinedButton(onClick = onMatcher, enabled = selected.isNotBlank()) { Text("Als Profilmerkmal") }
            }
        }
    }
}

@Composable
private fun ExtractorCard(
    rule: ExtractorRule,
    sample: SharedPayload?,
    parser: ParserEngine,
    parseDirection: ParseDirection,
    previewRules: List<ExtractorRule>,
    availableSourceVariables: List<String>,
    highlighted: Boolean,
    advanced: Boolean,
    onChange: (ExtractorRule) -> Unit,
    onSplit: (List<String>, String) -> Unit,
    onDelete: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var details by remember(rule.id) { mutableStateOf(false) }
    var transformMenu by remember { mutableStateOf(false) }
    var sourceMenu by remember { mutableStateOf(false) }
    var splitDialog by remember { mutableStateOf(false) }
    var regexHelp by remember(rule.id) { mutableStateOf(false) }
    var captureInfo by remember(rule.id) { mutableStateOf(false) }
    val previewState by produceState<String?>(null, rule, sample, parseDirection, previewRules) {
        value = withContext(Dispatchers.Default) {
            sample?.let {
                val rules = previewRules.map { old -> if (old.id == rule.id) rule.copy(required = false) else old.copy(required = false) }
                runCatching { parser.extract(it, Profile("preview", "preview", extractors = rules, parseDirection = parseDirection))[rule.key] }.getOrNull()
            }
        }
    }
    val preview = previewState
    val border = if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp)) else Modifier

    if (splitDialog) {
        SplitVariableDialog(
            sourceKey = rule.key,
            preview = preview.orEmpty(),
            onConfirm = onSplit,
            onDismiss = { splitDialog = false }
        )
    }

    if (captureInfo) {
        AlertDialog(
            onDismissRequest = { captureInfo = false },
            title = { Text("Was ist eine Capture Group?") },
            text = {
                Text(
                    "Klammern im Regex markieren Teilbereiche. Capture Group 1 ist der Inhalt der ersten Klammergruppe, Group 2 der zweiten usw. ShareParser übernimmt nur die ausgewählte Gruppe als Variablenwert. Beispiel: „PLZ: (\\d{5})“ speichert nur die fünf Ziffern."
                )
            },
            confirmButton = {
                TextButton(onClick = { captureInfo = false }) { Text("Verstanden") }
            }
        )
    }

    Card(border.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = rule.key,
                    onValueChange = { onChange(rule.copy(key = GuidedRuleFactory.sanitizeKey(it))) },
                    label = { Text("Variablenname") },
                    placeholder = { Text("z. B. ort, plz, buchungsnummer") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Variable entfernen") }
            }
            if (preview != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Beispielwert: $preview",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).clickable { clipboard.setText(AnnotatedString(preview)) }
                    )
                    IconButton(onClick = { clipboard.setText(AnnotatedString(preview)) }) {
                        Icon(Icons.Outlined.ContentCopy, "Beispielwert kopieren")
                    }
                }
            } else if (sample != null) {
                Text("Im Beispiel nicht erkannt", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = rule.regex,
                onValueChange = { onChange(rule.copy(regex = it)) },
                label = { Text("Erkennungslogik") },
                supportingText = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Capture Group ${rule.group} wird als Variable übernommen.",
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { captureInfo = true },
                            modifier = Modifier.width(32.dp).height(32.dp)
                        ) {
                            Icon(Icons.Outlined.HelpOutline, "Capture Groups erklären")
                        }
                    }
                },
                isError = runCatching { Regex(rule.regex) }.isFailure,
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Switch(rule.required, { onChange(rule.copy(required = it)) })
                Spacer(Modifier.width(8.dp))
                Text("Pflichtfeld")
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { regexHelp = !regexHelp }) {
                    Icon(Icons.Outlined.HelpOutline, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Erkennungshilfe", maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = { details = !details },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.SwapHoriz, null)
                Spacer(Modifier.width(6.dp))
                Text("Umwandlungen", modifier = Modifier.weight(1f))
                Icon(if (details) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
            if (regexHelp) {
                RegexAssistant(
                    regex = rule.regex,
                    sampleValue = preview.orEmpty(),
                    onChange = { onChange(rule.copy(regex = it)) }
                )
            }
            if (details || advanced) {
                OutlinedButton(onClick = { sourceMenu = true }) {
                    Text(
                        if (rule.sourceVariableKey.isBlank()) "Quelle: ${sourceLabel(rule.source)}"
                        else "Quelle: ${variableLabel(rule.sourceVariableKey)}"
                    )
                }
                DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                    InputSource.entries.forEach { sourceChoice ->
                        DropdownMenuItem(
                            text = { Text(sourceLabel(sourceChoice)) },
                            onClick = {
                                onChange(rule.copy(source = sourceChoice, sourceVariableKey = ""))
                                sourceMenu = false
                            }
                        )
                    }
                    availableSourceVariables.filter { it.isNotBlank() }.forEach { variable ->
                        DropdownMenuItem(
                            text = { Text("Variable: ${variableLabel(variable)}") },
                            onClick = {
                                onChange(rule.copy(sourceVariableKey = variable))
                                sourceMenu = false
                            }
                        )
                    }
                }
                if (rule.sourceVariableKey.isNotBlank()) {
                    Text(
                        "Diese Variable wird aus '${variableLabel(rule.sourceVariableKey)}' abgeleitet. So kannst du z. B. PLZ und Ort aus einem gemeinsamen Wert erzeugen.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                rule.transforms.forEachIndexed { index, transform ->
                    TransformEditor(
                        transform = transform,
                        advanced = advanced,
                        onChange = { changed -> onChange(rule.copy(transforms = rule.transforms.toMutableList().apply { this[index] = changed })) },
                        onDelete = { onChange(rule.copy(transforms = rule.transforms.toMutableList().apply { removeAt(index) })) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { transformMenu = true }) {
                        Icon(Icons.Outlined.Add, null)
                        Text("Umwandlung hinzufügen")
                    }
                    if (rule.key.isNotBlank()) {
                        TextButton(onClick = { splitDialog = true }) {
                            Icon(Icons.Outlined.Splitscreen, null)
                            Text("Variable aufteilen")
                        }
                    }
                }
                DropdownMenu(expanded = transformMenu, onDismissRequest = { transformMenu = false }) {
                    DropdownMenuItem(text = { Text("Leerzeichen am Rand entfernen") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.Trim)); transformMenu = false })
                    DropdownMenuItem(text = { Text("Textteil entfernen oder ersetzen") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.RegexReplace("", "", literal = true))); transformMenu = false })
                    DropdownMenuItem(text = { Text("Text davor setzen") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.Prefix(""))); transformMenu = false })
                    DropdownMenuItem(text = { Text("Text danach setzen") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.Suffix(""))); transformMenu = false })
                    DropdownMenuItem(text = { Text("Kleinschreibung") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.ChangeCase(CaseMode.LOWER))); transformMenu = false })
                    DropdownMenuItem(text = { Text("Großschreibung") }, onClick = { onChange(rule.copy(transforms = rule.transforms + ValueTransform.ChangeCase(CaseMode.UPPER))); transformMenu = false })
                }
            }
            if (advanced) {
                OutlinedTextField(
                    rule.group.toString(),
                    { text -> text.toIntOrNull()?.let { onChange(rule.copy(group = it)) } },
                    label = { Text("Capture Group") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun RegexAssistant(
    regex: String,
    sampleValue: String,
    onChange: (String) -> Unit
) {
    var literalText by remember { mutableStateOf("") }
    val compileError = remember(regex) { runCatching { Regex(regex) }.exceptionOrNull()?.message }
    val warnings = remember(regex, sampleValue) { regexWarnings(regex, sampleValue) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Erkennungshilfe", fontWeight = FontWeight.Bold)
            Text(
                "Ziel: so allgemein wie nötig, aber so eindeutig wie möglich. Nutze feste Umgebungstexte als Anker und halte den variablen Teil tolerant.",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Bausteine", fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { AssistChip(onClick = { onChange(regex + ".+?") }, label = { Text("beliebiger Text") }) }
                item { AssistChip(onClick = { onChange(regex + "\\d+") }, label = { Text("Ziffern") }) }
                item { AssistChip(onClick = { onChange(regex + "\\p{L}+") }, label = { Text("Buchstaben") }) }
                item { AssistChip(onClick = { onChange(regex + "[A-Za-z0-9]+") }, label = { Text("Buchstaben + Ziffern") }) }
                item { AssistChip(onClick = { onChange(regex + "\\s*") }, label = { Text("optionaler Abstand") }) }
                item { AssistChip(onClick = { onChange(regex + "[^,;\\n]+") }, label = { Text("bis Komma/Semikolon") }) }
                item { AssistChip(onClick = { onChange(regex + "[^\\r\\n]+") }, label = { Text("alles außer Zeilenumbruch") }) }
                item { AssistChip(onClick = { onChange(regex + "[^0-9]+") }, label = { Text("alles außer Ziffern") }) }
                item { AssistChip(onClick = { onChange(regex + "[^A-Za-z]+") }, label = { Text("alles außer lat. Buchstaben") }) }
                item { AssistChip(onClick = { onChange(regex + "[A-Za-z]") }, label = { Text("1 lat. Buchstabe") }) }
                item { AssistChip(onClick = { onChange(regex + "\\d") }, label = { Text("1 Ziffer") }) }
                item { AssistChip(onClick = { onChange(regex + "\\d{5}") }, label = { Text("PLZ") }) }
                item { AssistChip(onClick = { onChange(regex + "[\\p{L} .'-]+") }, label = { Text("Ort / Wörter") }) }
                item { AssistChip(onClick = { onChange(regex + "[\\p{L} .'-]+\\s+\\d+[A-Za-z]?") }, label = { Text("Adresse + Hausnummer") }) }
                item { AssistChip(onClick = { onChange(regex + "[\\p{L} .'-]+(?:\\s+\\d+[A-Za-z]?)?") }, label = { Text("Adresse, Hausnummer optional") }) }
                item { AssistChip(onClick = { onChange(regex + "[A-Za-z0-9][A-Za-z0-9._/-]*") }, label = { Text("ID / Buchungsnummer") }) }
                item { AssistChip(onClick = { onChange(regex + "\\d{1,2}[./-]\\d{1,2}(?:[./-]\\d{2,4})?") }, label = { Text("Datum") }) }
                item { AssistChip(onClick = { onChange(regex + "\\d{1,2}:\\d{2}") }, label = { Text("Uhrzeit") }) }
                item { AssistChip(onClick = { onChange(regex + "[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}") }, label = { Text("E-Mail") }) }
                item { AssistChip(onClick = { onChange(regex + "\\+?[0-9 ()/.-]{6,}") }, label = { Text("Telefon") }) }
                item { AssistChip(onClick = { onChange(regex + "[^\\r\\n]+") }, label = { Text("bis Zeilenende") }) }
                item { AssistChip(onClick = { onChange("^" + regex) }, label = { Text("Zeilenanfang ^") }) }
                item { AssistChip(onClick = { onChange(regex + "$") }, label = { Text("Zeilenende $") }) }
                item { AssistChip(onClick = { onChange("(" + regex + ")") }, label = { Text("als Capture Group") }) }
            }
            OutlinedTextField(
                value = literalText,
                onValueChange = { literalText = it },
                label = { Text("Fester Text vor oder nach der Variable") },
                placeholder = { Text("z. B. Ort:") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(
                        onClick = { if (literalText.isNotBlank()) onChange(Regex.escape(literalText) + "\\s*" + regex) },
                        enabled = literalText.isNotBlank()
                    ) { Text("Davor setzen") }
                }
                item {
                    OutlinedButton(
                        onClick = { if (literalText.isNotBlank()) onChange(regex + "\\s*" + Regex.escape(literalText)) },
                        enabled = literalText.isNotBlank()
                    ) { Text("Danach setzen") }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            if (literalText.isNotBlank()) {
                                onChange(regex + "[" + escapeRegexCharacterClass(literalText) + "]+")
                            }
                        },
                        enabled = literalText.isNotBlank()
                    ) { Text("Nur diese Zeichen") }
                }
            }
            Text(
                "Beispiel: Eingabe XYZ erzeugt [XYZ]+. Eingabe 0123 erzeugt [0123]+. Das erlaubt beliebig viele Zeichen ausschließlich aus dieser Menge.",
                style = MaterialTheme.typography.bodySmall
            )

            Text("Farblegende", fontWeight = FontWeight.SemiBold)
            RegexLegend()
            Text("Regex-Vorschau", fontWeight = FontWeight.SemiBold)
            RegexColorPreview(regex)

            if (compileError != null) {
                Text("Fehler: " + compileError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            warnings.forEach { warning ->
                Text("Hinweis: " + warning, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Farben unterscheiden Operatoren/Wiederholungen, Zeichenklassen und Platzhalter, Anker sowie Gruppen. Nicht geschlossene Klammern oder Zeichenklassen werden als Regex-Fehler gemeldet.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun RegexLegend() {
    val operatorColor = MaterialTheme.colorScheme.tertiary
    val classColor = MaterialTheme.colorScheme.primary
    val anchorColor = MaterialTheme.colorScheme.secondary
    val groupColor = MaterialTheme.colorScheme.error
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("+ * ? { } Operatoren", color = operatorColor, fontWeight = FontWeight.SemiBold) }
        item { Text("[ ] \\d Zeichenklassen", color = classColor, fontWeight = FontWeight.SemiBold) }
        item { Text("[^ ] Ausschluss", color = classColor, fontWeight = FontWeight.SemiBold) }
        item { Text("^ $ Anker", color = anchorColor, fontWeight = FontWeight.SemiBold) }
        item { Text("( ) Gruppen", color = groupColor, fontWeight = FontWeight.SemiBold) }
    }
}

private fun escapeRegexCharacterClass(value: String): String = buildString {
    value.forEach { ch ->
        if (ch == '\\' || ch == ']' || ch == '^' || ch == '-') append('\\')
        append(ch)
    }
}

@Composable
private fun RegexColorPreview(regex: String) {
    val operatorColor = MaterialTheme.colorScheme.tertiary
    val classColor = MaterialTheme.colorScheme.primary
    val anchorColor = MaterialTheme.colorScheme.secondary
    val groupColor = MaterialTheme.colorScheme.error
    val annotated = buildAnnotatedString {
        append(regex)
        var index = 0
        while (index < regex.length) {
            val ch = regex[index]
            when {
                ch == '\\' && index + 1 < regex.length -> {
                    addStyle(SpanStyle(color = classColor, fontWeight = FontWeight.Bold), index, index + 2)
                    index += 2
                }
                ch in "*+?{}|" -> {
                    addStyle(SpanStyle(color = operatorColor, fontWeight = FontWeight.Bold), index, index + 1)
                    index++
                }
                ch == '^' || ch.code == 36 -> {
                    addStyle(SpanStyle(color = anchorColor, fontWeight = FontWeight.Bold), index, index + 1)
                    index++
                }
                ch == '(' || ch == ')' -> {
                    addStyle(SpanStyle(color = groupColor, fontWeight = FontWeight.Bold), index, index + 1)
                    index++
                }
                ch == '[' -> {
                    val close = regex.indexOf(']', index + 1).takeIf { it >= 0 } ?: regex.length - 1
                    addStyle(SpanStyle(color = classColor), index, (close + 1).coerceAtMost(regex.length))
                    index = close + 1
                }
                else -> index++
            }
        }
    }
    androidx.compose.material3.Text(annotated, style = MaterialTheme.typography.bodyMedium)
}

private fun regexWarnings(regex: String, sampleValue: String): List<String> = buildList {
    if (regex.isBlank()) {
        add("Leere Erkennung findet keine Variable.")
        return@buildList
    }
    if (runCatching { Regex(regex) }.isFailure) return@buildList
    val broad = regex in setOf("(.+)", "(.+?)", "(.*)", "(.*?)", ".+", ".*") ||
        (".*" in regex && regex.count(Char::isLetterOrDigit) < 3)
    if (broad) {
        add("Die Erkennung ist sehr breit und kann leicht falschen Text erfassen. Ergänze möglichst festen Text davor oder danach.")
    }
    val literalCount = regex.count { it.isLetterOrDigit() }
    if (literalCount > 35 && regex.startsWith("^") && regex.endsWith("$")) {
        add("Die Erkennung wirkt sehr restriktiv und könnte nur für genau dieses Beispiel funktionieren. Prüfe, welche Teile wirklich konstant sind.")
    }
    if ("(" !in regex || ")" !in regex) {
        add("Es ist keine Capture Group sichtbar. ShareParser übernimmt standardmäßig Gruppe 1 als Variableninhalt.")
    }
    if (sampleValue.isNotBlank() && Regex.escape(sampleValue) in regex && sampleValue.length > 8) {
        add("Der aktuelle Beispielwert steckt wörtlich im Filter. Für wechselnde Werte besser einen allgemeineren Baustein verwenden.")
    }
    if (".*" in regex && ".+?" !in regex && regex.count { it == '*' } >= 2) {
        add("Mehrere gierige Platzhalter können zu unerwartet großen Treffern führen. Verwende feste Anker oder möglichst kurze Treffer wie .+?.")
    }
    if (regex.contains("[^") && !regex.contains("\\n") && !regex.contains("\\r")) {
        add("Eine Ausschlussklasse ohne Zeilengrenze kann über unerwartet viel Text laufen. Prüfe, ob Zeilenumbrüche ausgeschlossen werden sollten.")
    }
}

@Composable
private fun TransformEditor(
    transform: ValueTransform,
    advanced: Boolean,
    onChange: (ValueTransform) -> Unit,
    onDelete: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(transformLabel(transform), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Baustein entfernen") }
            }
            when (transform) {
                ValueTransform.Trim -> Text("Entfernt Leerzeichen am Anfang und Ende.", style = MaterialTheme.typography.bodySmall)
                is ValueTransform.Prefix -> OutlinedTextField(
                    transform.value,
                    { onChange(transform.copy(value = it)) },
                    label = { Text("Text davor") },
                    modifier = Modifier.fillMaxWidth()
                )
                is ValueTransform.Suffix -> OutlinedTextField(
                    transform.value,
                    { onChange(transform.copy(value = it)) },
                    label = { Text("Text danach") },
                    modifier = Modifier.fillMaxWidth()
                )
                is ValueTransform.ChangeCase -> Text(
                    if (transform.mode == CaseMode.LOWER) "In Kleinschreibung umwandeln" else "In Großschreibung umwandeln"
                )
                is ValueTransform.RegexReplace -> {
                    OutlinedTextField(
                        transform.regex,
                        { onChange(transform.copy(regex = it)) },
                        label = { Text(if (transform.literal) "Text, der entfernt/ersetzt wird" else "Regulärer Ausdruck") },
                        supportingText = {
                            Text(
                                if (transform.literal) "Sonderzeichen wie ( ) [ ] . * werden wörtlich behandelt."
                                else "Erweiterte Regex-Syntax ist aktiv."
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        transform.replacement,
                        { onChange(transform.copy(replacement = it)) },
                        label = { Text("Ersetzen durch, leer = entfernen") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (advanced) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(transform.literal, { onChange(transform.copy(literal = it)) })
                            Text("Eingabe wörtlich behandeln")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionEditorCard(
    action: ProcessingAction,
    position: Int,
    allActions: List<ProcessingAction>,
    variables: List<String>,
    previewValues: Map<String, String>,
    highlighted: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onChange: (ProcessingAction) -> Unit,
    onAddElse: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var iconMenu by remember { mutableStateOf(false) }
    var iconQuery by remember { mutableStateOf("") }
    var expanded by remember(action.id) { mutableStateOf(highlighted) }
    val border = if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp)) else Modifier
    Card(border.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        position.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(8.dp))
                when {
                    ActionConditionEvaluator.elseOf(action).isNotBlank() -> {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "SONST",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    ActionConditionEvaluator.condition(action) != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "WENN",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Icon(actionIcon(action.icon), null)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            action.friendlyName,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ActionConditionEvaluator.condition(action)?.let { condition ->
                            Spacer(Modifier.width(8.dp))
                            Text(
                                conditionSummary(condition),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                    if (action.editorDescription.isNotBlank()) {
                        Text(
                            action.editorDescription,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Aktion entfernen") }
            }
            if (expanded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Reihenfolge",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                        Icon(Icons.Outlined.ArrowUpward, "Nach oben")
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                        Icon(Icons.Outlined.ArrowDownward, "Nach unten")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { iconMenu = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
                    ) {
                        Icon(actionIcon(action.icon), "Icon auswählen")
                    }
                    OutlinedTextField(
                        action.friendlyName,
                        { onChange(withFriendlyName(action, it)) },
                        label = { Text("Anzeigename") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = action.editorDescription,
                    onValueChange = { onChange(withEditorDescription(action, it)) },
                    label = { Text("Kurze Beschreibung, optional") },
                    supportingText = { Text("Nur im Profil-Editor sichtbar, um ähnliche Aktionen auseinanderzuhalten.") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
                DropdownMenu(expanded = iconMenu, onDismissRequest = { iconMenu = false }) {
                    OutlinedTextField(iconQuery, { iconQuery = it }, label = { Text("Icons suchen") }, modifier = Modifier.padding(8.dp), singleLine = true)
                    actionIcons.filter { it.label.contains(iconQuery, true) || it.id.contains(iconQuery, true) }.chunked(5).forEach { choices ->
                        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                            choices.forEach { choice ->
                                IconButton(onClick = {
                                    onChange(withIcon(action, choice.id))
                                    iconMenu = false
                                }) {
                                    Icon(choice.vector, choice.label)
                                }
                            }
                        }
                    }
                }
                val elseParent = ActionConditionEvaluator.elseOf(action).takeIf { it.isNotBlank() }
                    ?.let { parentId -> allActions.firstOrNull { it.id == parentId } }
                if (elseParent != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sonst-Zweig zu „${elseParent.friendlyName}“",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { onChange(ActionConditionEvaluator.withElseOf(action, "")) }) {
                                Text("Lösen")
                            }
                        }
                    }
                } else {
                    ActionConditionEditor(
                        condition = ActionConditionEvaluator.condition(action),
                        variables = variables,
                        onChange = { changed -> onChange(ActionConditionEvaluator.withCondition(action, changed)) }
                    )
                    if (
                        ActionConditionEvaluator.condition(action) != null &&
                        allActions.none { ActionConditionEvaluator.elseOf(it) == action.id }
                    ) {
                        TextButton(onClick = onAddElse) {
                            Icon(Icons.Outlined.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Sonst-Aktion erstellen")
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(action.confirmBeforeAutoRun, { onChange(withConfirmation(action, it)) })
                    Text("Vor automatischer Ausführung bestätigen", modifier = Modifier.weight(1f))
                }
                Text("Deaktivieren, um diese Aktion bei eindeutiger Zuordnung automatisch auszuführen.", style = MaterialTheme.typography.bodySmall)
                Text("Auswahl-Anzeige", fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(actionShowInOverlay(action), { onChange(withOverlayVisibility(action, it)) })
                    Spacer(Modifier.width(12.dp))
                    Text("Im Overlay anzeigen")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(actionShowInNotification(action), { onChange(withNotificationVisibility(action, it)) })
                    Spacer(Modifier.width(12.dp))
                    Text("In Benachrichtigung anzeigen")
                }
                Text(
                    "Die Reihenfolge bestimmt die Auswahlreihenfolge. Das Overlay zeigt maximal 4, die Benachrichtigung maximal 3 Aktionen. Weitere Aktionen bleiben in der App verfügbar.",
                    style = MaterialTheme.typography.bodySmall
                )
                when (action) {
                    is ProcessingAction.Chain -> ChainActionFields(action, allActions, onChange)
                    is ProcessingAction.Calendar -> CalendarActionFields(action, variables, onChange)
                    is ProcessingAction.Url -> UrlActionFields(action, variables, onChange)
                    is ProcessingAction.Share -> ShareActionFields(action, variables, previewValues, onChange)
                    is ProcessingAction.Target -> TargetActionFields(action, variables, onChange)
                    is ProcessingAction.Webhook -> WebhookActionFields(action, variables, onChange)
                }
                HorizontalDivider()
                OutlinedButton(
                    onClick = onDuplicate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.ContentCopy, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aktion duplizieren")
                }
            }
        }
    }
}

@Composable
private fun ActionConditionEditor(
    condition: ActionCondition?,
    variables: List<String>,
    onChange: (ActionCondition?) -> Unit
) {
    var expanded by remember(condition != null) { mutableStateOf(false) }
    if (condition == null) {
        OutlinedButton(
            onClick = {
                onChange(
                    ActionCondition(
                        listOf(ActionConditionClause(variableKey = variables.firstOrNull().orEmpty()))
                    )
                )
            }
        ) {
            Icon(Icons.Outlined.Add, null)
            Spacer(Modifier.width(6.dp))
            Text("Bedingung hinzufügen")
        }
        return
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Bedingung", fontWeight = FontWeight.SemiBold)
                    Text(
                        conditionSummary(condition),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "Bedingung ein-/ausklappen")
                }
                IconButton(onClick = { onChange(null) }) {
                    Icon(Icons.Outlined.Delete, "Bedingung entfernen")
                }
            }
            if (expanded) {
                condition.clauses.forEachIndexed { index, clause ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (index > 0) {
                            OutlinedButton(
                                onClick = {
                                    val changed = condition.clauses.toMutableList()
                                    changed[index] = clause.copy(
                                        join = if (clause.join == MatcherJoin.AND) MatcherJoin.OR else MatcherJoin.AND
                                    )
                                    onChange(condition.copy(clauses = changed))
                                }
                            ) { Text(if (clause.join == MatcherJoin.AND) "UND" else "ODER") }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(variables.distinct()) { variable ->
                                FilterChip(
                                    selected = clause.variableKey == variable,
                                    onClick = {
                                        val changed = condition.clauses.toMutableList()
                                        changed[index] = clause.copy(variableKey = variable.lowercase())
                                        onChange(condition.copy(clauses = changed))
                                    },
                                    label = { Text(variableLabel(variable)) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = clause.mode == ActionConditionMode.EMPTY,
                                    onClick = {
                                        val changed = condition.clauses.toMutableList()
                                        changed[index] = clause.copy(mode = ActionConditionMode.EMPTY, regex = "", negate = false)
                                        onChange(condition.copy(clauses = changed))
                                    },
                                    label = { Text("ist leer") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = clause.mode == ActionConditionMode.NOT_EMPTY,
                                    onClick = {
                                        val changed = condition.clauses.toMutableList()
                                        changed[index] = clause.copy(mode = ActionConditionMode.NOT_EMPTY, regex = "", negate = false)
                                        onChange(condition.copy(clauses = changed))
                                    },
                                    label = { Text("ist nicht leer") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = clause.mode == ActionConditionMode.REGEX,
                                    onClick = {
                                        val changed = condition.clauses.toMutableList()
                                        changed[index] = clause.copy(mode = ActionConditionMode.REGEX)
                                        onChange(condition.copy(clauses = changed))
                                    },
                                    label = { Text("passt zu Inhalt") }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (clause.mode == ActionConditionMode.REGEX) {
                                Switch(
                                    clause.negate,
                                    {
                                        val changed = condition.clauses.toMutableList()
                                        changed[index] = clause.copy(negate = it)
                                        onChange(condition.copy(clauses = changed))
                                    }
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("NICHT")
                            }
                            Spacer(Modifier.weight(1f))
                            if (condition.clauses.size > 1) {
                                IconButton(onClick = {
                                    val changed = condition.clauses.toMutableList().apply { removeAt(index) }
                                    onChange(condition.copy(clauses = changed))
                                }) { Icon(Icons.Outlined.Delete, "Bedingung entfernen") }
                            }
                        }
                        if (clause.mode == ActionConditionMode.REGEX) {
                            OutlinedTextField(
                                value = clause.regex,
                                onValueChange = {
                                    val changed = condition.clauses.toMutableList()
                                    changed[index] = clause.copy(regex = it)
                                    onChange(condition.copy(clauses = changed))
                                },
                                label = { Text("Text oder Regex") },
                                supportingText = { Text("Beispiel: ^online$ für exakt „online“. Bei Inhaltsprüfungen kann NICHT das Ergebnis umkehren.") },
                                isError = clause.regex.isNotBlank() && runCatching { Regex(clause.regex) }.isFailure,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }
                }
                OutlinedButton(onClick = {
                    onChange(
                        condition.copy(
                            clauses = condition.clauses + ActionConditionClause(
                                variableKey = variables.firstOrNull().orEmpty(),
                                join = MatcherJoin.AND
                            )
                        )
                    )
                }) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Weitere Bedingung")
                }
            }
        }
    }
}

@Composable
private fun CalendarActionFields(
    action: ProcessingAction.Calendar,
    variables: List<String>,
    onChange: (ProcessingAction) -> Unit
) {
    val context = LocalContext.current
    val writePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onChange(action.copy(targetMode = CalendarTargetMode.DIRECT_SAVE))
    }

    Text("Kalenderfelder", fontWeight = FontWeight.SemiBold)
    TemplateField("Titel", action.titleTemplate, variables) { onChange(action.copy(titleTemplate = it)) }
    TemplateField("Beschreibung", action.descriptionTemplate, variables, minLines = 3) { onChange(action.copy(descriptionTemplate = it)) }
    TemplateField("Ort", action.locationTemplate, variables) { onChange(action.copy(locationTemplate = it)) }
    TemplateField("Beginn oder Zeitraum", action.startTemplate, variables, placeholder = "z. B. {{datum}} {{zeit}} oder morgen 12-14") { onChange(action.copy(startTemplate = it, startPattern = "")) }
    TemplateField("Ende, optional", action.endTemplate, variables, placeholder = "Nur nötig, wenn der Beginn keinen Zeitraum enthält") { onChange(action.copy(endTemplate = it, endPattern = "")) }
    TemplateField("Dauer, optional", action.durationTemplate, variables,
        placeholder = "z. B. 1,5h, 2h, 90 Minuten, eine Stunde", modifier = Modifier.fillMaxWidth()
    ) { onChange(action.copy(durationTemplate = it)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(action.allDay, { onChange(action.copy(allDay = it)) })
        Text("Ganztägig", modifier = Modifier.weight(1f))
    }
    CalendarPickerField(action = action, onChange = { onChange(it) })

    Text("Zielkalender-Verhalten", fontWeight = FontWeight.SemiBold)
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.targetMode == CalendarTargetMode.APP_EDITOR, { onChange(action.copy(targetMode = CalendarTargetMode.APP_EDITOR)) })
        Column {
            Text("Kalender-App vorausfüllen")
            Text("Ohne Schreibzugriff. Die Kalender-App kann die Zielkalender-Vorgabe ignorieren.", style = MaterialTheme.typography.bodySmall)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            action.targetMode == CalendarTargetMode.DIRECT_SAVE,
            {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
                    onChange(action.copy(targetMode = CalendarTargetMode.DIRECT_SAVE))
                } else {
                    writePermissionLauncher.launch(Manifest.permission.WRITE_CALENDAR)
                }
            }
        )
        Column {
            Text("Zielkalender verbindlich")
            Text("Speichert den Termin direkt im ausgewählten Kalender und öffnet ihn danach zum Bearbeiten. Benötigt Kalender-Schreibzugriff.", style = MaterialTheme.typography.bodySmall)
        }
    }

}

@Composable
private fun CalendarPickerField(
    action: ProcessingAction.Calendar,
    onChange: (ProcessingAction.Calendar) -> Unit
) {
    val context = LocalContext.current
    var choices by remember { mutableStateOf(CalendarCatalog.list(context)) }
    var menu by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            choices = CalendarCatalog.list(context)
            menu = true
        }
    }

    Text("Zielkalender, optional", fontWeight = FontWeight.SemiBold)
    OutlinedButton(
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
                choices = CalendarCatalog.list(context)
                menu = true
            } else launcher.launch(Manifest.permission.READ_CALENDAR)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(action.calendarNameTemplate.ifBlank { "Kalender auswählen" })
    }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(text = { Text("Kein fester Zielkalender") }, onClick = {
            onChange(action.copy(calendarId = null, calendarNameTemplate = "", targetMode = CalendarTargetMode.APP_EDITOR)); menu = false
        })
        choices.forEach { choice ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(choice.displayName)
                        if (choice.accountName.isNotBlank()) Text(choice.accountName, style = MaterialTheme.typography.bodySmall)
                    }
                },
                onClick = {
                    onChange(action.copy(calendarId = choice.id, calendarNameTemplate = choice.displayName))
                    menu = false
                }
            )
        }
    }
    Text(
        if (action.targetMode == CalendarTargetMode.DIRECT_SAVE)
            "Im verbindlichen Modus nutzt ShareParser diese lokale Kalender-ID direkt."
        else "Beim normalen Android-Kalender-Intent ist die Kalender-ID nur eine Empfehlung an die Kalender-App.",
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun UrlActionFields(action: ProcessingAction.Url, variables: List<String>, onChange: (ProcessingAction) -> Unit) {
    TemplateField(
        "Link",
        action.urlTemplate,
        variables,
        placeholder = "https://example.com/?id={{id|url}}",
        minLines = 2,
        urlEncodeVariables = true,
        copyTechnicalValue = true
    ) {
        onChange(action.copy(urlTemplate = it))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.openMode == UrlOpenMode.BROWSER, { onChange(action.copy(openMode = UrlOpenMode.BROWSER)) })
        Text("Standard-Browser")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.openMode == UrlOpenMode.WEBVIEW, { onChange(action.copy(openMode = UrlOpenMode.WEBVIEW)) })
        Text("In ShareParser öffnen")
    }
}

@Composable
private fun ShareActionFields(
    action: ProcessingAction.Share,
    variables: List<String>,
    previewValues: Map<String, String>,
    onChange: (ProcessingAction) -> Unit
) {
    TemplateField("Betreff", action.subjectTemplate, variables) { onChange(action.copy(subjectTemplate = it)) }
    TemplateField("Nachricht", action.textTemplate, variables, minLines = 4) { onChange(action.copy(textTemplate = it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(action.asFile, { onChange(action.copy(asFile = it)) })
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Als Textdatei ausgeben")
            Text("Erzeugt aus dem transformierten Text eine Datei statt nur normalen Android-Text.", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (action.asFile) {
        val inferredExtension = inferEditorExtension(action.fileNameTemplate, action.mimeType)
        var extensionField by remember(action.id) { mutableStateOf(action.fileExtension) }
        LaunchedEffect(action.fileExtension) {
            if (action.fileExtension != extensionField && action.fileExtension.isNotBlank()) {
                extensionField = action.fileExtension
            }
        }
        OutlinedTextField(
            value = extensionField,
            onValueChange = {
                extensionField = it.removePrefix(".")
                onChange(action.copy(fileExtension = extensionField))
            },
            label = { Text("Dateiendung") },
            placeholder = { Text(inferredExtension.ifBlank { "txt" }) },
            supportingText = {
                when {
                    extensionField.isBlank() -> Text("Leer lassen übernimmt die bisherige oder Standard-Endung.")
                    !isKnownTextExtension(extensionField) -> Text(
                        "Unbekannte Endung. Die Datei wird trotzdem als Textdatei mit dieser Endung erzeugt.",
                        color = MaterialTheme.colorScheme.error
                    )
                    else -> Text("ShareParser wählt den passenden Text-Inhaltstyp automatisch.")
                }
            },
            isError = extensionField.isNotBlank() && !isKnownTextExtension(extensionField),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        TemplateField(
            "Dateiname",
            action.fileNameTemplate,
            variables,
            placeholder = "z. B. {{datum}}-{{ort}}"
        ) { onChange(action.copy(fileNameTemplate = it)) }
        if (previewValues.isNotEmpty() && action.fileNameTemplate.isNotBlank()) {
            val renderedPreview = remember(action.fileNameTemplate, action.fileExtension, previewValues) {
                val rendered = TemplateEngine.renderLenient(action.fileNameTemplate, previewValues) { "" }
                previewResolvedFileName(rendered, action.fileExtension.ifBlank {
                    inferEditorExtension(action.fileNameTemplate, action.mimeType)
                })
            }
            Text(
                "Vorschau: ${renderedPreview}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TemplateField(
            "Unterordner, optional",
            action.relativePathTemplate,
            variables,
            placeholder = "z. B. Termine/{{jahr}}"
        ) { onChange(action.copy(relativePathTemplate = it)) }
        Text("Leere oder ungültige Dateifelder", fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.emptyValuePolicy == EmptyValuePolicy.FALLBACK, { onChange(action.copy(emptyValuePolicy = EmptyValuePolicy.FALLBACK)) })
            Text("Fallback verwenden")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.emptyValuePolicy == EmptyValuePolicy.ERROR, { onChange(action.copy(emptyValuePolicy = EmptyValuePolicy.ERROR)) })
            Text("Fehler melden und Aktion abbrechen")
        }
        if (action.emptyValuePolicy == EmptyValuePolicy.FALLBACK) {
            OutlinedTextField(
                value = action.fallbackFileName,
                onValueChange = { onChange(action.copy(fallbackFileName = it)) },
                label = { Text("Fallback-Dateiname") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = action.fallbackPath,
                onValueChange = { onChange(action.copy(fallbackPath = it)) },
                label = { Text("Fallback-Unterordner, optional") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        Text("Datei verwenden", fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.fileMode == TextFileMode.SHARE, { onChange(action.copy(fileMode = TextFileMode.SHARE)) })
            Column {
                Text("Teilen")
                Text("Öffnet den Android-Teilen-Dialog mit der erzeugten Datei.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.fileMode == TextFileMode.OPEN, { onChange(action.copy(fileMode = TextFileMode.OPEN)) })
            Column {
                Text("Direkt öffnen")
                Text("Öffnet die Datei in einer passenden App, z. B. Markdown- oder HTML-Viewer.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.fileMode == TextFileMode.SAVE, { onChange(action.copy(fileMode = TextFileMode.SAVE)) })
            Column {
                Text("Im Dateisystem speichern")
                Text("Nutzt den voreingestellten Ordner aus den Einstellungen. Ohne Voreinstellung erscheint der Android-Dateidialog. Der Unterordner kann Variablen enthalten.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TargetActionFields(
    action: ProcessingAction.Target,
    variables: List<String>,
    onChange: (ProcessingAction) -> Unit
) {
    Text("Ziel öffnen", fontWeight = FontWeight.SemiBold)
    TemplateField(
        label = "Ziel",
        value = action.targetTemplate,
        variables = variables,
        placeholder = "{{target}} oder eine verarbeitete Variable",
        minLines = 2,
        copyTechnicalValue = true
    ) { onChange(action.copy(targetTemplate = it)) }
    Text("Format", fontWeight = FontWeight.SemiBold)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { FilterChip(action.targetType == TargetType.AUTO, { onChange(action.copy(targetType = TargetType.AUTO)) }, label = { Text("Automatisch") }) }
        item { FilterChip(action.targetType == TargetType.WEB, { onChange(action.copy(targetType = TargetType.WEB)) }, label = { Text("Web") }) }
        item { FilterChip(action.targetType == TargetType.MAP, { onChange(action.copy(targetType = TargetType.MAP)) }, label = { Text("Karte") }) }
        item { FilterChip(action.targetType == TargetType.PHONE, { onChange(action.copy(targetType = TargetType.PHONE)) }, label = { Text("Telefon") }) }
        item { FilterChip(action.targetType == TargetType.EMAIL, { onChange(action.copy(targetType = TargetType.EMAIL)) }, label = { Text("E-Mail") }) }
    }
    Text(
        "Automatisch erkennt http/https, geo, tel und mailto. Bei einem festen Format ergänzt ShareParser das passende sichere Schema.",
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun WebhookActionFields(action: ProcessingAction.Webhook, variables: List<String>, onChange: (ProcessingAction) -> Unit) {
    Text("Webhook", fontWeight = FontWeight.SemiBold)
    TemplateField(
        "URL",
        action.urlTemplate,
        variables,
        placeholder = "https://example.com/webhook",
        minLines = 2,
        urlEncodeVariables = true,
        copyTechnicalValue = true
    ) { onChange(action.copy(urlTemplate = it)) }
    TemplateField(
        "POST-Inhalt",
        action.bodyTemplate,
        variables,
        placeholder = "{\"text\":\"{{text|json}}\"}",
        minLines = 5,
        jsonEncodeVariables = true
    ) { onChange(action.copy(bodyTemplate = it)) }
    OutlinedTextField(action.contentType, { onChange(action.copy(contentType = it)) }, label = { Text("Content-Type") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Text("Ausführung", fontWeight = FontWeight.SemiBold)
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.mode == WebhookMode.ON_SELECTION, { onChange(action.copy(mode = WebhookMode.ON_SELECTION)) })
        Column { Text("Nur bei Auswahl dieser Aktion"); Text("Der Webhook erscheint wie jede andere Aktion in der Auswahl.", style = MaterialTheme.typography.bodySmall) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.mode == WebhookMode.ALWAYS, { onChange(action.copy(mode = WebhookMode.ALWAYS)) })
        Column { Text("Immer senden"); Text("Feuert automatisch, sobald dieses Profil zu einem geteilten Inhalt passt.", style = MaterialTheme.typography.bodySmall) }
    }
    Text("Leerer POST-Inhalt", fontWeight = FontWeight.SemiBold)
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.emptyValuePolicy == EmptyValuePolicy.FALLBACK, { onChange(action.copy(emptyValuePolicy = EmptyValuePolicy.FALLBACK)) })
        Text("Fallback verwenden")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(action.emptyValuePolicy == EmptyValuePolicy.ERROR, { onChange(action.copy(emptyValuePolicy = EmptyValuePolicy.ERROR)) })
        Text("Fehler melden")
    }
    if (action.emptyValuePolicy == EmptyValuePolicy.FALLBACK) {
        OutlinedTextField(action.fallbackBody, { onChange(action.copy(fallbackBody = it)) }, label = { Text("Fallback-Inhalt") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
    }
}

@Composable
private fun TemplateField(
    label: String,
    value: String,
    variables: List<String>,
    placeholder: String = "Fester Text oder Variable",
    minLines: Int = 1,
    urlEncodeVariables: Boolean = false,
    copyTechnicalValue: Boolean = false,
    jsonEncodeVariables: Boolean = false,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var field by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }
    LaunchedEffect(value) {
        if (value != field.text) {
            val pos = field.selection.start.coerceAtMost(value.length)
            field = TextFieldValue(value, selection = TextRange(pos))
        }
    }
    val known = variables.map { it.lowercase() }.toSet()
    val detected = remember(field.text) { TemplateEngine.variables(field.text) }
    val unknown = detected - known

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = field,
            onValueChange = {
                field = it
                onChange(it.text)
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            supportingText = {
                when {
                    unknown.isNotEmpty() -> Text("Unbekannte Variable: ${unknown.joinToString()}")
                    detected.isNotEmpty() -> Text("Erkannte Variablen: ${detected.joinToString { variableLabel(it) }}")
                    else -> Text("Variablen können per Baustein oder direkt als {{name}} geschrieben werden.")
                }
            },
            isError = unknown.isNotEmpty(),
            trailingIcon = if (copyTechnicalValue) {
                {
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(field.text)) },
                        enabled = field.text.isNotBlank()
                    ) {
                        Icon(Icons.Outlined.ContentCopy, "Kopieren")
                    }
                }
            } else null,
            modifier = Modifier.fillMaxWidth(),
            minLines = minLines
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(variables.distinct()) { variable ->
                AssistChip(
                    onClick = {
                        val token = when {
                            urlEncodeVariables -> "{{${variable}|url}}"
                            jsonEncodeVariables -> "{{${variable}|json}}"
                            else -> "{{${variable}}"
                        }
                        val start = minOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
                        val end = maxOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
                        val changed = field.text.replaceRange(start, end, token)
                        val cursor = start + token.length
                        field = TextFieldValue(changed, selection = TextRange(cursor))
                        onChange(changed)
                    },
                    label = { Text(variableLabel(variable)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorSectionHeader(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HorizontalDivider(thickness = 3.dp)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            content()
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

private fun selectedText(text: String, selection: TextRange): String {
    if (selection.collapsed) return ""
    val start = minOf(selection.start, selection.end).coerceIn(0, text.length)
    val end = maxOf(selection.start, selection.end).coerceIn(0, text.length)
    return text.substring(start, end)
}

private fun actionTemplates(action: ProcessingAction): List<Pair<String, String>> = when (action) {
    is ProcessingAction.Calendar -> listOf(
        "Kalendertitel" to action.titleTemplate,
        "Beschreibung" to action.descriptionTemplate,
        "Ort" to action.locationTemplate,
        "Beginn" to action.startTemplate,
        "Ende" to action.endTemplate,
        "Dauer" to action.durationTemplate
    )
    is ProcessingAction.Url -> listOf("URL" to action.urlTemplate)
    is ProcessingAction.Share -> listOf(
        "Betreff" to action.subjectTemplate,
        "Nachricht" to action.textTemplate,
        "Dateiname" to action.fileNameTemplate,
        "Unterordner" to action.relativePathTemplate
    )
    is ProcessingAction.Chain -> emptyList()
    is ProcessingAction.Target -> listOf("Ziel" to action.targetTemplate)
    is ProcessingAction.Webhook -> listOf(
        "Webhook-URL" to action.urlTemplate,
        "Webhook-Inhalt" to action.bodyTemplate
    )
}

private fun duplicateAction(action: ProcessingAction): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
    is ProcessingAction.Url -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
    is ProcessingAction.Share -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
    is ProcessingAction.Chain -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
    is ProcessingAction.Target -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
    is ProcessingAction.Webhook -> action.copy(id = UUID.randomUUID().toString(), friendlyName = action.friendlyName + " (Kopie)")
}

private fun duplicateAsElse(action: ProcessingAction): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
    is ProcessingAction.Url -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
    is ProcessingAction.Share -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
    is ProcessingAction.Chain -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
    is ProcessingAction.Target -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
    is ProcessingAction.Webhook -> action.copy(
        id = UUID.randomUUID().toString(),
        friendlyName = action.friendlyName + " (Sonst)",
        condition = null,
        elseOfActionId = action.id
    )
}

private fun defaultCalendarAction() = ProcessingAction.Calendar(UUID.randomUUID().toString(), "Kalender öffnen")
private fun defaultUrlAction() = ProcessingAction.Url(UUID.randomUUID().toString(), "Link öffnen")
private fun defaultShareAction() = ProcessingAction.Share(UUID.randomUUID().toString(), "Text weiterleiten", fileExtension = "txt")
private fun defaultTargetAction() = ProcessingAction.Target(UUID.randomUUID().toString(), "Ziel öffnen")
private fun defaultWebhookAction() = ProcessingAction.Webhook(UUID.randomUUID().toString(), "Webhook senden")

private fun withFriendlyName(action: ProcessingAction, name: String): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(friendlyName = name)
    is ProcessingAction.Url -> action.copy(friendlyName = name)
    is ProcessingAction.Share -> action.copy(friendlyName = name)
    is ProcessingAction.Chain -> action.copy(friendlyName = name)
    is ProcessingAction.Target -> action.copy(friendlyName = name)
    is ProcessingAction.Webhook -> action.copy(friendlyName = name)
}

private fun withIcon(action: ProcessingAction, icon: String): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(icon = icon)
    is ProcessingAction.Url -> action.copy(icon = icon)
    is ProcessingAction.Share -> action.copy(icon = icon)
    is ProcessingAction.Chain -> action.copy(icon = icon)
    is ProcessingAction.Target -> action.copy(icon = icon)
    is ProcessingAction.Webhook -> action.copy(icon = icon)
}

private fun withEditorDescription(action: ProcessingAction, description: String): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(editorDescription = description)
    is ProcessingAction.Url -> action.copy(editorDescription = description)
    is ProcessingAction.Share -> action.copy(editorDescription = description)
    is ProcessingAction.Chain -> action.copy(editorDescription = description)
    is ProcessingAction.Target -> action.copy(editorDescription = description)
    is ProcessingAction.Webhook -> action.copy(editorDescription = description)
}


private fun actionShowInOverlay(action: ProcessingAction): Boolean = when (action) {
    is ProcessingAction.Calendar -> action.showInOverlay
    is ProcessingAction.Url -> action.showInOverlay
    is ProcessingAction.Share -> action.showInOverlay
    is ProcessingAction.Chain -> action.showInOverlay
    is ProcessingAction.Target -> action.showInOverlay
    is ProcessingAction.Webhook -> action.showInOverlay
}

private fun actionShowInNotification(action: ProcessingAction): Boolean = when (action) {
    is ProcessingAction.Calendar -> action.showInNotification
    is ProcessingAction.Url -> action.showInNotification
    is ProcessingAction.Share -> action.showInNotification
    is ProcessingAction.Chain -> action.showInNotification
    is ProcessingAction.Target -> action.showInNotification
    is ProcessingAction.Webhook -> action.showInNotification
}

private fun withOverlayVisibility(action: ProcessingAction, visible: Boolean): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(showInOverlay = visible)
    is ProcessingAction.Url -> action.copy(showInOverlay = visible)
    is ProcessingAction.Share -> action.copy(showInOverlay = visible)
    is ProcessingAction.Chain -> action.copy(showInOverlay = visible)
    is ProcessingAction.Target -> action.copy(showInOverlay = visible)
    is ProcessingAction.Webhook -> action.copy(showInOverlay = visible)
}

private fun withNotificationVisibility(action: ProcessingAction, visible: Boolean): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(showInNotification = visible)
    is ProcessingAction.Url -> action.copy(showInNotification = visible)
    is ProcessingAction.Share -> action.copy(showInNotification = visible)
    is ProcessingAction.Chain -> action.copy(showInNotification = visible)
    is ProcessingAction.Target -> action.copy(showInNotification = visible)
    is ProcessingAction.Webhook -> action.copy(showInNotification = visible)
}

private fun actionHighlightPrefix(action: ProcessingAction): String = when (action) {
    is ProcessingAction.Calendar -> "calendar"
    is ProcessingAction.Url -> "url"
    is ProcessingAction.Share -> "share"
    is ProcessingAction.Chain -> "chain"
    is ProcessingAction.Target -> "target"
    is ProcessingAction.Webhook -> "webhook"
}

private fun sourceLabel(source: InputSource): String = when (source) {
    InputSource.COMBINED -> "Betreff + Text"
    InputSource.TEXT -> "Nachrichtentext / Dateiinhalt"
    InputSource.SUBJECT -> "Betreff"
    InputSource.LINKS -> "Formatierte Links"
}

private fun transformLabel(transform: ValueTransform): String = when (transform) {
    ValueTransform.Trim -> "Leerzeichen entfernen"
    is ValueTransform.RegexReplace -> "Textteil ersetzen / entfernen"
    is ValueTransform.Prefix -> "Text davor"
    is ValueTransform.Suffix -> "Text danach"
    is ValueTransform.ChangeCase -> if (transform.mode == CaseMode.LOWER) "Kleinschreibung" else "Großschreibung"
}

private fun conditionSummary(condition: ActionCondition): String {
    if (condition.clauses.isEmpty()) return "Immer"
    return condition.clauses.mapIndexed { index, clause ->
        val prefix = if (index == 0) "" else if (clause.join == MatcherJoin.AND) " UND " else " ODER "
        val variable = variableLabel(clause.variableKey)
        val check = when (clause.mode) {
            ActionConditionMode.EMPTY -> "ist leer"
            ActionConditionMode.NOT_EMPTY -> "ist nicht leer"
            ActionConditionMode.REGEX -> (if (clause.negate) "passt NICHT zu " else "passt zu ") + clause.regex.ifBlank { "…" }
        }
        prefix + variable + " " + check
    }.joinToString("")
}

private fun variableLabel(key: String): String = when (key) {
    "subject" -> "Betreff"
    "text" -> "Gesamte Nachricht / Dateiinhalt"
    "input" -> "Betreff + Nachricht"
    "source_app" -> "Teilende App"
    "source_package" -> "Paketname der teilenden App"
    "file_name" -> "Dateiname"
    "mime_type" -> "Inhaltstyp"
    "target" -> "Geöffnetes Ziel"
    "target_type" -> "Zieltyp"
    "shared_address" -> "Erkannte Adresse"
    "shared_web" -> "Erkannter Web-Link"
    "shared_phone" -> "Erkannte Telefonnummer"
    "shared_email" -> "Erkannte E-Mail-Adresse"
    else -> key
}

private fun inferEditorExtension(fileNameTemplate: String, mimeType: String): String {
    val fromName = fileNameTemplate.substringAfterLast('.', "").takeIf { it.isNotBlank() }
    if (fromName != null) return fromName
    return when (mimeType.lowercase()) {
        "text/markdown" -> "md"
        "text/html" -> "html"
        "text/csv" -> "csv"
        "application/json" -> "json"
        "application/xml", "text/xml" -> "xml"
        "application/yaml", "text/yaml" -> "yaml"
        else -> "txt"
    }
}

private fun isKnownTextExtension(value: String): Boolean =
    value.trim().removePrefix(".").lowercase() in setOf(
        "txt", "log", "ini", "conf", "cfg", "md", "markdown", "html", "htm",
        "csv", "tsv", "json", "xml", "yaml", "yml", "css", "js", "mjs", "ics",
        "sql", "kt", "java", "py", "sh"
    )

private fun previewResolvedFileName(rendered: String, extension: String): String {
    val safe = rendered
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .trim()
        .replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]+"), "_")
        .replace(Regex("[. ]+$"), "")
        .take(180)
        .ifBlank { "shareparser" }
    val ext = extension.trim().removePrefix(".").lowercase().replace(Regex("[^a-z0-9]+"), "").take(12)
    if (ext.isBlank()) return safe
    val dot = safe.lastIndexOf('.')
    val base = if (dot > 0) safe.substring(0, dot) else safe
    return "$base.$ext"
}

private fun safeFileName(name: String): String = name
    .trim()
    .replace(Regex("[^a-zA-Z0-9._-]+"), "-")
    .trim('-')
    .ifBlank { "shareparser-profile" }

private fun withConfirmation(action: ProcessingAction, value: Boolean): ProcessingAction = when (action) {
    is ProcessingAction.Calendar -> action.copy(confirmBeforeAutoRun = value)
    is ProcessingAction.Url -> action.copy(confirmBeforeAutoRun = value)
    is ProcessingAction.Share -> action.copy(confirmBeforeAutoRun = value)
    is ProcessingAction.Target -> action.copy(confirmBeforeAutoRun = value)
    is ProcessingAction.Webhook -> action.copy(confirmBeforeAutoRun = value)
    is ProcessingAction.Chain -> action.copy(confirmBeforeAutoRun = value)
}

@Composable
private fun ChainActionFields(action: ProcessingAction.Chain, allActions: List<ProcessingAction>, onChange: (ProcessingAction) -> Unit) {
    var adding by remember(action.id) { mutableStateOf(false) }
    var seconds by remember(action.id) { mutableStateOf((action.delayMs / 1000.0).toString().removeSuffix(".0")) }
    LaunchedEffect(action.delayMs) {
        val currentMs = seconds.replace(',', '.').toDoubleOrNull()?.times(1000)?.toLong()
        if (action.delayMs >= 0 && currentMs != action.delayMs) seconds = (action.delayMs / 1000.0).toString().removeSuffix(".0")
    }
    Text("Enthaltene Aktionen", fontWeight = FontWeight.SemiBold)
    val issue = runCatching { ActionChainRunner.validate(action, allActions) }.exceptionOrNull()?.message
    if (issue != null) Text(issue, color = MaterialTheme.colorScheme.error)
    if (action.actionIds.isEmpty()) Text("Noch keine Aktionen ausgewählt.")
    action.actionIds.forEachIndexed { index, id ->
        val child = allActions.firstOrNull { it.id == id }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(actionIcon(child?.icon.orEmpty()), null)
                    Spacer(Modifier.width(8.dp))
                    Text("${index + 1}. ${child?.friendlyName ?: "Fehlende Aktion"}", modifier = Modifier.weight(1f))
                }
                Row {
                    IconButton(enabled = index > 0, onClick = {
                        val ids = action.actionIds.toMutableList()
                        java.util.Collections.swap(ids, index, index - 1)
                        onChange(action.copy(actionIds = ids))
                    }) { Icon(Icons.Outlined.ArrowUpward, "Nach oben") }
                    IconButton(enabled = index < action.actionIds.lastIndex, onClick = {
                        val ids = action.actionIds.toMutableList()
                        java.util.Collections.swap(ids, index, index + 1)
                        onChange(action.copy(actionIds = ids))
                    }) { Icon(Icons.Outlined.ArrowDownward, "Nach unten") }
                    IconButton(onClick = { onChange(action.copy(actionIds = action.actionIds.filterIndexed { i, _ -> i != index })) }) {
                        Icon(Icons.Outlined.Delete, "Aus Kette entfernen")
                    }
                }
            }
        }
    }
    OutlinedButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, null); Text("Aktion hinzufügen") }
    if (adding) AlertDialog(
        onDismissRequest = { adding = false }, title = { Text("Aktion auswählen") },
        text = {
            val candidates = allActions.filter { ActionChainRunner.canAdd(action, it, allActions) }
            LazyColumn {
                if (candidates.isEmpty()) item { Text("Keine weiteren Aktionen verfügbar. Erstelle zuerst eine Aktion im Profil.") }
                items(candidates, key = { it.id }) { child ->
                    TextButton(onClick = { onChange(action.copy(actionIds = action.actionIds + child.id)); adding = false }) {
                        Icon(actionIcon(child.icon), null); Spacer(Modifier.width(8.dp)); Text(child.friendlyName)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { adding = false }) { Text("Schließen") } }
    )
    ActionChainMode.entries.forEach { mode ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(action.mode == mode, { onChange(action.copy(mode = mode)) })
            Text(if (mode == ActionChainMode.SEQUENTIAL) "Nacheinander" else "Parallel")
        }
    }
    if (action.mode == ActionChainMode.SEQUENTIAL) {
        val parsed = seconds.replace(',', '.').toDoubleOrNull()
        OutlinedTextField(value = seconds, onValueChange = { value ->
            seconds = value
            val valid = value.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..3600.0 }
            onChange(action.copy(delayMs = valid?.let { (it * 1000).toLong() } ?: -1))
        }, label = { Text("Verzögerung zwischen Aktionen (Sekunden)") },
            supportingText = { Text("0 bis 3600 Sekunden. 0 bedeutet ohne Pause.") },
            isError = parsed == null || !parsed.isFinite() || parsed !in 0.0..3600.0,
            singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    Text("Ein bewusster Start bestätigt die gesamte Kette. Bedingungen der enthaltenen Aktionen bleiben wirksam.", style = MaterialTheme.typography.bodySmall)
}
