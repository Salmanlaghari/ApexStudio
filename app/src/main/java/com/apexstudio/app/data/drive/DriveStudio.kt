package com.apexstudio.app.data.drive

import android.content.Context
import android.util.Log
import com.apexstudio.app.BuildConfig
import com.apexstudio.app.data.fx.DownloadedEffectRepository
import com.apexstudio.app.data.packs.download.DownloadEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Backend for the Google Drive folder "ApexStudio Filters Effects"
 * (`1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys`).
 *
 * Every filter and effect is one GLSL fragment shader file (`.frag`) plus one
 * manifest. The app fetches the manifest, shows its items, and downloads only
 * the item the user taps. Every shader is size-bounded (1 MiB), SHA-256 pinned,
 * cached on disk, re-verified before use, and checked by [ShaderSourceValidator].
 * The manifest file id is NOT hardcoded: set `APEX_DRIVE_MANIFEST_ID` (env var
 * or local.properties) after uploading the manifest.
 */
object DriveStudioRepository {
    const val FOLDER_ID = "1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys"
    const val FOLDER_URL = "https://drive.google.com/drive/folders/$FOLDER_ID"
    const val MANIFEST_FILE_NAME = "apexstudio-drive-manifest.json"
    const val MANIFEST_SCHEMA = "apexstudio_drive_v1"
    const val SHADER_FORMAT = "glsl_shader_v1"

    /** One filter/effect shader file may not exceed 1 MiB. */
    const val MAX_ITEM_BYTES = 1024L * 1024L
    const val MAX_MANIFEST_BYTES = 512L * 1024L
    const val MAX_MANIFEST_ITEMS = 400
    const val FILTER_ID_PREFIX = "drive_filter_"
    const val EFFECT_ID_PREFIX = "drive_fx_"

    private const val TAG = "DriveStudio"
    private const val CACHE_DIR = "drive_studio"
    private const val MANIFEST_CACHE = "manifest.json"
    private val SAFE_ID = Regex("[a-z0-9][a-z0-9_-]{1,48}")
    private val SAFE_FILE_ID = Regex("[A-Za-z0-9_-]{10,200}")
    private val SAFE_HASH = Regex("[0-9a-f]{64}")
    private val SAFE_CATEGORY = Regex("[a-zA-Z0-9 &_-]{1,40}")
    private val SAFE_RAW_URL = Regex(
        "https://raw\\.githubusercontent\\.com/Salmanlaghari/ApexStudio/[A-Za-z0-9._/-]+/packs/drive-studio/dist/shaders/[a-z0-9_-]+\\.frag",
    )

    enum class Kind(val wire: String) { FILTER("filter"), EFFECT("effect") }

    data class DriveStudioItem(
        val id: String,
        val name: String,
        val kind: Kind,
        val category: String,
        val description: String,
        /** GitHub raw URL of this item's .frag file, from the manifest. */
        val url: String,
        val fileName: String,
        val sizeBytes: Long,
        val sha256: String,
        val format: String,
        val isNew: Boolean,
        val isAnimated: Boolean,
        val uniforms: List<String>,
    ) {
        val filterPresetId: String get() = FILTER_ID_PREFIX + id
        val effectId: String get() = EFFECT_ID_PREFIX + id
        val registryId: String get() = if (kind == Kind.FILTER) filterPresetId else effectId
    }

    data class DriveStudioManifest(val items: List<DriveStudioItem>, val updatedAt: String)

    sealed interface ManifestState {
        data object NotConfigured : ManifestState
        data object Loading : ManifestState
        data class Ready(
            val fromCache: Boolean,
            val offlineMessage: String? = null,
        ) : ManifestState
        data class Failed(val message: String, val canRetry: Boolean = true) : ManifestState
    }

    sealed interface ItemState {
        data object Available : ItemState
        data class Downloading(val fraction: Float) : ItemState
        data object Downloaded : ItemState
        data class Failed(val message: String, val canRetry: Boolean = true) : ItemState
    }

    /** Allows tests to supply a local fake instead of a network request. */
    interface FileFetcher {
        suspend fun fetch(
            url: String,
            destFile: File,
            expectedSha256: String,
            onProgress: (done: Long, total: Long) -> Unit,
        ): DownloadEngine.Result
    }

    object EngineFetcher : FileFetcher {
        override suspend fun fetch(
            url: String,
            destFile: File,
            expectedSha256: String,
            onProgress: (done: Long, total: Long) -> Unit,
        ): DownloadEngine.Result = DownloadEngine.download(url, destFile, expectedSha256, onProgress)
    }

    private val _manifestState = MutableStateFlow<ManifestState>(ManifestState.NotConfigured)
    val manifestState: StateFlow<ManifestState> = _manifestState.asStateFlow()

    private val _items = MutableStateFlow<List<DriveStudioItem>>(emptyList())
    val items: StateFlow<List<DriveStudioItem>> = _items.asStateFlow()

    private val _itemStates = MutableStateFlow<Map<String, ItemState>>(emptyMap())
    val itemStates: StateFlow<Map<String, ItemState>> = _itemStates.asStateFlow()

    private val refreshMutex = Mutex()
    private val itemMutex = Mutex()
    @Volatile private var lastRefreshMs = 0L
    @Volatile internal var manifestIdOverride: String? = null

    fun manifestFileId(): String = manifestIdOverride ?: BuildConfig.DRIVE_MANIFEST_FILE_ID.trim()

    /** Full manifest URL override (gradle.properties / env APEX_DRIVE_MANIFEST_URL). */
    fun manifestUrlOverride(): String {
        val url = BuildConfig.DRIVE_MANIFEST_URL.trim()
        return if (url.startsWith("https://drive.google.com/")) url else ""
    }

    fun manifestUrl(): String =
        manifestUrlOverride().takeIf { it.isNotBlank() } ?: directDownloadUrl(manifestFileId())

    fun isConfigured(): Boolean = manifestUrlOverride().isNotBlank() || SAFE_FILE_ID.matches(manifestFileId())

    /** Direct per-file Drive URL. No share-page scrape and no invented file ids. */
    fun directDownloadUrl(fileId: String): String {
        require(SAFE_FILE_ID.matches(fileId)) { "Unsafe Drive file id" }
        return "https://drive.google.com/uc?export=download&id=" +
            URLEncoder.encode(fileId, "UTF-8")
    }

    fun cacheDir(context: Context): File = File(context.filesDir, CACHE_DIR)
    fun itemsDir(context: Context): File = File(cacheDir(context), "items")
    fun manifestCacheFile(context: Context): File = File(cacheDir(context), MANIFEST_CACHE)

    /** Frozen, ordered catalog: every new item keeps the manifest order. */
    fun parseManifest(text: String): DriveStudioManifest {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES) { "Manifest is too large" }
        val root = JSONObject(text)
        require(root.optString("schema") == MANIFEST_SCHEMA) { "Unsupported Drive manifest schema" }
        require(root.optInt("version", 0) == 1) { "Unsupported Drive manifest version" }
        val folder = root.optString("folderId")
        require(folder.isBlank() || folder == FOLDER_ID) { "Manifest folder does not match" }
        val items = root.optJSONArray("items") ?: JSONArray()
        require(items.length() in 1..MAX_MANIFEST_ITEMS) { "Manifest must list 1 to $MAX_MANIFEST_ITEMS items" }
        val seen = mutableSetOf<String>()
        val parsed = (0 until items.length()).map { index ->
            val item = parseItem(items.getJSONObject(index))
            require(seen.add(item.id)) { "Duplicate Drive item id" }
            item
        }
        return DriveStudioManifest(
            items = parsed,
            updatedAt = root.optString("updatedAt"),
        )
    }

    private fun parseItem(o: JSONObject): DriveStudioItem {
        val id = o.optString("id").trim()
        require(SAFE_ID.matches(id)) { "Unsafe Drive item id" }
        val name = o.optString("name").trim()
        require(name.isNotBlank() && name.length <= 60) { "Invalid Drive item name" }
        val kind = when (o.optString("kind")) {
            Kind.FILTER.wire -> Kind.FILTER
            Kind.EFFECT.wire -> Kind.EFFECT
            else -> throw IllegalArgumentException("Invalid Drive item kind")
        }
        val category = o.optString("category").trim()
        require(SAFE_CATEGORY.matches(category)) { "Invalid Drive item category" }
        val description = o.optString("description").trim()
        require(description.length <= 240) { "Drive item description is too long" }
        val url = o.optString("url").trim()
        require(SAFE_RAW_URL.matches(url)) { "Invalid shader raw URL" }
        val fileName = o.optString("fileName").trim()
        require(fileName.isNotBlank() && fileName.length <= 120) { "Invalid Drive file name" }
        require('\\' !in fileName && '/' !in fileName && fileName != "." && fileName != "..") {
            "Unsafe Drive file name"
        }
        require(fileName.endsWith(".frag")) { "Drive shader files must end with .frag" }
        require(url.endsWith("/$fileName")) { "Shader URL does not match its file name" }
        val sizeBytes = o.optLong("sizeBytes", -1L)
        require(sizeBytes in 1L..MAX_ITEM_BYTES) { "Drive item exceeds the 1 MiB limit" }
        val sha256 = o.optString("sha256").lowercase()
        require(SAFE_HASH.matches(sha256)) { "Invalid Drive item SHA-256" }
        val format = o.optString("format")
        require(format == SHADER_FORMAT) { "Unsupported Drive item format" }
        val isNew = o.optBoolean("isNew", true)
        val isAnimated = o.optBoolean("isAnimated", kind == Kind.EFFECT)
        val uniforms = mutableListOf<String>()
        o.optJSONArray("uniforms")?.let { array ->
            for (i in 0 until array.length()) {
                val uniform = array.optString(i)
                require(uniform in ShaderSourceValidator.ALLOWED) { "Disallowed uniform in manifest" }
                uniforms += uniform
            }
        }
        return DriveStudioItem(
            id = id,
            name = name,
            kind = kind,
            category = category,
            description = description,
            url = url,
            fileName = fileName,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            format = format,
            isNew = isNew,
            isAnimated = isAnimated,
            uniforms = uniforms,
        )
    }

    /**
     * Loads the cached manifest (if any), registers cached verified shaders, then
     * refreshes the manifest from Drive. A network failure keeps the cache usable
     * and reports a clear offline message instead of crashing.
     */
    suspend fun refresh(
        context: Context,
        fetcher: FileFetcher = EngineFetcher,
        forceRefresh: Boolean = true,
    ): ManifestState = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            if (!isConfigured()) {
                _manifestState.value = ManifestState.NotConfigured
                return@withLock ManifestState.NotConfigured
            }
            val cached = readCachedManifest(context)
            if (cached != null) {
                _items.value = cached.items
                registerCachedItems(context, cached.items)
                _manifestState.value = ManifestState.Ready(fromCache = true)
            } else {
                _manifestState.value = ManifestState.Loading
            }
            val now = System.currentTimeMillis()
            if (!forceRefresh && cached != null && now - lastRefreshMs < 30_000L) {
                return@withLock _manifestState.value
            }

            val fetchFile = File(cacheDir(context), "manifest.fetch")
            fetchFile.parentFile?.mkdirs()
            if (fetchFile.exists()) runCatching { runCatching { fetchFile.delete() } }
            val result = runCatching {
                fetcher.fetch(manifestUrl(), fetchFile, "") { _, _ -> }
            }.getOrElse { DownloadEngine.Result.Failed(it.message ?: "Network error") }
            val state = when (result) {
                is DownloadEngine.Result.Success -> {
                    val bytes = runCatching {
                        fetchFile.takeIf { it.isFile && it.length() in 1L..MAX_MANIFEST_BYTES }
                            ?.readBytes()
                    }.getOrNull()
                    val manifest = bytes?.let {
                        runCatching { parseManifest(it.toString(Charsets.UTF_8)) }.getOrNull()
                    }
                    if (manifest == null) {
                        runCatching { fetchFile.delete() }
                        ManifestState.Failed("Drive manifest is not valid. Check the uploaded file.")
                    } else {
                        val cache = manifestCacheFile(context)
                        cache.parentFile?.mkdirs()
                        if (cache.exists()) runCatching { cache.delete() }
                        if (!fetchFile.renameTo(cache)) {
                            runCatching { cache.writeBytes(bytes) }
                            runCatching { fetchFile.delete() }
                        }
                        _items.value = manifest.items
                        registerCachedItems(context, manifest.items)
                        lastRefreshMs = System.currentTimeMillis()
                        ManifestState.Ready(fromCache = false)
                    }
                }
                is DownloadEngine.Result.Failed -> {
                    runCatching { fetchFile.delete() }
                    if (cached != null) {
                        ManifestState.Ready(
                            fromCache = true,
                            offlineMessage = "You are offline. Showing the saved catalog.",
                        )
                    } else {
                        ManifestState.Failed(
                            "Could not load the Drive catalog. Check your connection and retry.",
                            canRetry = result.canRetry,
                        )
                    }
                }
            }
            _manifestState.value = state
            state
        }
    }

    fun readCachedManifest(context: Context): DriveStudioManifest? = runCatching {
        val file = manifestCacheFile(context)
        if (!file.isFile || file.length() !in 1L..MAX_MANIFEST_BYTES) return null
        parseManifest(file.readText())
    }.getOrNull()

    private fun entryFor(context: Context, item: DriveStudioItem, file: File, source: String): DownloadedShaderStore.Entry =
        DownloadedShaderStore.Entry(
            id = item.registryId,
            itemId = item.id,
            name = item.name,
            kind = item.kind,
            category = item.category,
            description = item.description,
            source = source,
            sizeBytes = item.sizeBytes,
            sha256 = item.sha256,
            isAnimated = item.isAnimated,
            file = file,
        )

    /** Registers verified cached files only; corrupt files are ignored and stay undownloaded. */
    private fun registerCachedItems(context: Context, items: List<DriveStudioItem>) {
        val entries = mutableListOf<DownloadedShaderStore.Entry>()
        val states = _itemStates.value.toMutableMap()
        items.forEach { item ->
            val file = itemFile(context, item)
            val valid = file.isFile && file.length() == item.sizeBytes &&
                file.length() in 1L..MAX_ITEM_BYTES &&
                runCatching { sha256(file.readBytes()) == item.sha256 }.getOrDefault(false)
            if (!valid) {
                if (file.exists()) runCatching { file.delete() }
                states[item.id] = ItemState.Available
                return@forEach
            }
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            if (text == null || !ShaderSourceValidator.isValid(text)) {
                runCatching { file.delete() }
                states[item.id] = ItemState.Available
            } else {
                entries += entryFor(context, item, file, text)
                states[item.id] = ItemState.Downloaded
            }
        }
        DownloadedShaderStore.replaceAll(entries)
        _itemStates.value = states
    }

    /** Downloads only [item]; a failed, partial or malformed file is never registered. */
    suspend fun downloadItem(
        context: Context,
        item: DriveStudioItem,
        fetcher: FileFetcher = EngineFetcher,
    ): ItemState = withContext(Dispatchers.IO) {
        itemMutex.withLock {
            val current = _itemStates.value[item.id]
            if (current is ItemState.Downloading) return@withLock current
            if (current == ItemState.Downloaded) {
                val cached = cachedVerified(context, item)
                if (cached != null) return@withLock ItemState.Downloaded
            }
            _itemStates.value = _itemStates.value + (item.id to ItemState.Downloading(0f))
            val dest = itemFile(context, item)
            dest.parentFile?.mkdirs()
            if (dest.length() > 0 && !dest.delete()) {
                val failed = ItemState.Failed("Could not clear the saved file. Retry.")
                _itemStates.value = _itemStates.value + (item.id to failed)
                return@withLock failed
            }
            val result = runCatching {
                fetcher.fetch(item.url, dest, item.sha256) { done, total ->
                    val fraction = if (total > 0L) {
                        (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else 0.1f
                    _itemStates.value = _itemStates.value + (item.id to ItemState.Downloading(fraction))
                }
            }.getOrElse { DownloadEngine.Result.Failed(it.message ?: "Download failed") }

            val failure = when (result) {
                is DownloadEngine.Result.Success -> {
                    val valid = dest.isFile && dest.length() == item.sizeBytes &&
                        sha256(dest.readBytes()) == item.sha256
                    if (!valid) {
                        runCatching { dest.delete() }
                        "The downloaded shader did not match its size or SHA-256. Retry."
                    } else {
                        val source = runCatching { dest.readText(Charsets.UTF_8) }.getOrNull()
                        if (source == null) {
                            runCatching { dest.delete() }
                            "The shader file could not be read. Retry."
                        } else {
                            val rejected = ShaderSourceValidator.reject(source)
                            if (rejected != null) {
                                runCatching { dest.delete() }
                                "The shader file is not valid ($rejected). Retry after the upload is fixed."
                            } else {
                                val others = DownloadedShaderStore.all()
                                    .filterNot { it.id == item.registryId }
                                DownloadedShaderStore.replaceAll(others + entryFor(context, item, dest, source))
                                null
                            }
                        }
                    }
                }
                is DownloadEngine.Result.Failed -> result.reason
            }
            val state = if (failure == null) ItemState.Downloaded
            else ItemState.Failed(failure, canRetry = true)
            _itemStates.value = _itemStates.value + (item.id to state)
            state
        }
    }

    private fun cachedVerified(context: Context, item: DriveStudioItem): File? {
        val file = itemFile(context, item)
        return file.takeIf {
            it.isFile && it.length() == item.sizeBytes &&
                runCatching { sha256(it.readBytes()) == item.sha256 }.getOrDefault(false) &&
                runCatching { ShaderSourceValidator.isValid(it.readText(Charsets.UTF_8)) }.getOrDefault(false)
        }
    }

    internal fun itemFile(context: Context, item: DriveStudioItem): File =
        File(itemsDir(context), "${item.kind.wire}_${item.id}.frag")

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** Restores the cached catalog and downloaded shaders at app start. */
    suspend fun rehydrate(context: Context) = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            _manifestState.value = ManifestState.NotConfigured
            return@withContext
        }
        val cached = readCachedManifest(context)
        if (cached == null) {
            _manifestState.value = ManifestState.NotConfigured
            return@withContext
        }
        _items.value = cached.items
        registerCachedItems(context, cached.items)
        _manifestState.value = ManifestState.Ready(fromCache = true)
    }

    fun resetForTesting() {
        manifestIdOverride = null
        lastRefreshMs = 0L
        _manifestState.value = ManifestState.NotConfigured
        _items.value = emptyList()
        _itemStates.value = emptyMap()
        DownloadedShaderStore.resetForTesting()
        DownloadedEffectRepository.resetForTesting()
        Log.d(TAG, "Drive catalog state reset")
    }

    /** Exposed only so tests can register a downloaded file without the network. */
    internal suspend fun registerForTesting(context: Context, manifest: DriveStudioManifest) {
        _items.value = manifest.items
        registerCachedItems(context, manifest.items)
        _manifestState.value = ManifestState.Ready(fromCache = true)
    }
}
