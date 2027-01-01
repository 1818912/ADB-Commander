package com.adb.commander

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.adb.commander.databinding.ActivitySettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    private val prefs by lazy {
        getSharedPreferences("adb_commander_prefs", Context.MODE_PRIVATE)
    }

    private var isProgrammaticChange = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        refreshRealStatuses()
    }

    private fun setupUI() {
        binding.btnBack.setOnClickListener {
            finish()
        }

        val savedRootBackend = prefs.getBoolean("is_root_backend", false)
        val savedRootShell = prefs.getBoolean("is_root_shell_mode", false)

        isProgrammaticChange = true
        binding.switchExecutor.isChecked = savedRootBackend
        binding.switchShellMode.isChecked = savedRootShell
        isProgrammaticChange = false

        updateLabels(savedRootBackend, savedRootShell)

        binding.switchExecutor.setOnCheckedChangeListener { _, isRoot ->
            if (isProgrammaticChange) return@setOnCheckedChangeListener

            prefs.edit().putBoolean("is_root_backend", isRoot).apply()
            if (isRoot) {
                prefs.edit().putBoolean("is_root_shell_mode", true).apply()
                isProgrammaticChange = true
                binding.switchShellMode.isChecked = true
                isProgrammaticChange = false
            }

            updateLabels(isRoot, binding.switchShellMode.isChecked)
            refreshRealStatuses()
            showExecutorInstructionDialog(isRoot)
        }

        binding.switchShellMode.setOnCheckedChangeListener { _, isRootShell ->
            if (isProgrammaticChange) return@setOnCheckedChangeListener

            prefs.edit().putBoolean("is_root_shell_mode", isRootShell).apply()
            updateLabels(binding.switchExecutor.isChecked, isRootShell)

            if (isRootShell) {
                showBottomHint("Режим ROOT (su): команды запускаются через su -c")
            } else {
                showBottomHint("Режим SHELL: команды запускаются через sh -c")
            }
        }

        binding.btnCheckConnection.setOnClickListener {
            refreshRealStatuses()
            if (binding.switchExecutor.isChecked) {
                testRealRootAccess()
            } else {
                requestShizukuPermission()
            }
        }
    }

    private fun updateLabels(isRootBackend: Boolean, isRootShell: Boolean) {
        if (isRootBackend) {
            binding.tvExecutorValue.text = "Выбран исполнитель: ROOT"
            binding.tvExecutorValue.setTextColor(Color.parseColor("#FF5252"))
        } else {
            binding.tvExecutorValue.text = "Выбран исполнитель: SHIZUKU"
            binding.tvExecutorValue.setTextColor(Color.parseColor("#00E5FF"))
        }

        if (isRootShell) {
            binding.tvShellModeValue.text = "Активен режим: ROOT (su)"
            binding.tvShellModeValue.setTextColor(Color.parseColor("#FF5252"))
        } else {
            binding.tvShellModeValue.text = "Активен режим: SHELL"
            binding.tvShellModeValue.setTextColor(Color.parseColor("#00E676"))
        }
    }

    private fun getRealShizukuInfo(): Triple<Boolean, String, Int> {
        return try {
            val alive = Shizuku.pingBinder()
            if (!alive) {
                Triple(false, "pingBinder = false (служба не запущена)", Color.parseColor("#FF5252"))
            } else {
                val uid = Shizuku.getUid()
                val ver = Shizuku.getVersion()
                val granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    Triple(true, "pingBinder = true | API v$ver | Server UID: $uid | Разрешение: GRANTED", Color.parseColor("#00E676"))
                } else {
                    Triple(false, "pingBinder = true | API v$ver | Server UID: $uid | Разрешение: DENIED", Color.parseColor("#FFD740"))
                }
            }
        } catch (e: Exception) {
            Triple(false, "Ошибка API: ${e.message}", Color.parseColor("#FF5252"))
        }
    }

    private fun refreshRealStatuses() {
        val (_, text, color) = getRealShizukuInfo()
        binding.tvShizukuLiveStatus.text = "Shizuku: $text"
        binding.tvShizukuLiveStatus.setTextColor(color)
        testRealRootAccess(silent = true)
    }

    private fun showExecutorInstructionDialog(isRoot: Boolean) {
        val (_, shizukuText, _) = getRealShizukuInfo()
        val title = if (isRoot) "Исполнитель: ROOT" else "Исполнитель: SHIZUKU"
        val message = if (isRoot) {
            listOf(
                "Реальный статус Shizuku: $shizukuText",
                "Текущий исполнитель: ROOT (su -c)",
                "",
                "Подключение ROOT:",
                "1. Устройство должно иметь Magisk, APatch или KernelSU.",
                "2. Нажмите «Проверить сейчас» — выполнится реальная команда su -c id.",
                "3. Подтвердите запрос суперпользователя в системном окне."
            ).joinToString("\n")
        } else {
            listOf(
                "Реальный статус Shizuku: $shizukuText",
                "Текущий исполнитель: SHIZUKU",
                "",
                "Подключение SHIZUKU:",
                "1. Запустите службу в приложении Shizuku (через беспроводную отладку или root).",
                "2. В Shizuku -> «Авторизованные приложения» включите ADB Commander.",
                "3. Нажмите «Проверить сейчас» для проверки разрешения."
            ).joinToString("\n")
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Проверить сейчас") { _, _ ->
                if (isRoot) testRealRootAccess(silent = false) else requestShizukuPermission()
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun requestShizukuPermission() {
        val binderAlive = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        if (!binderAlive) {
            showBottomHint("Shizuku.pingBinder() == false (служба не запущена)")
            refreshRealStatuses()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            showBottomHint("Shizuku уже разрешён (PERMISSION_GRANTED)")
        } else {
            Shizuku.requestPermission(1001)
        }
        refreshRealStatuses()
    }

    private fun testRealRootAccess(silent: Boolean = false) {
        lifecycleScope.launch {
            val (code, output) = withContext(Dispatchers.IO) {
                try {
                    val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
                    val out = BufferedReader(InputStreamReader(p.inputStream)).use { it.readText().trim() }
                    val exit = p.waitFor()
                    Pair(exit, out)
                } catch (e: Exception) {
                    Pair(-1, e.message ?: "su not found")
                }
            }
            if (code == 0 && output.contains("uid=0")) {
                binding.tvRootLiveStatus.text = "ROOT: доступен ($output)"
                binding.tvRootLiveStatus.setTextColor(Color.parseColor("#00E676"))
                if (!silent) showBottomHint("ROOT подтверждён: $output")
            } else {
                val reason = if (output.isBlank()) "exit code $code" else output
                binding.tvRootLiveStatus.text = "ROOT: недоступен ($reason)"
                binding.tvRootLiveStatus.setTextColor(Color.parseColor("#FF5252"))
                if (!silent) showBottomHint("ROOT недоступен: $reason")
            }
        }
    }

    private fun showBottomHint(text: String) {
        Snackbar.make(binding.root, text, Snackbar.LENGTH_SHORT)
            .setBackgroundTint(Color.parseColor("#1E2636"))
            .setTextColor(Color.parseColor("#FFFFFF"))
            .show()
    }
}
