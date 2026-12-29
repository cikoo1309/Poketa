package com.poketa.app.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class LiteRtEngine(private val context: Context) {
    private var engine: Engine? = null
    private var loadedPath: String? = null
    private var loadedContext: Int = 0
    private val mutex = Mutex()

    suspend fun generate(
        spec: ModelSpec,
        file: File,
        systemPrompt: String,
        history: List<ChatTurn>,
        question: String
    ): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val maxContext = PromptBudget.effectiveContextTokens(spec.contextTokens)
            val maxOutput = PromptBudget.outputTokenLimit(spec.contextTokens)
            val active = engine
            val ready = if (active != null && loadedPath == file.absolutePath && loadedContext == maxContext && active.isInitialized()) {
                active
            } else {
                closeQuietly()
                val cacheDir = File(context.cacheDir, "litertlm").apply { mkdirs() }
                val config = EngineConfig(
                    modelPath = file.absolutePath,
                    backend = Backend.CPU(),
                    maxNumTokens = maxContext,
                    cacheDir = cacheDir.absolutePath
                )
                val created = Engine(config)
                created.initialize()
                engine = created
                loadedPath = file.absolutePath
                loadedContext = maxContext
                created
            }
            val initialMessages = history.takeLast(6).map { turn ->
                if (turn.role == ChatTurn.ROLE_USER) Message.user(turn.content) else Message.model(turn.content)
            }
            val conversationConfig = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                initialMessages = initialMessages,
                samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.3, seed = 0),
                maxOutputToken = maxOutput,
                thinkingConfig = ThinkingConfig(enableThinking = !spec.disableThinking)
            )
            val conversation = ready.createConversation(conversationConfig)
            try {
                val response = conversation.sendMessage(Message.user(question))
                val text = response.contents.contents
                    .filterIsInstance<Content.Text>()
                    .joinToString("") { it.text }
                text.trim()
            } finally {
                runCatching { conversation.close() }
            }
        }
    }

    suspend fun closeWhenIdle() {
        mutex.withLock { closeQuietly() }
    }

    fun closeQuietly() {
        runCatching { engine?.close() }
        engine = null
        loadedPath = null
        loadedContext = 0
    }
}
