package com.cps.ai

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Msg(val fromUser: Boolean, val text: String)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    // Small free model (about 332 MB, Apache 2.0)
    private val modelUrl = "https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/main/" +
        "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm"

    private val llm = LlmEngine()
    private val docs = DocStore(app)
    private val models = ModelStore(app)

    val messages = mutableStateListOf<Msg>()
    var mode by mutableStateOf(Mode.LEARN)
    var status by mutableStateOf("Starting...")
    var busy by mutableStateOf(false)
    var hasModel by mutableStateOf(models.file.exists())
    var docNames by mutableStateOf(listOf<String>())

    init {
        work("Loading...") {
            docNames = docs.names()
            if (models.downloading) waitForDownload()
            load()
        }
    }

    /** Runs one task at a time and shows errors on screen. */
    private fun work(label: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = label
        viewModelScope.launch {
            try {
                block()
                status = if (llm.ready) "Ready (works offline)" else "No model. Download or import one."
            } catch (e: Exception) {
                status = "Error: ${e.message}"
            } finally {
                hasModel = models.file.exists()
                busy = false
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private suspend fun load() {
        if (!models.file.exists()) return
        status = "Loading model..."
        io { llm.load(models.file.absolutePath, getApplication<Application>().cacheDir.path) }
    }

    private suspend fun waitForDownload() {
        while (true) {
            status = models.progress() ?: break
            delay(1000)
        }
    }

    fun download() = work("Starting download...") {
        models.startDownload(modelUrl)
        waitForDownload()
        load()
    }

    fun importModel(uri: Uri) = work("Copying model...") {
        llm.close()
        io { models.import(uri) }
        load()
    }

    fun deleteModel() = work("Deleting model...") {
        llm.close()
        models.delete()
    }

    fun addDocument(uri: Uri) = work("Reading document...") {
        io { docs.add(uri) }
        docNames = docs.names()
    }

    fun deleteDocument(name: String) = work("Deleting...") {
        docs.delete(name)
        docNames = docs.names()
    }

    fun clearChat() {
        if (!busy) messages.clear()
    }

    fun send(question: String) {
        if (busy) return
        messages.add(Msg(true, question))
        if (!llm.ready) {
            messages.add(Msg(false, "Please download or import a model first."))
            return
        }
        work("Thinking...") {
            val passages = io { docs.search(question) }
            if (passages.isEmpty() && !ScopeChecker.isAcademic(question)) {
                messages.add(Msg(false, "I only help with engineering study, code and research. " +
                    "If your question is about that, add the subject (for example: in ML)."))
                return@work
            }
            val prompt = if (passages.isEmpty()) question else
                "Use these notes if they are relevant. If they do not contain the answer, say so.\n\n" +
                    passages.joinToString("\n\n") { it.text } + "\n\nQuestion: $question"

            messages.add(Msg(false, ""))
            val index = messages.lastIndex
            var answer = ""
            llm.ask(mode.system, prompt.take(2000)).collect {
                answer += it
                messages[index] = Msg(false, answer)
            }
            if (passages.isNotEmpty()) {
                val sources = passages.map { "${it.doc}, page ${it.page}" }.distinct().joinToString("; ")
                messages[index] = Msg(false, "$answer\n\nNotes searched: $sources")
            }
        }
    }

    override fun onCleared() {
        // Do not close the engine while it is still generating
        if (!busy) llm.close()
    }
}
