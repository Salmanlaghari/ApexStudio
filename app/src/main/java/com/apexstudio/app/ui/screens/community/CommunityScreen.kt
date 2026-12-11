package com.apexstudio.app.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.community.CommunityCategory
import com.apexstudio.app.data.community.CommunityFactory
import com.apexstudio.app.data.community.CommunityItem
import com.apexstudio.app.data.community.CommunityLoadResult
import com.apexstudio.app.data.community.CommunityReport
import com.apexstudio.app.data.community.CommunityResult
import com.apexstudio.app.data.community.CommunityRules
import com.apexstudio.app.data.community.CommunityStatus
import com.apexstudio.app.data.community.CommunityValidation
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaGrade
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.megapack.MegaPresetIO
import com.apexstudio.app.data.megapack.UserPresetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Community: browse, download and share templates / effects / colour
 * looks made by ApexStudio users (Prince, 11 Dec 2026). Easy first:
 * plain words, one-tap download, upload in three steps.
 *
 * Until the live server is connected the screen says so plainly and
 * shows ApexStudio starter picks + the user's own uploads — no fake
 * users, no fake counts.
 */
@Composable
fun CommunityScreen(onBack: () -> Unit, onUseDownloaded: () -> Unit = {}) {
    // No guest access (Prince, 11 Dec 2026): Community needs sign-in.
    CommunityGate(onBack = onBack) { account ->
        CommunityContent(account = account, onBack = onBack, onUseDownloaded = onUseDownloaded)
    }
}

@Composable
private fun CommunityContent(
    account: com.apexstudio.app.data.auth.AccountUser,
    onBack: () -> Unit,
    onUseDownloaded: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { CommunityFactory.create(context) }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(0) }
    var category by remember { mutableStateOf<CommunityCategory?>(null) }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<CommunityItem>>(emptyList()) }
    var mine by remember { mutableStateOf<List<CommunityItem>>(emptyList()) }
    var liked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var browseError by remember { mutableStateOf<String?>(null) }
    var mineError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<CommunityItem?>(null) }
    var downloadedTitle by remember { mutableStateOf<String?>(null) }
    var showRules by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(category, query, refreshKey) {
        loading = true
        // Independent loads in parallel. A failed load is an error with
        // Retry — never a fake empty list.
        coroutineScope {
            val browseDeferred = async { repo.browse(category, query) }
            val mineDeferred = async { repo.myUploads() }
            val likedDeferred = async { repo.likedIds() }
            when (val r = browseDeferred.await()) {
                is CommunityLoadResult.Ok -> { items = r.items; browseError = null }
                is CommunityLoadResult.Error -> { items = emptyList(); browseError = r.message }
            }
            when (val r = mineDeferred.await()) {
                is CommunityLoadResult.Ok -> { mine = r.items; mineError = null }
                is CommunityLoadResult.Error -> { mine = emptyList(); mineError = r.message }
            }
            liked = likedDeferred.await()
        }
        loading = false
    }

    fun act(block: suspend () -> CommunityResult) {
        scope.launch {
            message = when (val r = block()) {
                is CommunityResult.Ok -> r.message
                is CommunityResult.Error -> r.message
            }
            refreshKey++
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.size(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Community",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    if (repo.isLive) "Templates, effects and colour looks by ApexStudio creators"
                    else "Starter picks by ApexStudio — community server connecting soon",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { showRules = true }) { Text("Rules") }
        }

        AccountHeader(user = account, onSignedOut = {})

        if (!repo.isLive) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    "The community server is not connected yet. You can download starter picks " +
                        "and prepare your own uploads — they will publish for everyone once it is live.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Browse") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Share yours") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("My uploads") })
        }

        message?.let {
            Text(
                it,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        when (tab) {
            0 -> Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Search templates, effects, colour…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = category == null, onClick = { category = null },
                        label = { Text("All") })
                    CommunityCategory.entries.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c },
                            label = { Text(c.label) })
                    }
                }
                if (loading) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (browseError != null) {
                    CommunityMessage(
                        text = browseError!!,
                        isError = true,
                        onRetry = { refreshKey++ }
                    )
                } else if (items.isEmpty()) {
                    CommunityMessage(
                        text = if (query.isNotBlank())
                            "No matches for \"${query.trim()}\". Try another word."
                        else
                            "Nothing here yet. Be the first to share from the \"Share yours\" tab.",
                        isError = false,
                        onRetry = null
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items, key = { it.id }) { item ->
                            CommunityCard(
                                item = item,
                                isLiked = item.id in liked,
                                onOpen = { selected = item },
                                onLike = { act { repo.setLiked(item.id, item.id !in liked) } }
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
            1 -> ShareTab(
                defaultAuthorName = account.displayName,
                onUpload = { item -> act { repo.upload(item) } }
            )
            else -> Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (loading) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (mineError != null) {
                    CommunityMessage(text = mineError!!, isError = true, onRetry = { refreshKey++ })
                } else if (mine.isEmpty()) {
                    CommunityMessage(
                        text = "You have not shared anything yet. Use the \"Share yours\" tab.",
                        isError = false,
                        onRetry = null
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(mine, key = { it.id }) { item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            when (item.statusEnum) {
                                                CommunityStatus.APPROVED -> "Live for everyone"
                                                CommunityStatus.PENDING -> "Waiting for review"
                                                CommunityStatus.LOCAL_ONLY -> "Saved on this phone — publishes when the server is live"
                                                CommunityStatus.REJECTED -> "Not approved — check the Rules"
                                                CommunityStatus.REMOVED -> "Removed by moderation"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { act { repo.deleteUpload(item.id) } }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete upload")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    selected?.let { item ->
        CommunityDetailDialog(
            item = item,
            isLiked = item.id in liked,
            onDismiss = { selected = null },
            onDownload = {
                scope.launch {
                    // Never a silent download into nowhere (Prince,
                    // 11 Dec 2026): success opens a clear
                    // "Downloaded — tap to use" dialog that takes the
                    // user straight to the editor.
                    when (val r = downloadToLibrary(context, item)) {
                        is DownloadOutcome.Saved -> downloadedTitle = item.title
                        is DownloadOutcome.Failed -> message = r.reason
                    }
                    selected = null
                }
            },
            onLike = { act { repo.setLiked(item.id, item.id !in liked) } },
            onReport = { reason ->
                act {
                    repo.report(CommunityReport(itemId = item.id, reporterId = "", reason = reason.name))
                }
                selected = null
            },
            onBlock = {
                act { repo.setAuthorBlocked(item.authorId, true) }
                selected = null
            }
        )
    }

    downloadedTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { downloadedTitle = null },
            title = { Text("Downloaded \"$title\"") },
            text = {
                Text(
                    "Saved to your Mega Pack library. Tap Use now to open " +
                        "the editor with it ready to apply to your clip."
                )
            },
            confirmButton = {
                Button(onClick = {
                    downloadedTitle = null
                    onUseDownloaded()
                }) { Text("Use now — open editor") }
            },
            dismissButton = {
                TextButton(onClick = { downloadedTitle = null }) { Text("Stay here") }
            }
        )
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("Community rules") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommunityRules.lines.forEach { Text("•  $it") }
                }
            },
            confirmButton = { TextButton(onClick = { showRules = false }) { Text("Got it") } }
        )
    }
}

/**
 * Empty / error message placed in the upper part of the screen (not
 * stranded at the bottom) with readable contrast on the dark background.
 * Errors always offer Retry.
 */
@Composable
private fun CommunityMessage(text: String, isError: Boolean, onRetry: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text,
            modifier = Modifier.widthIn(max = 420.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = if (isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onRetry != null) {
            Button(onClick = onRetry) { Text("Retry") }
        }
    }
}

private sealed class DownloadOutcome {
    data object Saved : DownloadOutcome()
    data class Failed(val reason: String) : DownloadOutcome()
}

private suspend fun downloadToLibrary(
    context: android.content.Context,
    item: CommunityItem
): DownloadOutcome = withContext(Dispatchers.IO) {
    val preset = CommunityValidation.presetForDownload(item)
        ?: return@withContext DownloadOutcome.Failed(
            "This item could not be downloaded safely."
        )
    // added == 0 means it was already in the library — still saved,
    // still offer "Use now" so the user lands in the editor.
    UserPresetRepository(context.applicationContext).add(listOf(preset))
    DownloadOutcome.Saved
}

@Composable
private fun CommunityCard(
    item: CommunityItem,
    isLiked: Boolean,
    onOpen: () -> Unit,
    onLike: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onOpen() }) {
        Column {
            Box(
                modifier = Modifier.fillMaxWidth().height(96.dp)
                    .background(brushFor(item.communityCategory)),
                contentAlignment = Alignment.BottomStart
            ) {
                Text(
                    item.communityCategory.label,
                    modifier = Modifier.padding(12.dp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (item.isStarterPick) "ApexStudio starter pick" else "by ${item.authorName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.description.isNotBlank()) {
                        Text(
                            item.description,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onLike) {
                    Icon(
                        if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favourite",
                        tint = if (isLiked) MaterialTheme.colorScheme.error
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun brushFor(category: CommunityCategory): Brush = when (category) {
    CommunityCategory.EFFECTS -> Brush.horizontalGradient(listOf(Color(0xFF6A1B9A), Color(0xFFAB47BC)))
    CommunityCategory.COLOUR -> Brush.horizontalGradient(listOf(Color(0xFFEF6C00), Color(0xFFFFCA28)))
    CommunityCategory.TEXT -> Brush.horizontalGradient(listOf(Color(0xFF1565C0), Color(0xFF42A5F5)))
    CommunityCategory.SHAKES -> Brush.horizontalGradient(listOf(Color(0xFFC62828), Color(0xFFEF5350)))
    CommunityCategory.TRANSITIONS -> Brush.horizontalGradient(listOf(Color(0xFF2E7D32), Color(0xFF66BB6A)))
    CommunityCategory.FRAMES -> Brush.horizontalGradient(listOf(Color(0xFF00838F), Color(0xFF26C6DA)))
    CommunityCategory.TEMPLATES -> Brush.horizontalGradient(listOf(Color(0xFF4527A0), Color(0xFF7E57C2)))
}

@Composable
private fun CommunityDetailDialog(
    item: CommunityItem,
    isLiked: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onLike: () -> Unit,
    onReport: (com.apexstudio.app.data.community.ReportReason) -> Unit,
    onBlock: () -> Unit
) {
    var showReport by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(12.dp))
                        .background(brushFor(item.communityCategory)),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(item.communityCategory.label, modifier = Modifier.padding(12.dp),
                        color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (item.isStarterPick) "ApexStudio starter pick" else "by ${item.authorName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.description.isNotBlank()) Text(item.description)
                if (!item.isStarterPick && item.likeCount > 0) {
                    Text("${item.likeCount} favourites", style = MaterialTheme.typography.bodySmall)
                }
                if (showReport) {
                    Text("Why are you reporting this?", fontWeight = FontWeight.SemiBold)
                    com.apexstudio.app.data.community.ReportReason.entries.forEach { reason ->
                        TextButton(onClick = { onReport(reason) }) { Text(reason.label) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDownload) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Download")
            }
        },
        dismissButton = {
            Row {
                IconButton(onClick = onLike) {
                    Icon(
                        if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favourite"
                    )
                }
                IconButton(onClick = { showReport = !showReport }) {
                    Icon(Icons.Default.Flag, contentDescription = "Report")
                }
                if (!item.isStarterPick) {
                    IconButton(onClick = onBlock) {
                        Icon(Icons.Default.Block, contentDescription = "Block creator")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun ShareTab(defaultAuthorName: String, onUpload: (CommunityItem) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    // Display name comes from the signed-in account (editable).
    var authorName by remember(defaultAuthorName) {
        mutableStateOf(defaultAuthorName.take(CommunityValidation.MAX_AUTHOR_NAME))
    }
    var mode by remember { mutableIntStateOf(0) } // 0 = colour look, 1 = my library preset
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var library by remember { mutableStateOf<List<MegaPreset>>(emptyList()) }
    var picked by remember { mutableStateOf<MegaPreset?>(null) }
    var agreed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        library = withContext(Dispatchers.IO) {
            UserPresetRepository(context.applicationContext).load()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Share your creation with every ApexStudio user.",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 },
                    label = { Text("Make a colour look") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 },
                    label = { Text("From my library") })
            }
        }
        if (mode == 0) {
            item { LookSlider("Brightness", brightness) { brightness = it } }
            item { LookSlider("Contrast", contrast) { contrast = it } }
            item { LookSlider("Colour strength", saturation) { saturation = it } }
            item { LookSlider("Warmth", warmth) { warmth = it } }
        } else {
            if (library.isEmpty()) {
                item {
                    Text(
                        "Your library is empty. Download a starter pick or import a .apexpreset " +
                            "file in Mega Pack first, then share your version here.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                items(library, key = { it.id }) { preset ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { picked = preset },
                        colors = CardDefaults.cardColors(
                            containerColor = if (picked?.id == preset.id)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(preset.name, modifier = Modifier.padding(12.dp),
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Title") }, singleLine = true)
        }
        item {
            OutlinedTextField(description, { description = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Description (optional)") })
        }
        item {
            OutlinedTextField(authorName, { authorName = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Your display name") }, singleLine = true)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                Text("This is my own creation and follows the community rules.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            val preset: MegaPreset? = if (mode == 0) {
                MegaPreset(
                    id = "mine-" + UUID.randomUUID().toString(),
                    name = title.ifBlank { "My colour look" },
                    category = MegaCategory.CCS,
                    description = description,
                    grade = MegaGrade(
                        brightness = brightness, contrast = contrast,
                        saturation = saturation, warmth = warmth
                    ),
                    isUserImported = true
                )
            } else picked
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = agreed && preset != null && title.isNotBlank() && authorName.isNotBlank(),
                onClick = {
                    val p = preset ?: return@Button
                    onUpload(
                        CommunityItem(
                            id = "",
                            title = title.trim(),
                            description = description.trim(),
                            category = CommunityCategory.of(p).name,
                            authorId = "",
                            authorName = authorName.trim(),
                            payloadJson = MegaPresetIO.encode(listOf(p.copy(name = title.trim())))
                        )
                    )
                    title = ""; description = ""
                }
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Upload to Community")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LookSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onChange, valueRange = -0.5f..0.5f)
    }
}
