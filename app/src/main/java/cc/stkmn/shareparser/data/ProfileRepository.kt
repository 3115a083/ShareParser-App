package cc.stkmn.shareparser.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProfileRepository(context: Context) {
    companion object { private val writeLock = Any() }
    private val appContext = context.applicationContext

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }
    private val file get() = File(appContext.filesDir, "profiles.json")
    private val failureFile get() = File(appContext.filesDir, "failure.json")
    private val settingsFile get() = File(appContext.filesDir, "settings.json")

    fun readProfiles(): List<Profile> = synchronized(writeLock) {
        val source = android.util.AtomicFile(file)
        if (!file.exists() && !File(file.path + ".bak").exists()) emptyList()
        else json.decodeFromString<List<Profile>>(source.readFully().decodeToString(throwOnInvalidSequence = true))
    }

    // Read-only share paths fail closed. No writer may use this fallback.
    fun profiles(): List<Profile> = try { readProfiles() } catch (_: Exception) { emptyList() }

    private fun updateProfiles(change: (List<Profile>) -> List<Profile>) = synchronized(writeLock) {
        val previous = readProfiles()
        val updated = change(previous)
        if (previous != updated) {
            val storage = android.util.AtomicFile(file)
            val bytes = json.encodeToString(updated).toByteArray()
            val stream = storage.startWrite()
            try {
                stream.write(bytes)
                stream.fd.sync()
                storage.finishWrite(stream)
            } catch (failure: Exception) {
                storage.failWrite(stream)
                throw failure
            }
            check(storage.readFully().contentEquals(bytes))
        }
    }

    fun save(profile: Profile) = updateProfiles { profiles ->
        profiles.filterNot { it.id == profile.id } + profile
    }

    fun setEnabled(id: String, enabled: Boolean) = updateProfiles { profiles ->
        val profile = profiles.firstOrNull { it.id == id }
        if (profile == null) profiles else profiles.filterNot { it.id == id } + profile.copy(enabled = enabled)
    }

    fun delete(id: String) {
        updateProfiles { profiles -> profiles.filterNot { it.id == id } }
        ProfileExampleStore(appContext).delete(id)
    }

    fun create(name: String): Profile = Profile(id = UUID.randomUUID().toString(), name = name)

    fun export(profile: Profile): String = json.encodeToString(ProfileBundle(profile = profile))

    fun decodeBundle(text: String, assignNewId: Boolean = false): Profile {
        val bundle = json.decodeFromString<ProfileBundle>(text)
        require(bundle.schemaVersion in 1..14) { "Unsupported profile schema ${bundle.schemaVersion}" }
        return if (assignNewId) bundle.profile.copy(id = UUID.randomUUID().toString()) else bundle.profile
    }

    fun import(text: String): Profile {
        val imported = decodeBundle(text, assignNewId = true)
        save(imported)
        return imported
    }

    fun settings(): AppSettings = runCatching {
        if (!settingsFile.exists()) AppSettings() else json.decodeFromString<AppSettings>(settingsFile.readText())
    }.getOrDefault(AppSettings())

    fun saveSettings(settings: AppSettings) = writeAtomic(settingsFile, json.encodeToString(settings))

    fun saveFailure(report: FailureReport) = writeAtomic(failureFile, json.encodeToString(report))

    fun lastFailure(): FailureReport? = runCatching {
        if (!failureFile.exists()) null else json.decodeFromString<FailureReport>(failureFile.readText())
    }.getOrNull()

    private fun writeAtomic(target: File, content: String): Unit = synchronized(writeLock) {
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) {
            target.writeText(content)
            temp.delete()
        }
    }
}
