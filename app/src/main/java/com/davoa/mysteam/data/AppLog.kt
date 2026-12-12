package com.davoa.mysteam.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-device log of crashes and odd Steam answers, so bugs can be sent in one tap. */
object AppLog {
    private const val MAX_LINES = 400
    private var file: File? = null
    private val time = SimpleDateFormat("dd.MM HH:mm:ss", Locale.US)

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "app.log")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            write("CRASH", "в потоке ${thread.name}: " + stack(e))
            previous?.uncaughtException(thread, e)
        }
    }

    fun error(where: String, e: Throwable) = write("ERROR", "$where: ${e.javaClass.simpleName}: ${e.message}")

    fun warn(where: String, message: String) = write("WARN", "$where: $message")

    fun info(message: String) = write("INFO", message)

    @Synchronized
    private fun write(level: String, message: String) {
        val f = file ?: return
        runCatching {
            val line = "${time.format(Date())} [$level] ${message.replace("\n", "\n    ")}\n"
            f.appendText(line)
            val lines = f.readLines()
            if (lines.size > MAX_LINES * 2) f.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }

    fun read(): String = runCatching { file?.readText().orEmpty() }.getOrDefault("")

    fun clear() {
        runCatching { file?.writeText("") }
    }

    /** Full report: device, app version and the log. */
    fun report(versionName: String): String = buildString {
        appendLine("MySteam $versionName")
        appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("----")
        append(read().takeLast(30_000))
    }

    private fun stack(e: Throwable): String {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        return sw.toString().lines().take(30).joinToString("\n")
    }
}
