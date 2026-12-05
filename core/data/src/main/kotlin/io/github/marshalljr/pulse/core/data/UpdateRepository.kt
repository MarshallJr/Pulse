package io.github.marshalljr.pulse.core.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Version de l'appli installée, fournie par le module app (BuildConfig). */
interface AppInfo {
    val versionName: String
    val applicationId: String

    /** Les builds de test (PR) ne se mettent pas à jour : ils ont leur propre identifiant. */
    val isDebug: Boolean
}

/** Release GitHub plus récente que l'appli installée. */
data class AppUpdate(
    val version: String,
    val pageUrl: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val notes: String?,
)

sealed interface UpdateState {
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class ReadyToInstall(val update: AppUpdate, val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Mises à jour depuis les releases GitHub publiques de MarshallJr/Pulse.
 *
 * L'APK est téléchargé dans le cache puis confié à l'installeur Android, qui demande toujours une confirmation.
 * La mise à jour garde les données (base, réglages, clé chiffrée) tant que la release est signée avec la même clé.
 */
@Singleton
class UpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val appInfo: AppInfo,
    private val clock: Clock,
) {
    private val json: Json = Json { ignoreUnknownKeys = true }
    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    val installedVersion: String get() = appInfo.versionName

    /** Interroge GitHub (une requête, sans compte) ; ne touche jamais au budget Garmin. */
    suspend fun check(): UpdateState {
        if (appInfo.isDebug) return UpdateState.UpToDate.also { mutableState.value = it }
        val current: UpdateState = mutableState.value
        if (current is UpdateState.Downloading || current is UpdateState.ReadyToInstall) return current
        mutableState.value = UpdateState.Checking
        val result: UpdateState = try {
            val update: AppUpdate? = fetchLatest()
            prefs.edit().putString(KEY_LAST_CHECK, LocalDate.now(clock).toString()).apply()
            if (update != null && isNewer(update.version, appInfo.versionName)) UpdateState.Available(update) else UpdateState.UpToDate
        } catch (error: IOException) {
            UpdateState.Failed("Impossible de joindre GitHub pour vérifier les mises à jour.")
        }
        mutableState.value = result
        return result
    }

    /** Vérification de fond, au plus une fois par jour. Renvoie la mise à jour à notifier (une seule fois par version). */
    suspend fun checkDailyForNotification(): AppUpdate? {
        if (appInfo.isDebug) return null
        if (prefs.getString(KEY_LAST_CHECK, null) == LocalDate.now(clock).toString()) return null
        val update: AppUpdate = (check() as? UpdateState.Available)?.update ?: return null
        if (prefs.getString(KEY_NOTIFIED_VERSION, null) == update.version) return null
        prefs.edit().putString(KEY_NOTIFIED_VERSION, update.version).apply()
        return update
    }

    suspend fun download(update: AppUpdate): UpdateState {
        mutableState.value = UpdateState.Downloading(update, 0f)
        val result: UpdateState = try {
            val file: File = withContext(Dispatchers.IO) { downloadApk(update) }
            UpdateState.ReadyToInstall(update, file)
        } catch (error: IOException) {
            UpdateState.Failed("Téléchargement interrompu : réessaie avec une connexion stable.")
        }
        mutableState.value = result
        return result
    }

    /** Android exige une autorisation ponctuelle « installer des applis inconnues » pour Pulse. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun allowInstallIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appInfo.applicationId}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(apk: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, "${appInfo.applicationId}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private suspend fun fetchLatest(): AppUpdate? = withContext(Dispatchers.IO) {
        val request: Request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Pulse/${appInfo.versionName}")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) throw IOException("GitHub ${response.code}")
            parseRelease(json.parseToJsonElement(response.body?.string().orEmpty()))
        }
    }

    private fun downloadApk(update: AppUpdate): File {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }
        val target = File(directory, "Pulse-${update.version}.apk")
        val request: Request = Request.Builder().url(update.apkUrl).header("User-Agent", "Pulse/${appInfo.versionName}").build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub ${response.code}")
            val body = response.body ?: throw IOException("Réponse vide")
            val total: Long = body.contentLength().takeIf { it > 0 } ?: update.apkSizeBytes
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastReported = 0f
                    while (true) {
                        val read: Int = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val progress: Float = if (total > 0) (copied.toFloat() / total).coerceIn(0f, 1f) else 0f
                        if (progress - lastReported >= 0.02f) {
                            lastReported = progress
                            mutableState.value = UpdateState.Downloading(update, progress)
                        }
                    }
                }
            }
        }
        if (update.apkSizeBytes > 0 && target.length() != update.apkSizeBytes) {
            target.delete()
            throw IOException("Taille inattendue")
        }
        return target
    }

    companion object {
        private const val LATEST_RELEASE_URL = "https://api.github.com/repos/MarshallJr/Pulse/releases/latest"
        private const val APK_MIME = "application/vnd.android.package-archive"
        private const val PREFS = "pulse_updates"
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_NOTIFIED_VERSION = "notified_version"

        /** Lit la réponse de `releases/latest` ; null si la release n'a pas d'APK. */
        fun parseRelease(root: JsonElement): AppUpdate? {
            val release = root as? JsonObject ?: return null
            val tag: String = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
            val asset: JsonObject = (release["assets"] as? JsonArray)
                ?.filterIsInstance<JsonObject>()
                ?.firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk") == true }
                ?: return null
            return AppUpdate(
                version = tag.removePrefix("v"),
                pageUrl = release["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null,
                apkSizeBytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                notes = release["body"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            )
        }

        /** Compare deux versions « 0.10.2 » numériquement ; les suffixes (« -debug ») sont ignorés. */
        fun isNewer(candidate: String, installed: String): Boolean {
            fun parts(version: String): List<Int> =
                version.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val a: List<Int> = parts(candidate)
            val b: List<Int> = parts(installed)
            for (i in 0 until maxOf(a.size, b.size)) {
                val diff: Int = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (diff != 0) return diff > 0
            }
            return false
        }
    }
}
