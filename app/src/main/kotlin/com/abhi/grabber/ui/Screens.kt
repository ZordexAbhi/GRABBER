package com.abhi.grabber.ui

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abhi.grabber.ENGINES
import com.abhi.grabber.EngineState
import com.abhi.grabber.HistoryItem
import com.abhi.grabber.MainViewModel
import com.abhi.grabber.UiState

// ------------------------------------------------------------------ root

@Composable
fun GrabberRoot(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(ui.toast) {
        ui.toast?.let {
            snack.showSnackbar(it)
            vm.clearToast()
        }
    }

    val tabs = listOf(
        "Home" to Icons.Rounded.CloudDownload,
        "History" to Icons.Rounded.History,
        "Engines" to Icons.Rounded.Tune,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { pad ->
        AnimatedContent(
            targetState = tab,
            label = "tab",
            modifier = Modifier
                .padding(pad)
                .fillMaxSize(),
        ) { t ->
            when (t) {
                0 -> HomeScreen(ui, vm)
                1 -> HistoryScreen(ui, vm)
                else -> EnginesScreen(ui, vm)
            }
        }
    }
}

// ------------------------------------------------------------------ home

@Composable
private fun HomeScreen(ui: UiState, vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(40.dp))
                .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)))
                .padding(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Grabber", style = MaterialTheme.typography.displaySmall, color = cs.onPrimary)
                Text(
                    "Share a link from any app. I try every engine until one works.",
                    color = cs.onPrimary.copy(alpha = 0.92f),
                )
            }
        }

        // Link box
        Surface(shape = RoundedCornerShape(36.dp), color = cs.surfaceContainerHigh) {
            TextField(
                value = ui.url,
                onValueChange = vm::setUrl,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Paste or share a link") },
                maxLines = 3,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                trailingIcon = {
                    Row {
                        if (ui.url.isNotEmpty()) {
                            IconButton(onClick = { vm.setUrl("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { vm.setUrl(it) }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                        }
                    }
                },
            )
        }

        // Download button
        Button(
            onClick = { vm.startDownload() },
            enabled = ui.running || ui.url.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(34.dp),
        ) {
            if (ui.running) {
                if (ui.progress >= 0) {
                    CircularProgressIndicator(
                        progress = { ui.progress / 100f },
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 3.dp,
                        color = LocalContentColor.current,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 3.dp,
                        color = LocalContentColor.current,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (ui.progress >= 0) "Downloading ${ui.progress}%" else "Trying engines...",
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Download", style = MaterialTheme.typography.titleMedium)
            }
        }

        // Engine chain
        Row(verticalAlignment = Alignment.CenterVertically) {
            ENGINES.forEachIndexed { i, name ->
                EngineChip(
                    name = name,
                    state = ui.engineStates[name] ?: EngineState.Idle,
                    enabled = ui.enabled[name] != false && (name != "cobalt" || ui.cobaltUrl.isNotBlank()),
                    modifier = Modifier.weight(1f),
                )
                if (i < ENGINES.lastIndex) {
                    Text("›", fontSize = 20.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }

        // Result
        ui.outcome?.let { o ->
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (o.ok) cs.primaryContainer else cs.errorContainer,
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        if (o.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                        contentDescription = null,
                        tint = if (o.ok) cs.onPrimaryContainer else cs.onErrorContainer,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        o.text,
                        color = if (o.ok) cs.onPrimaryContainer else cs.onErrorContainer,
                    )
                }
            }
        }

        // Log
        if (ui.log.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ui.log.takeLast(8).forEach {
                        Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineChip(name: String, state: EngineState, enabled: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        when (state) {
            EngineState.Idle -> cs.surfaceVariant
            EngineState.Trying -> cs.tertiaryContainer
            EngineState.Failed -> cs.errorContainer
            EngineState.Done -> cs.primaryContainer
        },
        label = "chipBg",
    )
    val fg = when (state) {
        EngineState.Idle -> cs.onSurfaceVariant
        EngineState.Trying -> cs.onTertiaryContainer
        EngineState.Failed -> cs.onErrorContainer
        EngineState.Done -> cs.onPrimaryContainer
    }
    val icon = when (state) {
        EngineState.Idle -> Icons.Rounded.RadioButtonUnchecked
        EngineState.Trying -> Icons.Rounded.Sync
        EngineState.Failed -> Icons.Rounded.Error
        EngineState.Done -> Icons.Rounded.CheckCircle
    }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val a by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    val alpha = when {
        !enabled -> 0.35f
        state == EngineState.Trying -> a
        else -> 1f
    }

    Surface(modifier = modifier.alpha(alpha), shape = RoundedCornerShape(22.dp), color = bg) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(name, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ history

@Composable
private fun HistoryScreen(ui: UiState, vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("History", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
            if (ui.history.isNotEmpty()) {
                TextButton(onClick = { vm.clearHistory() }) { Text("Clear") }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (ui.history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing yet. Share a link to Grabber.", color = cs.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.history) { item ->
                    HistoryRow(item) {
                        val i = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(Uri.parse(item.uri), item.mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            ctx.startActivity(i)
                        } catch (e: Exception) {
                            // no app can open it
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(item: HistoryItem, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val icon: ImageVector = when {
        item.mime.startsWith("video") -> Icons.Rounded.PlayArrow
        item.mime.startsWith("image") -> Icons.Rounded.Image
        else -> Icons.Rounded.Description
    }
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(18.dp), color = cs.primaryContainer) {
                Icon(icon, contentDescription = null, modifier = Modifier.padding(12.dp), tint = cs.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(
                    "${item.engine} • ${DateUtils.getRelativeTimeSpanString(item.time)}",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                )
            }
            Button(onClick = onOpen, shape = RoundedCornerShape(20.dp)) { Text("Open") }
        }
    }
}

// ------------------------------------------------------------------ engines

@Composable
private fun EnginesScreen(ui: UiState, vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCookies(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Engines", style = MaterialTheme.typography.displaySmall)

        // Update card
        Surface(shape = RoundedCornerShape(36.dp), color = cs.primaryContainer) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Installed versions", style = MaterialTheme.typography.titleLarge, color = cs.onPrimaryContainer)
                VersionRow("yt-dlp", ui.versions["yt-dlp"])
                VersionRow("gallery-dl", ui.versions["gallery-dl"])
                Button(
                    onClick = { vm.updateEngines() },
                    enabled = !ui.updating,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(30.dp),
                ) {
                    if (ui.updating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 3.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Updating...")
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text("Update engines", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    "Fetches the newest yt-dlp and gallery-dl. No app update needed.",
                    fontSize = 12.sp,
                    color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }

        // Toggles
        Surface(shape = RoundedCornerShape(32.dp), color = cs.surfaceContainerHigh) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp)) {
                Text("Tried in this order", style = MaterialTheme.typography.titleMedium)
                ENGINES.forEach { name ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(name, modifier = Modifier.weight(1f))
                        Switch(
                            checked = ui.enabled[name] != false,
                            onCheckedChange = { vm.setEnabled(name, it) },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = ui.cobaltUrl,
            onValueChange = vm::setCobaltUrl,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            singleLine = true,
            label = { Text("Cobalt instance URL (optional)") },
            placeholder = { Text("https://your-cobalt-server") },
        )

        // Cookies
        Surface(shape = RoundedCornerShape(32.dp), color = cs.surfaceContainerHigh) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Login cookies", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    if (ui.hasCookies) "A cookies.txt is loaded. Used by yt-dlp and gallery-dl."
                    else "Instagram and private posts usually need a cookies.txt (Netscape format) exported from your browser.",
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { pick.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(20.dp)) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Import")
                    }
                    if (ui.hasCookies) {
                        OutlinedButton(onClick = { vm.removeCookies() }, shape = RoundedCornerShape(20.dp)) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun VersionRow(name: String, version: String?) {
    val c = MaterialTheme.colorScheme.onPrimaryContainer
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = c, modifier = Modifier.weight(1f))
        Text(version ?: "...", color = c, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
    }
}
