package cc.stkmn.shareparser.share

import android.content.Context
import cc.stkmn.shareparser.engine.ActionChainRunner
import cc.stkmn.shareparser.engine.ActionRunPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.util.Collections
import cc.stkmn.shareparser.data.FailureReport
import cc.stkmn.shareparser.data.PendingShareStore
import cc.stkmn.shareparser.data.ProcessingAction
import cc.stkmn.shareparser.data.Profile
import cc.stkmn.shareparser.data.ProfileRepository
import cc.stkmn.shareparser.data.SharedPayload
import cc.stkmn.shareparser.data.ShareSelectionMode
import cc.stkmn.shareparser.data.WebhookMode
import cc.stkmn.shareparser.engine.ActionConditionEvaluator
import cc.stkmn.shareparser.engine.ActionExecutor
import cc.stkmn.shareparser.engine.GuidedRuleFactory
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import cc.stkmn.shareparser.engine.ParserEngine
import cc.stkmn.shareparser.engine.ProcessingException
import cc.stkmn.shareparser.notify.FailureNotifier
import cc.stkmn.shareparser.notify.WarningNotifier
import java.util.UUID

class ShareCoordinator(context: Context) {
    companion object {
        private val executionScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        const val EXTRA_PROFILE_ID = "__shareparser_extra__"
        const val SELECT_PROFILE_ACTION_ID = "__select_profile__"
        private const val EXTRA_MAP = "__extra_map__"
        private const val EXTRA_WEB = "__extra_web__"
        private const val EXTRA_PHONE = "__extra_phone__"
        private const val EXTRA_EMAIL = "__extra_email__"
        private const val EXTRA_FILE = "__extra_file__"
        private const val EXTRA_CUSTOM_WEB = "__extra_custom_web__"

        fun isExtraChoice(choice: Choice): Boolean = choice.profileId == EXTRA_PROFILE_ID
    }
    private val appContext = context.applicationContext
    private val repository = ProfileRepository(appContext)
    private val parser = ParserEngine()

    data class Choice(
        val profileId: String,
        val actionId: String,
        val profileName: String,
        val actionName: String,
        val icon: String
    ) {
        fun label(showProfile: Boolean): String = when {
            actionId == SELECT_PROFILE_ACTION_ID -> profileName
            showProfile -> "$profileName · $actionName"
            else -> actionName
        }
    }

    fun matchingProfiles(payload: SharedPayload): List<Profile> = parser.matchingProfiles(payload, repository.profiles())

    fun profileChoices(payload: SharedPayload): List<Choice> =
        profileChoices(matchingProfiles(payload))

    fun profileChoices(matches: List<Profile>): List<Choice> = matches.map { profile ->
            Choice(
                profileId = profile.id,
                actionId = SELECT_PROFILE_ACTION_ID,
                profileName = profile.name,
                actionName = "Profil auswählen",
                icon = "tune"
            )
        }

    fun choicesForProfile(
        payload: SharedPayload,
        profileId: String,
        mode: ShareSelectionMode = ShareSelectionMode.APP
    ): List<Choice> {
        val profile = matchingProfiles(payload).firstOrNull { it.id == profileId } ?: return emptyList()
        return choicesForMatch(payload, profile, mode)
    }

    private fun choicesForMatch(payload: SharedPayload, profile: Profile, mode: ShareSelectionMode): List<Choice> {
        val values = parser.extract(payload, profile)
        return profile.actions
            .filter(ActionRunPolicy::isSelectable)
            .filter { action -> ActionConditionEvaluator.isAvailable(action, profile.actions, values) }
            .filter { action ->
                when (mode) {
                    ShareSelectionMode.APP -> true
                    ShareSelectionMode.OVERLAY -> actionShownInOverlay(action)
                    ShareSelectionMode.NOTIFICATION -> actionShownInNotification(action)
                }
            }
            .map { action ->
                Choice(
                    profileId = profile.id,
                    actionId = action.id,
                    profileName = profile.name,
                    actionName = action.friendlyName,
                    icon = action.icon
                )
            }
    }

    fun choices(
        payload: SharedPayload,
        mode: ShareSelectionMode = ShareSelectionMode.APP
    ): List<Choice> {
        val profileChoices = matchingProfiles(payload).flatMap { profile ->
            choicesForMatch(payload, profile, mode)
        }
        return if (mode == ShareSelectionMode.APP) profileChoices + extraChoices(payload) else profileChoices
    }

    // Derive both lists from a single extraction per matching profile.
    fun selection(payload: SharedPayload, matches: List<Profile>, mode: ShareSelectionMode): Pair<List<Choice>, List<Choice>> {
        val available = matches.flatMap { choicesForMatch(payload, it, ShareSelectionMode.APP) }
        val all = available + extraChoices(payload)
        if (mode == ShareSelectionMode.APP) return all to all
        val visible = matches.flatMap { profile ->
            profile.actions.filter { action ->
                if (mode == ShareSelectionMode.OVERLAY) actionShownInOverlay(action)
                else actionShownInNotification(action)
            }.map { profile.id to it.id }
        }.toSet()
        return all to available.filter { (it.profileId to it.actionId) in visible }
    }

    private fun extraChoices(payload: SharedPayload): List<Choice> {
        val settings = repository.settings()
        val candidates = GuidedRuleFactory.candidates(payload)
        val address = candidates.firstOrNull { it.suggestedKey == "adresse" }?.value
        val web = candidates.firstOrNull { it.suggestedKey == "link" && !it.value.startsWith("mailto:", true) && !it.value.startsWith("tel:", true) }?.value
        val phone = candidates.firstOrNull { it.suggestedKey == "telefon" }?.value
        val email = candidates.firstOrNull { it.suggestedKey == "email" }?.value
        return buildList {
            if (settings.extraShareFileOpen && payload.fileName.isNotBlank()) {
                add(Choice(EXTRA_PROFILE_ID, EXTRA_FILE, "ShareParser", "Datei direkt öffnen", "description"))
            }
            if (settings.extraShareCustomWeb && settings.extraShareCustomWebUrl.isNotBlank()) {
                add(
                    Choice(
                        EXTRA_PROFILE_ID,
                        EXTRA_CUSTOM_WEB,
                        "ShareParser",
                        settings.extraShareCustomWebName.ifBlank { "Eigenes Web-Ziel" },
                        "link"
                    )
                )
            }
        }
    }

    private fun executeExtra(payload: SharedPayload, actionId: String): Boolean {
        val settings = repository.settings()
        val candidates = GuidedRuleFactory.candidates(payload)
        val address = candidates.firstOrNull { it.suggestedKey == "adresse" }?.value.orEmpty()
        val web = candidates.firstOrNull { it.suggestedKey == "link" && !it.value.startsWith("mailto:", true) && !it.value.startsWith("tel:", true) }?.value.orEmpty()
        val phone = candidates.firstOrNull { it.suggestedKey == "telefon" }?.value.orEmpty()
        val email = candidates.firstOrNull { it.suggestedKey == "email" }?.value.orEmpty()
        val values = mapOf(
            "input" to payload.combined,
            "text" to payload.text,
            "subject" to payload.subject,
            "source_app" to payload.sourceApp,
            "source_package" to payload.sourcePackage,
            "file_name" to payload.fileName,
            "mime_type" to payload.mimeType,
            "target" to payload.target,
            "target_type" to payload.targetType,
            "shared_address" to address,
            "shared_web" to web,
            "shared_phone" to phone,
            "shared_email" to email
        )
        val action: ProcessingAction = when (actionId) {
            EXTRA_MAP -> {
                val address = candidates.firstOrNull { it.suggestedKey == "adresse" }?.value ?: return false
                val encoded = URLEncoder.encode(address, StandardCharsets.UTF_8.toString())
                ProcessingAction.Url(EXTRA_MAP, "Adresse in Karten-App öffnen", "map", urlTemplate = "geo:0,0?q=$encoded")
            }
            EXTRA_WEB -> {
                val url = candidates.firstOrNull { it.suggestedKey == "link" && !it.value.startsWith("mailto:", true) && !it.value.startsWith("tel:", true) }?.value ?: return false
                ProcessingAction.Url(EXTRA_WEB, "Web-Link öffnen", "link", urlTemplate = if (url.startsWith("www.", true)) "https://$url" else url)
            }
            EXTRA_PHONE -> {
                val raw = candidates.firstOrNull { it.suggestedKey == "telefon" }?.value ?: return false
                val value = if (raw.startsWith("tel:", true)) raw else "tel:" + raw.filter { it.isDigit() || it == '+' }
                ProcessingAction.Url(EXTRA_PHONE, "Telefonnummer öffnen", "phone", urlTemplate = value)
            }
            EXTRA_EMAIL -> {
                val raw = candidates.firstOrNull { it.suggestedKey == "email" }?.value ?: return false
                val value = if (raw.startsWith("mailto:", true)) raw else "mailto:$raw"
                ProcessingAction.Url(EXTRA_EMAIL, "E-Mail öffnen", "mail", urlTemplate = value)
            }
            EXTRA_FILE -> {
                val ext = payload.fileName.substringAfterLast('.', "txt").lowercase().take(12)
                ProcessingAction.Share(
                    id = EXTRA_FILE,
                    friendlyName = "Datei direkt öffnen",
                    icon = "description",
                    textTemplate = "{{text}}",
                    subjectTemplate = "{{subject}}",
                    asFile = true,
                    fileMode = cc.stkmn.shareparser.data.TextFileMode.OPEN,
                    fileNameTemplate = payload.fileName,
                    fileExtension = ext
                )
            }
            EXTRA_CUSTOM_WEB -> ProcessingAction.Url(
                id = EXTRA_CUSTOM_WEB,
                friendlyName = settings.extraShareCustomWebName.ifBlank { "Eigenes Web-Ziel" },
                icon = "link",
                urlTemplate = settings.extraShareCustomWebUrl
            )
            else -> return false
        }
        return try {
            val result = ActionExecutor(appContext, settings).execute(action, values)
            WarningNotifier.show(appContext, result.warnings)
            true
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            val processing = error as? ProcessingException
            val report = FailureReport(
                id = UUID.randomUUID().toString(),
                profileId = null,
                profileName = "ShareParser",
                actionId = actionId,
                message = processing?.userMessage ?: "Zusätzliche Teilaktion fehlgeschlagen.",
                technicalDetails = processing?.technicalDetails ?: error.stackTraceToString(),
                failingField = processing?.failingField,
                inputPreview = payload.combined.take(2000),
                createdAtEpochMs = System.currentTimeMillis()
            )
            runCatching { repository.saveFailure(report) }
            FailureNotifier.show(appContext, report)
            false
        }
    }

    private fun actionShownInOverlay(action: ProcessingAction): Boolean = when (action) {
        is ProcessingAction.Calendar -> action.showInOverlay
        is ProcessingAction.Url -> action.showInOverlay
        is ProcessingAction.Share -> action.showInOverlay
        is ProcessingAction.Chain -> action.showInOverlay
        is ProcessingAction.Target -> action.showInOverlay
        is ProcessingAction.Webhook -> action.showInOverlay
    }

    private fun actionShownInNotification(action: ProcessingAction): Boolean = when (action) {
        is ProcessingAction.Calendar -> action.showInNotification
        is ProcessingAction.Url -> action.showInNotification
        is ProcessingAction.Share -> action.showInNotification
        is ProcessingAction.Chain -> action.showInNotification
        is ProcessingAction.Target -> action.showInNotification
        is ProcessingAction.Webhook -> action.showInNotification
    }

    fun execute(payload: SharedPayload, profileId: String, actionId: String): Boolean {
        if (profileId == EXTRA_PROFILE_ID) {
            executionScope.launch(Dispatchers.IO) { executeExtra(payload, actionId) }
            return true
        }
        val profile = repository.profiles().firstOrNull { it.id == profileId } ?: return false
        val action = profile.actions.firstOrNull { it.id == actionId } ?: return false
        return execute(payload, profile, action)
    }

    suspend fun executeAwait(payload: SharedPayload, profileId: String, actionId: String): Boolean = withContext(Dispatchers.IO) {
        if (profileId == EXTRA_PROFILE_ID) return@withContext executeExtra(payload, actionId)
        val profile = repository.profiles().firstOrNull { it.id == profileId } ?: return@withContext false
        val action = profile.actions.firstOrNull { it.id == actionId } ?: return@withContext false
        executeInternal(payload, profile, action)
    }
    suspend fun executePendingAwait(pendingId: String, profileId: String, actionId: String): Boolean {
        val store = PendingShareStore(appContext)
        val pending = store.get(pendingId) ?: return false
        val result = executeAwait(pending.payload, profileId, actionId)
        if (result) store.remove(pendingId)
        return result
    }

    fun executePending(pendingId: String, profileId: String, actionId: String, consume: Boolean = true): Boolean {
        val store = PendingShareStore(appContext)
        val pending = store.get(pendingId) ?: return false
        val result = execute(pending.payload, profileId, actionId)
        if (consume && result) store.remove(pendingId)
        return result
    }

    fun executeAlwaysWebhooks(payload: SharedPayload, profiles: List<Profile> = matchingProfiles(payload)) {
        profiles.forEach { profile ->
            profile.actions
                .filterIsInstance<ProcessingAction.Webhook>()
                .filter(ActionRunPolicy::isAutomaticWebhook)
                .forEach { action ->
                    executionScope.launch {
                        var succeeded = false
                        repeat(3) { attempt ->
                            if (!succeeded) {
                                succeeded = withContext(Dispatchers.IO) { executeInternal(payload, profile, action, notifyFailure = attempt == 2, backgroundMode = true) }
                                if (!succeeded && attempt < 2) delay(if (attempt == 0) 2_000L else 5_000L)
                            }
                        }
                    }
                }
        }
    }

    fun mayRunAutomatically(profileId: String, actionId: String): Boolean =
        repository.profiles().firstOrNull { it.id == profileId }?.actions
            ?.firstOrNull { it.id == actionId }?.let(ActionRunPolicy::mayRunAutomatically) == true

    fun execute(payload: SharedPayload, profile: Profile, action: ProcessingAction): Boolean {
        executionScope.launch(Dispatchers.IO) { executeInternal(payload, profile, action) }
        return true
    }

    private suspend fun executeInternal(
        payload: SharedPayload,
        profile: Profile,
        action: ProcessingAction,
        notifyFailure: Boolean = true,
        backgroundMode: Boolean = false
    ): Boolean {
        return try {
            val extracted = parser.extract(payload, profile)
            if (!ActionConditionEvaluator.isAvailable(action, profile.actions, extracted)) {
                return true
            }
            val warnings = Collections.synchronizedList(mutableListOf<String>())
            val executor = ActionExecutor(appContext, repository.settings(), backgroundMode)
            ActionChainRunner.run(action, profile.actions, extracted) { child ->
                withContext(Dispatchers.IO) { warnings.addAll(executor.execute(child, extracted).warnings) }
            }
            WarningNotifier.show(appContext, warnings.toList())
            true
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            val processing = error as? ProcessingException
            val report = FailureReport(
                id = UUID.randomUUID().toString(),
                profileId = profile.id,
                profileName = profile.name,
                actionId = action.id,
                message = processing?.userMessage ?: (error as? IllegalArgumentException)?.message ?: "Verarbeitung fehlgeschlagen.",
                technicalDetails = processing?.technicalDetails ?: error.stackTraceToString(),
                failingField = processing?.failingField,
                inputPreview = payload.combined.take(2000),
                createdAtEpochMs = System.currentTimeMillis()
            )
            if (notifyFailure) {
                runCatching { repository.saveFailure(report) }
                FailureNotifier.show(appContext, report)
            }
            false
        }
    }
}
