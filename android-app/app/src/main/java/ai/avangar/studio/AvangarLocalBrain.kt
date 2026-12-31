package ai.avangar.studio

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Owns the on-device language model. All engine and conversation operations are
 * serialized on one worker thread; callbacks are delivered on Android's main thread.
 */
object AvangarLocalBrain {
    const val MODEL_BYTES = 584417280L
    const val MODEL_SHA256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be"
    private const val SYSTEM_PROMPT = """
You are Avangar, a practical Persian-speaking multimedia studio assistant.
Always answer in natural, clear Persian. Be honest about what the installed app can and cannot do.
The available tools in this app are: image editing, video editing, and audio multitrack preview.
Algorithmic WAV music generation exists separately and is not a generative AI model.
Do not claim you edited, exported, opened, or generated a file unless the app explicitly confirms it.
For requests that need an app tool, explain the next concrete step and ask the user to choose the relevant file when needed.
Never invent capabilities, model downloads, progress, or results.
"""
    interface Callback {
        fun onReady()
        fun onResponse(text: String)
        fun onError(message: String)
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null

    @JvmStatic
    fun modelFile(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(File(base, "models"), "avangar-gemma3-1b.litertlm")
    }

    @JvmStatic
    fun isModelDownloaded(context: Context): Boolean {
        val file = modelFile(context)
        return file.isFile && file.length() == MODEL_BYTES
    }

    @JvmStatic
    fun load(context: Context, callback: Callback) {
        worker.execute {
            try {
                val file = modelFile(context)
                if (!file.isFile || file.length() != MODEL_BYTES) {
                    throw IllegalStateException("فایل مدل کامل نیست؛ دانلود باید به پایان برسد.")
                }
                if (sha256(file) != MODEL_SHA256) {
                    throw IllegalStateException("سلامت فایل مدل تأیید نشد. فایل را حذف و دوباره دانلود کن.")
                }
                val nextEngine = Engine(
                    EngineConfig(
                        modelPath = file.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = context.cacheDir.absolutePath
                    )
                )
                // Do not close an engine whose initialize() failed.
                nextEngine.initialize()
                val nextConversation = nextEngine.createConversation(
                    ConversationConfig(systemInstruction = Contents.of(SYSTEM_PROMPT))
                )
                val oldConversation = conversation
                val oldEngine = engine
                conversation = nextConversation
                engine = nextEngine
                try { oldConversation?.close() } catch (_: Exception) {}
                try { oldEngine?.close() } catch (_: Exception) {}
                main.post { callback.onReady() }
            } catch (t: Throwable) {
                main.post { callback.onError(t.message ?: "بارگذاری مدل ناموفق بود.") }
            }
        }
    }

    @JvmStatic
    fun send(prompt: String, callback: Callback) {
        worker.execute {
            val active = conversation
            if (active == null) {
                main.post { callback.onError("اول باید مدل آفلاین را بارگذاری کنی.") }
                return@execute
            }
            val answer = StringBuilder()
            try {
                // LiteRT-LM 0.16.1 exposes the callback API as sendMessageAsync.
                active.sendMessageAsync(prompt, object : MessageCallback {
                    override fun onMessage(message: Message) {
                        val piece = message.contents.toString()
                        if (piece.isNotEmpty()) answer.append(piece)
                    }

                    override fun onDone() {
                        main.post {
                            callback.onResponse(
                                answer.toString().ifBlank { "پاسخی از مدل دریافت نشد؛ دوباره تلاش کن." }
                            )
                        }
                    }

                    override fun onError(throwable: Throwable) {
                        main.post {
                            callback.onError(throwable.message ?: "خطا هنگام پاسخ‌گویی مدل.")
                        }
                    }
                })
            } catch (t: Throwable) {
                main.post { callback.onError(t.message ?: "اجرای مدل ناموفق بود.") }
            }
        }
    }

    @JvmStatic
    fun shutdown() {
        worker.execute {
            try { conversation?.close() } catch (_: Exception) {}
            try { engine?.close() } catch (_: Exception) {}
            conversation = null
            engine = null
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
