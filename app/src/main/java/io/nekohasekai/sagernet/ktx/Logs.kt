package io.nekohasekai.sagernet.ktx

import io.nekohasekai.sagernet.BuildConfig
import libcore.Libcore
import moe.matsuri.nb4a.utils.LogRedactor
import java.io.InputStream
import java.io.OutputStream

object Logs {

    private fun mkTag(): String {
        val stackTrace = Thread.currentThread().stackTrace
        return stackTrace[4].className.substringAfterLast(".")
    }

    /**
     * Release builds persist every line through the redactor, so neko.log
     * itself never holds node credentials even when a user shares the file
     * directly instead of going through the export path (SendLog already
     * redacts the assembled report). Debug builds keep the raw line so
     * local diagnosis is not distorted.
     */
    internal fun persistedMessage(message: String, debug: Boolean): String =
        if (debug) message else LogRedactor.redact(message)

    // The native logger is absent in JVM unit tests; logging must never
    // break the caller, so fall back to stderr there.
    private fun print(message: String) {
        val line = persistedMessage(message, BuildConfig.DEBUG)
        try {
            Libcore.nekoLogPrintln(line)
        } catch (_: Throwable) {
            System.err.println(line)
        }
    }

    // level int use logrus.go

    fun d(message: String) {
        print("[Debug] [${mkTag()}] $message")
    }

    fun d(message: String, exception: Throwable) {
        print("[Debug] [${mkTag()}] $message" + "\n" + exception.stackTraceToString())
    }

    fun i(message: String) {
        print("[Info] [${mkTag()}] $message")
    }

    fun i(message: String, exception: Throwable) {
        print("[Info] [${mkTag()}] $message" + "\n" + exception.stackTraceToString())
    }

    fun w(message: String) {
        print("[Warning] [${mkTag()}] $message")
    }

    fun w(message: String, exception: Throwable) {
        print("[Warning] [${mkTag()}] $message" + "\n" + exception.stackTraceToString())
    }

    fun w(exception: Throwable) {
        print("[Warning] [${mkTag()}] " + exception.stackTraceToString())
    }

    fun e(message: String) {
        print("[Error] [${mkTag()}] $message")
    }

    fun e(message: String, exception: Throwable) {
        print("[Error] [${mkTag()}] $message" + "\n" + exception.stackTraceToString())
    }

    fun e(exception: Throwable) {
        print("[Error] [${mkTag()}] " + exception.stackTraceToString())
    }

}

fun InputStream.use(out: OutputStream) {
    use { input ->
        out.use { output ->
            input.copyTo(output)
        }
    }
}