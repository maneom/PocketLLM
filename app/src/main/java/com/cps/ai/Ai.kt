package com.cps.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Runs the model on the phone. */
class LlmEngine {
    private var engine: Engine? = null
    val ready get() = engine != null

    /** Slow (several seconds). Call from a background thread. */
    fun load(modelPath: String, cacheDir: String) {
        close()
        val e = Engine(EngineConfig(modelPath = modelPath, backend = Backend.CPU(), cacheDir = cacheDir))
        e.initialize()
        engine = e
    }

    /** Each question is a new conversation, because the small model has little memory space. */
    fun ask(system: String, prompt: String): Flow<String> = flow {
        val config = ConversationConfig(
            systemInstruction = Contents.of(system),
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.4)
        )
        checkNotNull(engine) { "Model not loaded" }.createConversation(config).use { chat ->
            chat.sendMessageAsync(prompt).collect { emit(it.toString()) }
        }
    }.flowOn(Dispatchers.IO)

    fun close() {
        engine?.close()
        engine = null
    }
}

enum class Mode(val label: String, val system: String) {
    LEARN("Learn", "You are an engineering tutor. Explain step by step in simple words with one example. Be concise."),
    CODE("Code", "You are a coding assistant for Python, C, C++, Arduino and PyTorch. Give short working code and explain it briefly."),
    RESEARCH("Research", "You are a research assistant. Explain methods and results clearly. Never invent facts or citations.")
}

/** Simple keyword check. Add your own subjects to the list. */
object ScopeChecker {
    private val words = ("code coding program python java kotlin c++ arduino pytorch tensorflow numpy " +
        "function loop array pointer compile error debug bug algorithm data database network " +
        "machine learning ml ai model train training neural cnn transformer regression classification " +
        "cluster pca svm loss gradient vision image camera calibration detection segmentation " +
        "embedded stm32 esp32 microcontroller sensor adc dac pwm uart i2c spi gpio interrupt rtos " +
        "control pid kalman filter signal circuit voltage current robot iot can protocol cps cyber " +
        "math matrix vector eigen derivative integral probability statistics equation formula " +
        "research paper thesis experiment methodology dataset engineering physics security").split(" ").toSet()

    fun isAcademic(question: String): Boolean =
        question.lowercase().split(Regex("[^a-z0-9+]+")).any { it in words || it.removeSuffix("s") in words }
}
