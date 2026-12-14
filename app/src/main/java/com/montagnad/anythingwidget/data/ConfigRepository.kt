package com.montagnad.anythingwidget.data

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.montagnad.anythingwidget.widget.AnythingWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId

data class LoadedBundle(
    val bundle: ConfigBundle,
    val source: String,
    val updatedAtMillis: Long,
    val warning: String? = null,
)

data class LoadedProfile(
    val profile: WidgetProfile,
    val bundle: ConfigBundle,
    val source: String,
    val updatedAtMillis: Long,
    val warning: String? = null,
)

/**
 * Resolve a configuração dos widgets seguindo a prioridade:
 * 1. URL remota (com cache da última resposta válida)
 * 2. config.json no diretório externo do app (enviado via adb/push-widget.ps1)
 * 3. JSON salvo no editor do app
 * 4. exemplo embutido em assets/sample_widget.json
 *
 * Cada arquivo pode ser um bundle com vários perfis ("widgets": [...]) ou um único
 * widget. Cada instância de widget na home fica vinculada a um perfil (id) salvo em
 * SharedPreferences ("binding_<appWidgetId>").
 */
class ConfigRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun sampleJson(): String = try {
        appContext.assets.open(SAMPLE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        Log.w(TAG, "Não foi possível ler $SAMPLE_ASSET", e)
        FALLBACK_JSON
    }

    fun localJson(): String = prefs.getString(KEY_LOCAL_JSON, null) ?: sampleJson()

    fun remoteUrl(): String = prefs.getString(KEY_REMOTE_URL, "") ?: ""

    fun externalConfigFile(): File =
        File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, EXTERNAL_CONFIG_NAME)

    /**
     * Salva o JSON editado no app. Remove o config.json externo (se existir) para
     * que a edição feita aqui passe a valer, já que o arquivo externo tem prioridade.
     */
    @Throws(ConfigException::class)
    fun saveFromEditor(json: String) {
        ConfigBundle.parse(json)
        runCatching {
            val external = externalConfigFile()
            if (external.exists()) external.delete()
        }
        prefs.edit()
            .putString(KEY_LOCAL_JSON, json)
            .putLong(KEY_LOCAL_UPDATED, System.currentTimeMillis())
            .apply()
    }

    /** Restaura o exemplo embutido no editor do app e devolve o JSON. */
    fun resetToSample(): String {
        val sample = sampleJson()
        saveFromEditor(sample)
        return sample
    }

    @Throws(ConfigException::class)
    fun saveRemoteUrl(url: String) {
        val clean = url.trim()
        if (clean.isNotEmpty()) {
            val lower = clean.lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                throw ConfigException("A URL precisa começar com http:// ou https://")
            }
        }
        val old = remoteUrl()
        val editor = prefs.edit().putString(KEY_REMOTE_URL, clean)
        if (old != clean) {
            editor.remove(KEY_REMOTE_CACHE).remove(KEY_REMOTE_CACHE_AT)
        }
        editor.apply()
    }

    /** Carrega o bundle ativo (todos os perfis), sem decidir qual widget usa qual. */
    suspend fun loadBundle(): LoadedBundle = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        var warning: String? = null

        // 1) URL remota
        val url = remoteUrl().trim()
        if (url.isNotEmpty()) {
            try {
                val json = httpGet(url)
                val bundle = ConfigBundle.parse(json, zone)
                val now = System.currentTimeMillis()
                prefs.edit()
                    .putString(KEY_REMOTE_CACHE, json)
                    .putLong(KEY_REMOTE_CACHE_AT, now)
                    .apply()
                return@withContext LoadedBundle(bundle, "URL remota", now)
            } catch (e: Exception) {
                warning = "Falha ao carregar a URL: ${e.message ?: e.javaClass.simpleName}"
            }

            val cached = prefs.getString(KEY_REMOTE_CACHE, null)
            if (!cached.isNullOrBlank()) {
                try {
                    return@withContext LoadedBundle(
                        bundle = ConfigBundle.parse(cached, zone),
                        source = "URL remota (cache)",
                        updatedAtMillis = prefs.getLong(KEY_REMOTE_CACHE_AT, 0L),
                        warning = warning,
                    )
                } catch (_: Exception) {
                    // cache corrompido: segue para as próximas fontes
                }
            }
        }

        // 2) config.json externo (adb)
        val external = externalConfigFile()
        if (external.isFile) {
            try {
                if (external.length() > MAX_CONFIG_BYTES) {
                    warning = appendWarning(warning, "config.json excede ${MAX_CONFIG_BYTES / 1024} KB e foi ignorado.")
                } else {
                    val bundle = ConfigBundle.parse(external.readText(Charsets.UTF_8), zone)
                    return@withContext LoadedBundle(bundle, "arquivo config.json", external.lastModified(), warning)
                }
            } catch (e: Exception) {
                Log.w(TAG, "config.json externo inválido", e)
                warning = appendWarning(warning, "config.json inválido: ${e.message}")
            }
        }

        // 3) editor do app
        val local = prefs.getString(KEY_LOCAL_JSON, null)
        if (!local.isNullOrBlank()) {
            try {
                return@withContext LoadedBundle(
                    bundle = ConfigBundle.parse(local, zone),
                    source = "editor do app",
                    updatedAtMillis = prefs.getLong(KEY_LOCAL_UPDATED, 0L),
                    warning = warning,
                )
            } catch (e: Exception) {
                warning = appendWarning(warning, "JSON local inválido: ${e.message}")
            }
        }

        // 4) exemplo embutido
        try {
            return@withContext LoadedBundle(
                bundle = ConfigBundle.parse(sampleJson(), zone),
                source = "exemplo embutido",
                updatedAtMillis = 0L,
                warning = warning,
            )
        } catch (_: Exception) {
            // usa o padrão do modelo
        }

        val fallback = WidgetProfile("default", "Anything Widget", WidgetConfig.DEFAULT)
        LoadedBundle(ConfigBundle(listOf(fallback)), "padrão", 0L, warning)
    }

    /** Carrega o bundle ativo e resolve (e persiste) qual perfil este widget deve usar. */
    suspend fun loadForWidget(appWidgetId: Int): LoadedProfile {
        val loaded = loadBundle()
        val profiles = loaded.bundle.profiles
        val current = if (appWidgetId >= 0) prefs.getString(bindingKey(appWidgetId), null) else null
        val others = otherBindings(appWidgetId)
        val chosenId = chooseProfileId(profiles, current, others)
        if (appWidgetId >= 0 && chosenId != current) {
            prefs.edit().putString(bindingKey(appWidgetId), chosenId).apply()
        }
        val profile = profiles.firstOrNull { it.id == chosenId } ?: profiles.first()
        return LoadedProfile(
            profile = profile,
            bundle = loaded.bundle,
            source = loaded.source,
            updatedAtMillis = loaded.updatedAtMillis,
            warning = loaded.warning,
        )
    }

    /** Perfil que o widget usa (ou passaria a usar) com o bundle informado, sem gravar binding. */
    fun effectiveProfileId(appWidgetId: Int, bundle: ConfigBundle): String {
        val current = prefs.getString(bindingKey(appWidgetId), null)
        return chooseProfileId(bundle.profiles, current, otherBindings(appWidgetId))
    }

    fun setBinding(appWidgetId: Int, profileId: String) {
        prefs.edit().putString(bindingKey(appWidgetId), profileId).apply()
    }

    /** IDs dos widgets deste app atualmente na tela inicial (ordenados). */
    fun activeWidgetIds(): List<Int> {
        return try {
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, AnythingWidgetReceiver::class.java)
            manager.getAppWidgetIds(component).toList().sorted()
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível listar os widgets ativos", e)
            emptyList()
        }
    }

    private fun otherBindings(appWidgetId: Int): Set<String> =
        activeWidgetIds()
            .filter { it != appWidgetId }
            .mapNotNull { prefs.getString(bindingKey(it), null) }
            .toSet()

    private fun bindingKey(appWidgetId: Int): String = "binding_$appWidgetId"

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 6_000
            conn.readTimeout = 6_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) throw ConfigException("HTTP $code")
            return conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > MAX_CONFIG_BYTES) {
                        throw ConfigException("resposta maior que ${MAX_CONFIG_BYTES / 1024} KB")
                    }
                }
                out.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun appendWarning(current: String?, extra: String): String =
        if (current.isNullOrBlank()) extra else "$current $extra"

    companion object {
        private const val TAG = "ConfigRepository"
        private const val PREFS_NAME = "anything_widget"
        private const val KEY_LOCAL_JSON = "local_json"
        private const val KEY_LOCAL_UPDATED = "local_updated_at"
        private const val KEY_REMOTE_URL = "remote_url"
        private const val KEY_REMOTE_CACHE = "remote_cache_json"
        private const val KEY_REMOTE_CACHE_AT = "remote_cache_at"
        private const val SAMPLE_ASSET = "sample_widget.json"
        private const val EXTERNAL_CONFIG_NAME = "config.json"
        private const val MAX_CONFIG_BYTES = 64 * 1024

        private val FALLBACK_JSON =
            """{"widgets":[{"id":"default","name":"Anything Widget","layout":"blocks","blocks":[{"type":"text","text":"Anything Widget","size":18,"weight":"bold"},{"type":"spacer"},{"type":"text","text":"Edite o widget.json e rode scripts/push-widget.ps1","size":11,"color":"#9A9AA5"}]}]}"""
    }
}
