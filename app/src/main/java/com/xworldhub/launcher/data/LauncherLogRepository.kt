package com.xworldhub.launcher.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LauncherLogRepository(context: Context) {
    private val directory = File(context.filesDir, "minecraft/logs")

    @Synchronized
    fun write(message: String, error: Throwable? = null) {
        directory.mkdirs()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val file = File(directory, "latest.log")
        file.appendText(buildString {
            append('[').append(stamp).append("] ").append(message).append('\n')
            error?.let {
                append(it.stackTraceToString())
                append('\n')
            }
        })
        val old = directory.listFiles()?.filter { it.name.startsWith("log-") }?.sortedBy { it.lastModified() }
        if (old != null && old.size > 8) old.take(old.size - 8).forEach { it.delete() }
    }

    fun readLatest(): String {
        val file = File(directory, "latest.log")
        return if (file.isFile) file.readText() else "Журнал пока пуст."
    }

    fun clear() {
        File(directory, "latest.log").delete()
    }
}
