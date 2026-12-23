package com.apexstudio.app.data.drive

import android.content.Context
import android.util.Log
import com.apexstudio.app.BuildConfig
import com.apexstudio.app.data.effect.DownloadedWorkspaceFilters
import com.apexstudio.app.data.fx.DownloadedEffectRepository
import com.apexstudio.app.data.fx.DownloadedFxEffect
import com.apexstudio.app.data.fx.ModernFxShaders
import com.apexstudio.app.data.packs.download.DownloadEngine
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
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
 * The folder holds one small manifest plus one file per filter/effect.
 * The app fetches the manifest, shows its items, and downloads only the
 * item the user taps. Every item is size-bounded, SHA-256 pinned, cached
 * on disk, and re-verified before it is used. The manifest file id is NOT
 * hardcoded: set `APEX_DRIVE_MANIFEST_ID` (env var or local.properties)
 * after uploading the manifest.
 */
object DriveStudioRepository {
    const val FOLDER_ID = "1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys"
    const val FOLDER_URL = "https://drive.google.com/drive/folders/$FOLDER_ID"
    const val MANIFEST_FILE_NAME = "apexstudio-drive-manifest.json"
    const val MANIFEST_SCHEMA = "apexstudio_drive_v1"
    const val FILTER_SCHEMA = "apexstudio_grade_v1"
    const val EFFECT_SCHEMA = "apexstudio_fx_v1"
    const val FILTER_FORMAT = "grade_profile_v1"
    const val EFFECT_FORMAT = "fx_profile_v1"

    /** One filter/effect file may not exceed 1 MiB. */
    const val MAX_ITEM_BYTES = 1024L * 1024L
    const val MAX_MANIFEST_BYTES = 256L * 1024L
    const val FILTER_ID_PREFIX = "drive_filter_"
    const val EFFECT_ID_PREFIX = "drive_fx_"

    private const val TAG = "DriveStudio"
    private const val CACHE_DIR = "drive_studio"
    private const val MANIFEST_CACHE = "manifest.json"
    private val SAFE_ID = Regex("[a-z0-9][a-z0-9_-]{1,48}")
    private val SAFE_FILE_ID = Regex("[A-Za-z0-9_-]{10,200}")
    private val SAFE_HASH = Regex("[0-9a-f]{64}")
    private val SAFE_CATEGORY = Regex("[a-zA-Z0-9 &_-]{1,40}")

    enum class Kind(val wire: String) { FILTER("filter"), EFFECT("effect") }

    /** Manifest-only preview numbers so a card can show the real look before download. */
    data class FilterPreview(
        val parameters: WorkspaceFilterPresetAdditions.Parameters,
        val swatchArgb: Int,
    )

    data class EffectPreview(
        val family: String,
        val a: Float,
        val b: Float,
        val c: Float,
        val tintR: Float,
        val tintG: Float,
        val tintB: Float,
        val isAnimated: Boolean,
        val speed: Float,
    )

    data class DriveStudioItem(
        val id: String,
        val name: String,
        val kind: Kind,
        val category: String,
        val description: String,
        val fileId: String,
        val fileName: String,
        val sizeBytes: Long,
        val sha256: String,
        val format: String,
        val isNew: Boolean,
        val filterPreview: FilterPreview?,
        val effectPreview: EffectPreview?,
    ) {
        val filterPresetId: String get() = FILTER_ID_PREFIX + id
        val effectId: String get() = EFFECT_ID_PREFIX + id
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

    data class GradeProfile(
        val id: String,
        val name: String,
        val description: String,
        val swatchArgb: Int,
        val parameters: WorkspaceFilterPresetAdditions.Parameters,
    )

    data class EffectProfile(
        val id: String,
        val name: String,
        val category: String,
        val family: String,
        val a: Float,
        val b: Float,
        val c: Float,
        val tintR: Float,
        val tintG: Float,
        val tintB: Float,
        val isAnimated: Boolean,
        val speed: Float,
    )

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

    fun isConfigured(): Boolean = SAFE_FILE_ID.matches(manifestFileId())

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
        require(items.length() in 1..200) { "Manifest must list 1 to 200 items" }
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
        val id = o.optString("id")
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
        val fileId = o.optString("fileId").trim()
        require(SAFE_FILE_ID.matches(fileId)) { "Invalid Drive file id" }
        val fileName = o.optString("fileName").trim()
        require(fileName.isNotBlank() && fileName.length <= 120) { "Invalid Drive file name" }
        require('\\' !in fileName && '/' !in fileName && fileName != "." && fileName != "..") {
            "Unsafe Drive file name"
        }
        val sizeBytes = o.optLong("sizeBytes", -1L)
        require(sizeBytes in 1L..MAX_ITEM_BYTES) { "Drive item exceeds the 1 MiB limit" }
        val sha256 = o.optString("sha256").lowercase()
        require(SAFE_HASH.matches(sha256)) { "Invalid Drive item SHA-256" }
        val format = o.optString("format")
        val expectedFormat = if (kind == Kind.FILTER) FILTER_FORMAT else EFFECT_FORMAT
        require(format == expectedFormat) { "Invalid Drive item format" }
        val isNew = o.optBoolean("isNew", true)
        val preview = o.optJSONObject("preview") ?: throw IllegalArgumentException("Missing Drive item preview")
        val filterPreview = if (kind == Kind.FILTER) {
            val params = preview.optJSONObject("parameters")
                ?: throw IllegalArgumentException("Missing filter preview parameters")
            FilterPreview(
                parameters = parseParameters(params),
                swatchArgb = preview.optLong("swatchArgb", 0xFF8C91A0).toInt(),
            )
        } else null
        val effectPreview = if (kind == Kind.EFFECT) {
            val family = preview.optString("family")
            require(ModernFxShaders.supportsFamily(family)) { "Unsupported effect family" }
            val a = finiteFloat(preview, "a")
            val b = finiteFloat(preview, "b")
            val c = finiteFloat(preview, "c")
            require(a != null && b != null && c != null) { "Invalid effect preview numbers" }
            require(DownloadedEffectRepository.parametersInRange(family, a, b, c)) {
                "Effect preview is out of range"
            }
            val tint = preview.optJSONArray("tint") ?: throw IllegalArgumentException("Missing effect tint")
            require(tint.length() == 3) { "Invalid effect tint" }
            val animated = preview.optBoolean("animated", false)
            val speed = finiteFloat(preview, "speed") ?: 1f
            require(!animated || speed in 0.1f..4f) { "Invalid effect speed" }
            EffectPreview(
                family = family,
                a = a,
                b = b,
                c = c,
                tintR = tintFloat(tint, 0),
                tintG = tintFloat(tint, 1),
                tintB = tintFloat(tint, 2),
                isAnimated = animated,
                speed = if (animated) speed else 1f,
            )
        } else null
        return DriveStudioItem(
            id = id,
            name = name,
            kind = kind,
            category = category,
            description = description,
            fileId = fileId,
            fileName = fileName,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            format = format,
            isNew = isNew,
            filterPreview = filterPreview,
            effectPreview = effectPreview,
        )
    }

    private fun parseParameters(o: JSONObject): WorkspaceFilterPresetAdditions.Parameters {
        fun v(key: String, range: ClosedFloatingPointRange<Float>): Float {
            val value = finiteFloat(o, key)
            require(value != null && value in range) { "Filter parameter $key is out of range" }
            return value
        }
        return WorkspaceFilterPresetAdditions.Parameters(
            gainR = v("gainR", 0.5f..1.5f),
            gainG = v("gainG", 0.5f..1.5f),
            gainB = v("gainB", 0.5f..1.5f),
            offsetR = v("offsetR", -0.1f..0.1f),
            offsetG = v("offsetG", -0.1f..0.1f),
            offsetB = v("offsetB", -0.1f..0.1f),
            contrast = v("contrast", 0.5f..1.6f),
            saturation = v("saturation", 0f..1.6f),
            gamma = v("gamma", 0.6f..1.4f),
        )
    }

    fun parseGradeProfile(item: DriveStudioItem, text: String): GradeProfile {
        require(item.kind == Kind.FILTER) { "Item is not a filter" }
        val root = JSONObject(text)
        require(root.optString("schema") == FILTER_SCHEMA) { "Unsupported filter schema" }
        require(root.optInt("version", 0) == 1) { "Unsupported filter version" }
        require(root.optString("id") == item.id) { "Filter id does not match the manifest" }
        val name = root.optString("name").trim()
        require(name.isNotBlank() && name.length <= 60) { "Invalid filter name" }
        val description = root.optString("description").trim()
        require(description.length <= 240) { "Filter description is too long" }
        val parameters = parseParameters(root.optJSONObject("parameters") ?: JSONObject())
        return GradeProfile(
            id = item.id,
            name = name,
            description = description,
            swatchArgb = root.optLong("swatchArgb", (item.filterPreview?.swatchArgb ?: 0xFF8C91A0.toInt()).toLong()).toInt(),
            parameters = parameters,
        )
    }

    fun parseEffectProfile(item: DriveStudioItem, text: String): EffectProfile {
        require(item.kind == Kind.EFFECT) { "Item is not an effect" }
        val root = JSONObject(text)
        require(root.optString("schema") == EFFECT_SCHEMA) { "Unsupported effect schema" }
        require(root.optInt("version", 0) == 1) { "Unsupported effect version" }
        require(root.optString("id") == item.id) { "Effect id does not match the manifest" }
        val name = root.optString("name").trim()
        require(name.isNotBlank() && name.length <= 60) { "Invalid effect name" }
        val category = root.optString("category").trim()
        require(SAFE_CATEGORY.matches(category)) { "Invalid effect category" }
        val family = root.optString("family")
        require(ModernFxShaders.supportsFamily(family)) { "Unsupported effect family" }
        val a = finiteFloat(root, "a")
        val b = finiteFloat(root, "b")
        val c = finiteFloat(root, "c")
        require(a != null && b != null && c != null) { "Invalid effect numbers" }
        require(DownloadedEffectRepository.parametersInRange(family, a, b, c)) { "Effect is out of range" }
        val tint = root.optJSONArray("tint") ?: throw IllegalArgumentException("Missing effect tint")
        require(tint.length() == 3) { "Invalid effect tint" }
        val animated = root.optBoolean("animated", false)
        val speed = finiteFloat(root, "speed") ?: 1f
        require(!animated || speed in 0.1f..4f) { "Invalid effect speed" }
        return EffectProfile(
            id = item.id,
            name = name,
            category = category,
            family = family,
            a = a,
            b = b,
            c = c,
            tintR = tintFloat(tint, 0),
            tintG = tintFloat(tint, 1),
            tintB = tintFloat(tint, 2),
            isAnimated = animated,
            speed = if (animated) speed else 1f,
        )
    }

    private fun finiteFloat(o: JSONObject, key: String): Float? {
        val value = o.optDouble(key, Double.NaN)
        return value.takeIf { it.isFinite() }?.toFloat()?.takeIf { it.isFinite() }
    }

    private fun tintFloat(tint: JSONArray, index: Int): Float {
        val value = tint.optDouble(index, Double.NaN)
        require(value.isFinite() && value in 0.0..1.0) { "Invalid effect tint value" }
        return value.toFloat()
    }

    /**
     * Loads the cached manifest (if any), registers cached verified items, then
     * refreshes the manifest from Drive. A network failure keeps the cache usable
     * and reports a clear offline message instead of crashing.
     */
    suspend fun refresh(
        context: Context,
        fetcher: FileFetcher = EngineFetcher,
        forceRefresh: Boolean = true,
    ): ManifestState = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val configured = isConfigured()
            if (!configured) {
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
            if (fetchFile.exists()) fetchFile.delete()
            val result = runCatching {
                fetcher.fetch(directDownloadUrl(manifestFileId()), fetchFile, "") { _, _ -> }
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
                        fetchFile.delete()
                        ManifestState.Failed("Drive manifest is not valid. Check the uploaded file.")
                    } else {
                        val cache = manifestCacheFile(context)
                        cache.parentFile?.mkdirs()
                        if (cache.exists()) cache.delete()
                        if (!fetchFile.renameTo(cache)) {
                            cache.writeBytes(bytes)
                            fetchFile.delete()
                        }
                        _items.value = manifest.items
                        registerCachedItems(context, manifest.items)
                        lastRefreshMs = System.currentTimeMillis()
                        ManifestState.Ready(fromCache = false)
                    }
                }
                is DownloadEngine.Result.Failed -> {
                    fetchFile.delete()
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

    /** Registers verified cached files only; corrupt files are ignored and stay undownloaded. */
    private fun registerCachedItems(context: Context, items: List<DriveStudioItem>) {
        val filters = mutableListOf<DownloadedWorkspaceFilters.Entry>()
        val effects = mutableListOf<DownloadedEffectRepository.DriveEffectSource>()
        val states = _itemStates.value.toMutableMap()
        items.forEach { item ->
            val file = itemFile(context, item)
            val valid = file.isFile && file.length() == item.sizeBytes &&
                file.length() in 1L..MAX_ITEM_BYTES && sha256(file.readBytes()) == item.sha256
            if (!valid) {
                if (file.exists()) file.delete()
                states[item.id] = ItemState.Available
                return@forEach
            }
            val text = runCatching { file.readText() }.getOrNull()
            when (item.kind) {
                Kind.FILTER -> {
                    val profile = text?.let { runCatching { parseGradeProfile(item, it) }.getOrNull() }
                    if (profile == null) {
                        file.delete(); states[item.id] = ItemState.Available
                    } else {
                        filters += DownloadedWorkspaceFilters.Entry(
                            id = item.filterPresetId,
                            label = profile.name,
                            description = profile.description,
                            swatchArgb = profile.swatchArgb,
                            sizeBytes = item.sizeBytes,
                            sha256 = item.sha256,
                            parameters = profile.parameters,
                        )
                        states[item.id] = ItemState.Downloaded
                    }
                }
                Kind.EFFECT -> {
                    val profile = text?.let { runCatching { parseEffectProfile(item, it) }.getOrNull() }
                    if (profile == null) {
                        file.delete(); states[item.id] = ItemState.Available
                    } else {
                        effects += DownloadedEffectRepository.DriveEffectSource(
                            effect = profile.asDownloadedEffect(item),
                            file = file,
                            sizeBytes = item.sizeBytes,
                            sha256 = item.sha256,
                        )
                        states[item.id] = ItemState.Downloaded
                    }
                }
            }
        }
        DownloadedWorkspaceFilters.replaceAll(filters)
        DownloadedEffectRepository.replaceDriveEffects(effects)
        _itemStates.value = states
    }

    /** Downloads only [item]; a failed or partial file is never registered. */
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
                fetcher.fetch(directDownloadUrl(item.fileId), dest, item.sha256) { done, total ->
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
                        dest.delete()
                        "The downloaded file did not match its size or SHA-256. Retry."
                    } else {
                        val text = runCatching { dest.readText() }.getOrNull()
                        when (item.kind) {
                            Kind.FILTER -> {
                                val profile = text?.let { runCatching { parseGradeProfile(item, it) }.getOrNull() }
                                if (profile == null) {
                                    dest.delete()
                                    "The filter file is not valid. Retry after the upload is fixed."
                                } else {
                                    DownloadedWorkspaceFilters.replaceAll(
                                        DownloadedWorkspaceFilters.filters.value
                                            .filterNot { it.id == item.filterPresetId } +
                                            DownloadedWorkspaceFilters.Entry(
                                                id = item.filterPresetId,
                                                label = profile.name,
                                                description = profile.description,
                                                swatchArgb = profile.swatchArgb,
                                                sizeBytes = item.sizeBytes,
                                                sha256 = item.sha256,
                                                parameters = profile.parameters,
                                            )
                                    )
                                    null
                                }
                            }
                            Kind.EFFECT -> {
                                val profile = text?.let { runCatching { parseEffectProfile(item, it) }.getOrNull() }
                                if (profile == null) {
                                    dest.delete()
                                    "The effect file is not valid. Retry after the upload is fixed."
                                } else {
                                    val others = DownloadedEffectRepository.driveEffects.value
                                        .filterNot { it.effect.id == item.effectId }
                                    DownloadedEffectRepository.replaceDriveEffects(
                                        others + DownloadedEffectRepository.DriveEffectSource(
                                            effect = profile.asDownloadedEffect(item),
                                            file = dest,
                                            sizeBytes = item.sizeBytes,
                                            sha256 = item.sha256,
                                        )
                                    )
                                    null
                                }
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
                sha256(it.readBytes()) == item.sha256
        }
    }

    private fun EffectProfile.asDownloadedEffect(item: DriveStudioItem): DownloadedFxEffect =
        DownloadedFxEffect(
            id = item.effectId,
            label = name,
            category = category,
            family = family,
            a = a,
            b = b,
            c = c,
            tintR = tintR,
            tintG = tintG,
            tintB = tintB,
            isAnimated = isAnimated,
            defaultSpeed = speed,
        )

    internal fun itemFile(context: Context, item: DriveStudioItem): File =
        File(itemsDir(context), "${item.kind.wire}_${item.id}.json")

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** Restores the cached catalog and downloaded items at app start. */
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
        DownloadedWorkspaceFilters.resetForTesting()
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
