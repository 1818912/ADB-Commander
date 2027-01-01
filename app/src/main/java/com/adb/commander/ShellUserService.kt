package com.adb.commander

import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

class ShellUserService : IShellService.Stub() {

    override fun exec(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use {
                it.readText()
            }
            val exitCode = process.waitFor()
            if (output.isBlank()) {
                "[Exit code: $exitCode] Выполнено без вывода."
            } else {
                output + "\n[Exit code: $exitCode]"
            }
        } catch (e: Exception) {
            "Ошибка выполнения: ${e.message}"
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
