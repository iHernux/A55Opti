package com.ihernux.a55opti.collector

import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Drain stdout while waiting. Neither a full pipe nor a missing EOF may block Binder. */
internal object BoundedCommand {
    fun run(command: List<String>, timeoutMs: Long, guard: (() -> Boolean)? = null): String {
        fun safe() = runCatching { guard?.invoke() != false }.getOrDefault(false)
        if (!safe()) return "ERR:SAFETY"
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (e: Exception) {
            return "ERR:${e.javaClass.simpleName}"
        }
        val reader = FutureTask {
            process.inputStream.bufferedReader().use { input ->
                val buffer = CharArray(8192)
                val output = StringBuilder()
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (output.length + n > 4 * 1024 * 1024) return@FutureTask "ERR:OUTPUT_LIMIT"
                    output.append(buffer, 0, n)
                }
                output.toString()
            }
        }
        return try {
            process.outputStream.close()
            Thread(reader, "A55Opti-command-reader").apply { isDaemon = true }.start()
            while (guard != null && !process.waitFor(1, TimeUnit.SECONDS)) {
                if (System.nanoTime() >= deadline) return "ERR:TIMEOUT"
                if (!safe()) return "ERR:SAFETY"
                if (reader.isDone && reader.get().startsWith("ERR:")) return reader.get()
            }
            val output = reader.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
            when {
                output.startsWith("ERR:") -> output
                !process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS) -> "ERR:TIMEOUT"
                process.exitValue() != 0 -> "ERR:EXIT_${process.exitValue()}: ${output.take(256)}"
                else -> output
            }
        } catch (_: TimeoutException) {
            "ERR:TIMEOUT"
        } catch (e: Exception) {
            if (e is InterruptedException) Thread.currentThread().interrupt()
            "ERR:${e.javaClass.simpleName}"
        } finally {
            if (process.isAlive) process.destroyForcibly()
            reader.cancel(true)
        }
    }
}
