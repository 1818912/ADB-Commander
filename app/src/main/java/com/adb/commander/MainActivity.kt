package com.adb.commander

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.IBinder
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.adb.commander.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var shellService: IShellService? = null
    private var isServiceBound = false
    private var lastBindError: String? = null

    private val prefs by lazy {
        getSharedPreferences("adb_commander_prefs", Context.MODE_PRIVATE)
    }

    private fun isRootBackend(): Boolean = prefs.getBoolean("is_root_backend", false)
    private fun isRootShellMode(): Boolean = prefs.getBoolean("is_root_shell_mode", false)

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("adb_shell_service")
            .debuggable(true)
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            shellService = IShellService.Stub.asInterface(service)
            isServiceBound = true
            lastBindError = null
            updateMainHeader()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            isServiceBound = false
            updateMainHeader()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        checkAndBindShizuku()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        isServiceBound = false
        shellService = null
        updateMainHeader()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == 1001) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                bindShizukuService()
            } else {
                lastBindError = "PERMISSION_DENIED"
                updateMainHeader()
            }
        }
    }

    enum class StatusType { NEUTRAL, SUCCESS, WARNING, ERROR }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)

        setupUI()
        checkAndBindShizuku()
    }

    override fun onResume() {
        super.onResume()
        if (!isRootBackend() && (!isServiceBound || shellService == null)) {
            checkAndBindShizuku()
        }
        updateMainHeader()
    }

    private fun setupUI() {
        updateMainHeader()

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnSelectCommand.setOnClickListener {
            showCategoryDialog()
        }

        binding.btnRunCommand.setOnClickListener {
            val raw = binding.etCommand.text?.toString()?.trim().orEmpty()
            if (raw.isEmpty()) {
                setExecutionResult("ПУСТОЙ ВВОД", "Введите команду для выполнения", StatusType.WARNING)
                return@setOnClickListener
            }
            executeCommand(raw)
        }

        binding.btnClearConsole.setOnClickListener {
            binding.tvOutput.text = ""
            setExecutionResult("ВЫВОД ОЧИЩЕН", "Ожидание команды", StatusType.NEUTRAL)
        }
    }

    private fun isShizukuReady(): Boolean {
        if (!Shizuku.pingBinder()) return false
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return false
        return true
    }

    private fun updateMainHeader() {
        val rootExec = isRootBackend()
        val rootShell = isRootShellMode()

        if (rootExec || rootShell) {
            val modeText = if (rootExec) "ROOT • su" else "SHIZUKU • su"
            binding.tvHeaderStatus.text = "● $modeText"
            binding.tvHeaderStatus.setTextColor(Color.parseColor("#FF5252"))
            binding.tvPromptSymbol.text = "root@device:/ #"
            binding.tvPromptSymbol.setTextColor(Color.parseColor("#FF5252"))
            return
        }

        val binderAlive = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        val permGranted = binderAlive && try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) { false }

        when {
            !binderAlive -> {
                binding.tvHeaderStatus.text = "● SHIZUKU: binder не активен"
                binding.tvHeaderStatus.setTextColor(Color.parseColor("#FF5252"))
            }
            !permGranted -> {
                binding.tvHeaderStatus.text = "● SHIZUKU: нет разрешения"
                binding.tvHeaderStatus.setTextColor(Color.parseColor("#FFD740"))
            }
            isServiceBound && shellService != null -> {
                binding.tvHeaderStatus.text = "● SHIZUKU: активен (UserService + ShizukuProcess)"
                binding.tvHeaderStatus.setTextColor(Color.parseColor("#00E676"))
            }
            else -> {
                val errSuffix = lastBindError?.let { " | $it" } ?: ""
                binding.tvHeaderStatus.text = "● SHIZUKU: разрешён (прямой ShizukuProcess$errSuffix)"
                binding.tvHeaderStatus.setTextColor(Color.parseColor("#00E676"))
            }
        }
        binding.tvPromptSymbol.text = "shell@device:/ $"
        binding.tvPromptSymbol.setTextColor(Color.parseColor("#00E5FF"))
    }

    private fun checkAndBindShizuku() {
        val binderAlive = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        if (!binderAlive) {
            updateMainHeader()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindShizukuService()
        } else {
            Shizuku.requestPermission(1001)
        }
        updateMainHeader()
    }

    private fun bindShizukuService() {
        if (isServiceBound && shellService != null) return
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (e: Exception) {
            lastBindError = e.javaClass.simpleName
            updateMainHeader()
        }
    }

    private fun showCategoryDialog() {
        val categories = CommandRepository.categories
        val adapter = object : ArrayAdapter<CommandCategory>(
            this, android.R.layout.simple_list_item_2, android.R.id.text1, categories
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val cat = categories[position]
                val t1 = view.findViewById<TextView>(android.R.id.text1)
                val t2 = view.findViewById<TextView>(android.R.id.text2)
                t1.text = "${cat.icon}  ${cat.name} (${cat.items.size})"
                t1.textSize = 16f
                t2.text = cat.description
                t2.textSize = 12f
                view.setPadding(36, 26, 36, 26)
                return view
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Категории команд (${categories.sumOf { it.items.size }})")
            .setAdapter(adapter) { _, index ->
                showPresetsDialog(categories[index])
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showPresetsDialog(category: CommandCategory) {
        val presets = category.items
        val adapter = object : ArrayAdapter<AdbPreset>(
            this, android.R.layout.simple_list_item_2, android.R.id.text1, presets
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val item = presets[position]
                val t1 = view.findViewById<TextView>(android.R.id.text1)
                val t2 = view.findViewById<TextView>(android.R.id.text2)
                t1.text = item.title
                t1.textSize = 15f
                t2.text = item.subtitle + "\n$ " + item.command
                t2.textSize = 12f
                view.setPadding(36, 24, 36, 24)
                return view
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("${category.icon} ${category.name}")
            .setAdapter(adapter) { _, index ->
                val selected = presets[index]
                if (selected.requiresPackage) {
                    showPackagePickerDialog(selected)
                } else {
                    binding.etCommand.setText(selected.command)
                    binding.etCommand.setSelection(selected.command.length)
                    setExecutionResult("КОМАНДА ПОДСТАВЛЕНА", selected.command, StatusType.NEUTRAL)
                }
            }
            .setNeutralButton("← Категории") { _, _ -> showCategoryDialog() }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun showPackagePickerDialog(preset: AdbPreset) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_package_picker, null)
        val etSearch = dialogView.findViewById<EditText>(R.id.etSearchPackage)
        val lvPackages = dialogView.findViewById<ListView>(R.id.lvPackages)

        val pm = packageManager
        val allApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .map { appInfo ->
                val label = pm.getApplicationLabel(appInfo).toString()
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                Triple(label, appInfo.packageName, if (isSystem) "[Системное]" else "[Пользовательское]")
            }
            .sortedBy { it.first.lowercase(Locale.getDefault()) }

        var filteredApps = allApps
        val listAdapter = object : ArrayAdapter<Triple<String, String, String>>(
            this, android.R.layout.simple_list_item_2, android.R.id.text1, filteredApps
        ) {
            override fun getCount(): Int = filteredApps.size
            override fun getItem(position: Int) = filteredApps[position]
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val item = filteredApps[position]
                view.findViewById<TextView>(android.R.id.text1).text = "${item.first} ${item.third}"
                view.findViewById<TextView>(android.R.id.text2).text = item.second
                return view
            }
        }
        lvPackages.adapter = listAdapter

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Выберите пакет (${preset.title})")
            .setView(dialogView)
            .setNegativeButton("Отмена", null)
            .create()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
                filteredApps = if (q.isEmpty()) allApps else allApps.filter {
                    it.first.lowercase(Locale.getDefault()).contains(q) ||
                            it.second.lowercase(Locale.getDefault()).contains(q)
                }
                listAdapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        lvPackages.setOnItemClickListener { _, _, position, _ ->
            val pkg = filteredApps[position].second
            val finalCmd = preset.command.replace("{pkg}", pkg)
            binding.etCommand.setText(finalCmd)
            binding.etCommand.setSelection(finalCmd.length)
            setExecutionResult("ПАКЕТ ВЫБРАН", pkg, StatusType.NEUTRAL)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun executeCommand(rawInput: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val cleanCmd = when {
            rawInput.startsWith("adb shell ", ignoreCase = true) -> rawInput.removePrefix("adb shell ").trim()
            rawInput.equals("adb shell", ignoreCase = true) -> {
                setExecutionResult("НЕПОЛНАЯ КОМАНДА", "Укажите команду после adb shell", StatusType.WARNING)
                return
            }
            rawInput.startsWith("adb ", ignoreCase = true) -> {
                setExecutionResult("НЕ ПОДДЕРЖИВАЕТСЯ В SHELL", "Команда adb <...> требует хост-клиент ПК", StatusType.WARNING)
                return
            }
            else -> rawInput
        }

        appendLog("\n[$time] ${binding.tvPromptSymbol.text} $cleanCmd")
        setExecutionResult("ВЫПОЛНЕНИЕ...", cleanCmd, StatusType.NEUTRAL)

        lifecycleScope.launch {
            val useRoot = isRootBackend() || isRootShellMode()
            if (useRoot) {
                val (exitCode, out) = runLocalProcess(arrayOf("su", "-c", cleanCmd))
                renderRealExitResult(exitCode, out)
            } else if (isServiceBound && shellService != null) {
                val (exitCode, out) = withContext(Dispatchers.IO) {
                    try {
                        val rawOut = shellService!!.exec(cleanCmd)
                        val match = Regex("\\[Exit code: (-?\\d+)\\]").find(rawOut)
                        val code = match?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        Pair(code, rawOut)
                    } catch (e: Exception) {
                        Pair(-1, "Binder exception: ${e.message}")
                    }
                }
                renderRealExitResult(exitCode, out)
            } else if (isShizukuReady()) {
                val (exitCode, out) = runShizukuDirectProcess(cleanCmd)
                renderRealExitResult(exitCode, out)
            } else {
                val (exitCode, out) = runLocalProcess(arrayOf("sh", "-c", cleanCmd))
                renderRealExitResult(exitCode, out)
            }
        }
    }

    private suspend fun runShizukuDirectProcess(command: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        try {
            val method: Method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val code = process.waitFor()
            val combined = buildString {
                if (stdout.isNotBlank()) append(stdout.trim())
                if (stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(stderr.trim())
                }
                if (isEmpty()) append("(пустой вывод)")
                append("\n[Exit code: $code]")
            }
            Pair(code, combined)
        } catch (e: Exception) {
            val cause = e.cause?.message ?: e.message ?: "unknown error"
            Pair(-1, "Shizuku.newProcess error: $cause")
        }
    }

    private suspend fun runLocalProcess(cmdArray: Array<String>): Pair<Int, String> = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder(*cmdArray)
                .redirectErrorStream(true)
                .start()
            val text = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val code = process.waitFor()
            val formatted = if (text.isBlank()) "(пустой вывод)\n[Exit code: $code]" else "${text.trim()}\n[Exit code: $code]"
            Pair(code, formatted)
        } catch (e: Exception) {
            Pair(-1, "ProcessBuilder error: ${e.message}")
        }
    }

    private fun renderRealExitResult(exitCode: Int, output: String) {
        appendLog(output)
        val lower = output.lowercase(Locale.getDefault())
        when {
            exitCode == 0 -> {
                setExecutionResult("OK • Exit code: 0", "Команда вернула код возврата 0", StatusType.SUCCESS)
            }
            lower.contains("permission denied") || lower.contains("securityexception") || lower.contains("not allowed") || exitCode == 13 -> {
                setExecutionResult("НЕТ ПРАВ • Exit code: $exitCode", "Система отклонила доступ (Permission denied / SecurityException)", StatusType.ERROR)
            }
            lower.contains("not found") || lower.contains("inaccessible") || exitCode == 127 -> {
                setExecutionResult("НЕ НАЙДЕНО • Exit code: $exitCode", "Исполняемый файл или команда не найдены (код 127)", StatusType.ERROR)
            }
            else -> {
                setExecutionResult("ОШИБКА • Exit code: $exitCode", "Процесс завершился с ненулевым кодом ($exitCode)", StatusType.ERROR)
            }
        }
    }

    private fun setExecutionResult(title: String, subtitle: String, type: StatusType) {
        binding.tvLastResultTitle.text = title
        binding.tvLastResultDetail.text = subtitle
        val (bgColor, strokeColor, textColor) = when (type) {
            StatusType.SUCCESS -> Triple("#102A1E", "#00E676", "#00E676")
            StatusType.ERROR -> Triple("#2D1216", "#FF5252", "#FF5252")
            StatusType.WARNING -> Triple("#2B2310", "#FFD740", "#FFD740")
            StatusType.NEUTRAL -> Triple("#161B26", "#2E3A4E", "#B0BEC5")
        }
        binding.cardLastResult.setCardBackgroundColor(Color.parseColor(bgColor))
        binding.cardLastResult.strokeColor = Color.parseColor(strokeColor)
        binding.tvLastResultTitle.setTextColor(Color.parseColor(textColor))
    }

    private fun appendLog(text: String) {
        binding.tvOutput.append("\n" + text)
        binding.scrollConsole.post {
            binding.scrollConsole.fullScroll(View.FOCUS_DOWN)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        if (isServiceBound) {
            try {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            } catch (_: Exception) {
            }
        }
    }
}
