package com.abhi.grabber

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class EngineState { Idle, Trying, Failed, Done }

/** Engines are tried in this order. */
val ENGINES = listOf("yt-dlp", "gallery-dl", "cobalt")

data class Outcome(val ok: Boolean, val text: String)

data class UiState(
    val url: String = "",
    val running: Boolean = false,
    val progress: Int = -1,
    val engineStates: Map<String, EngineState> = emptyMap(),
    val enabled: Map<String, Boolean> = emptyMap(),
    val log: List<String> = emptyList(),
    val outcome: Outcome? = null,
    val toast: String? = null,
    val versions: Map<String, String> = emptyMap(),
    val updating: Boolean = false,
    val history: List<HistoryItem> = emptyList(),
    val cobaltUrl: String = "",
    val hasCookies: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val engine = Engine(ctx)
    private val store = Store(ctx)
    private val ready = CompletableDeferred<Unit>()
    private val cookiesFile = File(ctx.filesDir, "cookies.txt")

    private val _ui = MutableStateFlow(
        UiState(
            history = store.history(),
            enabled = ENGINES.associateWith { store.isEnabled(it) },
            cobaltUrl = store.cobaltUrl,
            hasCookies = cookiesFile.exists(),
        )
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                engine.init()
                ready.complete(Unit)
                refreshVersions()
            } catch (e: Exception) {
                ready.completeExceptionally(e)
                _ui.update { it.copy(toast = "Engine start failed: ${e.message?.take(120)}") }
            }
        }
    }

    // ------------------------------------------------------------ simple setters

    fun setUrl(s: String) = _ui.update { it.copy(url = s) }
    fun clearToast() = _ui.update { it.copy(toast = null) }

    fun setEnabled(name: String, on: Boolean) {
        store.setEnabled(name, on)
        _ui.update { it.copy(enabled = it.enabled + (name to on)) }
    }

    fun setCobaltUrl(s: String) {
        store.cobaltUrl = s.trim()
        _ui.update { it.copy(cobaltUrl = s.trim()) }
    }

    fun clearHistory() {
        store.clearHistory()
        _ui.update { it.copy(history = emptyList()) }
    }

    fun importCookies(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    cookiesFile.outputStream().use { out -> input.copyTo(out) }
                }
                _ui.update { it.copy(hasCookies = cookiesFile.exists(), toast = "Cookies imported") }
            } catch (e: Exception) {
                _ui.update { it.copy(toast = "Could not import cookies") }
            }
        }
    }

    fun removeCookies() {
        cookiesFile.delete()
        _ui.update { it.copy(hasCookies = false, toast = "Cookies removed") }
    }

    // ------------------------------------------------------------ versions + update

    private fun refreshVersions() {
        try {
            val v = engine.versions()
            _ui.update { it.copy(versions = v) }
        } catch (e: Exception) {
            // ignore, shown as blank
        }
    }

    private fun quietCallback() = object : EngineCallback {
        override fun log(msg: String) {
            _ui.update { it.copy(log = (it.log + msg).takeLast(40)) }
        }

        override fun progress(percent: Int) {}
        override fun engine(name: String, state: String) {}
    }

    fun updateEngines() {
        if (_ui.value.updating) return
        _ui.update { it.copy(updating = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val lines = mutableListOf<String>()
            try {
                ready.await()
                for (pkg in listOf("yt-dlp", "gallery-dl")) {
                    try {
                        val r = engine.update(pkg, quietCallback())
                        lines += if (r.getBoolean("updated")) {
                            "$pkg updated to ${r.getString("version")}"
                        } else {
                            "$pkg is already the latest"
                        }
                    } catch (e: Exception) {
                        lines += "$pkg failed: ${e.message?.take(80)}"
                    }
                }
            } catch (e: Exception) {
                lines += "Engine not ready"
            }
            refreshVersions()
            _ui.update { it.copy(updating = false, toast = lines.joinToString("\n")) }
        }
    }

    // ------------------------------------------------------------ download

    private fun extractUrl(text: String): String? =
        Regex("https?://\\S+").find(text)?.value?.trimEnd(')', ']', '.', ',', '"')

    private fun activeOrder(): List<String> {
        val s = _ui.value
        return ENGINES.filter {
            s.enabled[it] != false && (it != "cobalt" || s.cobaltUrl.isNotBlank())
        }
    }

    fun startDownload(text: String? = null) {
        val s = _ui.value
        if (s.running) return

        val url = extractUrl(text ?: s.url)
        if (url == null) {
            _ui.update { it.copy(outcome = Outcome(false, "No link found")) }
            return
        }
        val order = activeOrder()
        if (order.isEmpty()) {
            _ui.update { it.copy(outcome = Outcome(false, "All engines are switched off")) }
            return
        }

        _ui.update {
            it.copy(
                url = url,
                running = true,
                progress = -1,
                engineStates = order.associateWith { EngineState.Idle },
                log = emptyList(),
                outcome = null,
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val tmp = File(ctx.cacheDir, "dl/${System.currentTimeMillis()}").apply { mkdirs() }

            val cb = object : EngineCallback {
                override fun log(msg: String) {
                    _ui.update { it.copy(log = (it.log + msg).takeLast(40)) }
                }

                override fun progress(percent: Int) {
                    _ui.update { it.copy(progress = percent.coerceIn(0, 100)) }
                }

                override fun engine(name: String, state: String) {
                    val st = when (state) {
                        "trying" -> EngineState.Trying
                        "failed" -> EngineState.Failed
                        "done" -> EngineState.Done
                        else -> EngineState.Idle
                    }
                    _ui.update {
                        it.copy(
                            engineStates = it.engineStates + (name to st),
                            progress = if (st == EngineState.Trying) -1 else it.progress,
                        )
                    }
                }
            }

            val outcome = try {
                ready.await()
                val cookies = if (cookiesFile.exists()) cookiesFile.absolutePath else ""
                val res = engine.download(url, tmp.absolutePath, order, cookies, store.cobaltUrl, cb)
                if (res.getBoolean("ok")) {
                    val used = res.getString("engine")
                    val files = res.getJSONArray("files")
                    var saved = 0
                    for (i in 0 until files.length()) {
                        val f = File(files.getString(i))
                        val r = MediaSaver.save(ctx, f)
                        if (r != null) {
                            store.addHistory(
                                HistoryItem(f.name, url, used, r.first.toString(), r.second, System.currentTimeMillis())
                            )
                            saved++
                        }
                    }
                    if (saved > 0) Outcome(true, "Saved $saved file(s) using $used")
                    else Outcome(false, "Downloaded, but saving to the gallery failed")
                } else {
                    val errs = res.getJSONArray("errors")
                    val lines = (0 until errs.length()).joinToString("\n") { errs.getString(it) }
                    Outcome(false, "Every engine failed.\n$lines")
                }
            } catch (e: Exception) {
                Outcome(false, "Error: ${e.message?.take(150)}")
            }

            tmp.deleteRecursively()
            _ui.update {
                it.copy(running = false, progress = -1, outcome = outcome, history = store.history())
            }
        }
    }
}
