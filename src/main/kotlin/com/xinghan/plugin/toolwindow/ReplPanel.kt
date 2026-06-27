package com.xinghan.plugin.toolwindow

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.xinghan.plugin.services.XinghanService
import com.xinghan.plugin.settings.XinghanSettings
import java.awt.*
import java.io.PrintWriter
import java.util.concurrent.CountDownLatch
import javax.swing.*

class ReplPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val outputArea = JTextArea().apply {
        isEditable = false
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        background = Color(30, 30, 30)
        foreground = Color(204, 204, 204)
        margin = Insets(4, 8, 4, 8)
        lineWrap = false
    }
    private val inputField = JTextField().apply {
        isEnabled = false
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        background = Color(45, 45, 45)
        foreground = Color(204, 204, 204)
        caretColor = Color(204, 204, 204)
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Color(80, 80, 80)),
            BorderFactory.createEmptyBorder(2, 6, 2, 6)
        )
    }
    private val connectBtn = JButton("连接 REPL").apply {
        font = Font(font.name, Font.PLAIN, 12)
    }
    private val clearBtn = JButton("清空").apply {
        font = Font(font.name, Font.PLAIN, 12)
    }

    private var stdinWriter: PrintWriter? = null

    init {
        background = Color(30, 30, 30)

        // 工具栏
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            background = Color(45, 45, 45)
            add(connectBtn)
            add(clearBtn)
        }

        // 输出区
        val scrollPane = JScrollPane(outputArea).apply {
            border = BorderFactory.createEmptyBorder()
            background = Color(30, 30, 30)
            viewport.background = Color(30, 30, 30)
        }

        // 输入行
        val inputRow = JPanel(BorderLayout()).apply {
            background = Color(45, 45, 45)
            border = BorderFactory.createEmptyBorder(3, 4, 3, 4)
            val prompt = JLabel(">  ").apply {
                font = Font(Font.MONOSPACED, Font.BOLD, 13)
                foreground = Color(100, 180, 100)
            }
            add(prompt, BorderLayout.WEST)
            add(inputField, BorderLayout.CENTER)
        }

        add(toolbar, BorderLayout.NORTH)
        add(scrollPane, BorderLayout.CENTER)
        add(inputRow, BorderLayout.SOUTH)

        connectBtn.addActionListener { toggleRepl() }
        clearBtn.addActionListener { outputArea.text = "" }
        inputField.addActionListener { sendInput() }
    }

    fun connectRepl() {
        if (XinghanService.getInstance(project).isReplRunning) return
        startReplInBackground()
    }

    private fun toggleRepl() {
        val svc = XinghanService.getInstance(project)
        if (svc.isReplRunning) {
            svc.stopReplProcess()
            inputField.isEnabled = false
            connectBtn.text = "连接 REPL"
            appendOutput("\n[已断开 REPL]\n")
        } else {
            startReplInBackground()
        }
    }

    private fun startReplInBackground() {
        val svc = XinghanService.getInstance(project)
        val cfg = XinghanSettings.getInstance()

        ApplicationManager.getApplication().executeOnPooledThread {
            // 检查 BLE 依赖
            val needsBle = svc.isBluetoothConnected
            if (needsBle) {
                val missing = svc.checkMissingDependencies(forBle = true)
                if (missing.isNotEmpty()) {
                    val pkgList = missing.joinToString(", ")
                    var ok = false
                    val latch = CountDownLatch(1)
                    SwingUtilities.invokeLater {
                        try {
                            val choice = Messages.showYesNoDialog(
                                project, "REPL 需要安装蓝牙依赖：$pkgList\n是否自动安装？",
                                "缺少依赖", "安装", "取消", Messages.getWarningIcon()
                            )
                            ok = (choice == Messages.YES)
                        } finally { latch.countDown() }
                    }
                    latch.await()
                    if (!ok) return@executeOnPooledThread
                    svc.installDependencies(missing, null)
                }
            } else {
                val missing = svc.checkMissingDependencies(forBle = false)
                if (missing.isNotEmpty()) {
                    val pkgList = missing.joinToString(", ")
                    var ok = false
                    val latch = CountDownLatch(1)
                    SwingUtilities.invokeLater {
                        try {
                            val choice = Messages.showYesNoDialog(
                                project, "REPL 需要安装依赖：$pkgList\n是否自动安装？",
                                "缺少依赖", "安装", "取消", Messages.getWarningIcon()
                            )
                            ok = (choice == Messages.YES)
                        } finally { latch.countDown() }
                    }
                    latch.await()
                    if (!ok) return@executeOnPooledThread
                    svc.installDependencies(missing, null)
                }
            }

            // 构建命令
            val command: List<String>
            if (svc.isBluetoothConnected) {
                command = listOf(
                    cfg.pythonPath,
                    svc.extractScript("ble_nus_client.py").absolutePath,
                    "--address", svc.bluetoothAddress!!,
                    "--timeout", cfg.bluetoothCommandTimeout.toString(),
                    "--repl"
                )
            } else {
                // 选择串口
                var port: String? = cfg.serialPort.ifBlank { null }
                if (port == null) {
                    val ports = svc.listXinghanPorts()
                    when {
                        ports.isEmpty() -> {
                            SwingUtilities.invokeLater {
                                Messages.showWarningDialog(project, "未找到星瀚控制器，请连接 USB 线后重试。", "星瀚助手")
                            }
                            return@executeOnPooledThread
                        }
                        ports.size == 1 -> port = ports[0].device
                        else -> {
                            val latch = CountDownLatch(1)
                            SwingUtilities.invokeLater {
                                try {
                                    val labels = ports.map { it.label() }.toTypedArray()
                                    val idx = Messages.showChooseDialog(
                                        project, "选择 REPL 串口：", "REPL 连接", null, labels, labels[0]
                                    )
                                    port = if (idx >= 0) ports[idx].device else null
                                } finally { latch.countDown() }
                            }
                            latch.await()
                            port ?: return@executeOnPooledThread
                        }
                    }
                }
                command = listOf(cfg.pythonPath, "-m", "mpremote", "connect", port!!)
            }

            // 启动进程
            val proc = try {
                ProcessBuilder(command).redirectErrorStream(true).start()
            } catch (ex: Exception) {
                SwingUtilities.invokeLater { appendOutput("启动失败：${ex.message}\n") }
                return@executeOnPooledThread
            }
            svc.replProcess = proc

            val writer = PrintWriter(proc.outputStream.writer(Charsets.UTF_8), true)
            stdinWriter = writer

            SwingUtilities.invokeLater {
                inputField.isEnabled = true
                connectBtn.text = "断开 REPL"
                outputArea.text = ""
                appendOutput("> ${command.joinToString(" ")}\n\n")
            }

            // 读取输出
            proc.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(512)
                while (proc.isAlive) {
                    val n = try { reader.read(buf) } catch (_: Exception) { break }
                    if (n <= 0) break
                    val text = stripAnsi(String(buf, 0, n))
                    SwingUtilities.invokeLater { appendOutput(text) }
                }
            }

            val exitCode = proc.waitFor()
            svc.replProcess = null
            stdinWriter = null
            SwingUtilities.invokeLater {
                inputField.isEnabled = false
                connectBtn.text = "连接 REPL"
                appendOutput("\n[REPL 已断开，退出码 $exitCode]\n")
            }
        }
    }

    private fun sendInput() {
        val text = inputField.text
        inputField.text = ""
        stdinWriter?.println(text) ?: return
        appendOutput(">>> $text\n")
    }

    private fun appendOutput(text: String) {
        SwingUtilities.invokeLater {
            outputArea.append(text)
            outputArea.caretPosition = outputArea.document.length
        }
    }

    private fun stripAnsi(text: String): String =
        text.replace(Regex("\\[[0-9;]*[mGKHFJABCDEFnsu]"), "")
}
