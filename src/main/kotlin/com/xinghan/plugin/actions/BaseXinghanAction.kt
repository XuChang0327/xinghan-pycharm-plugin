package com.xinghan.plugin.actions

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.xinghan.plugin.model.PortInfo
import com.xinghan.plugin.services.XinghanService
import com.xinghan.plugin.settings.XinghanSettings
import com.xinghan.plugin.toolwindow.XinghanOutputPanel
import com.xinghan.plugin.toolwindow.XinghanToolWindowFactory
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.CountDownLatch
import javax.swing.SwingUtilities

abstract class BaseXinghanAction : AnAction() {

    protected val containers = listOf(
        "container1", "container2", "container3", "container4", "container5"
    )

    override fun update(e: AnActionEvent) {
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
        e.presentation.isEnabled = e.project != null && file != null && !file.isDirectory
    }

    protected fun getSelectedFile(e: AnActionEvent): VirtualFile? =
        e.getData(CommonDataKeys.VIRTUAL_FILE)?.takeIf { !it.isDirectory }

    protected fun settings() = XinghanSettings.getInstance()
    protected fun service(project: Project) = XinghanService.getInstance(project)
    protected fun showOutput(project: Project) = XinghanToolWindowFactory.show(project)

    protected fun wiredScriptPath(project: Project) =
        service(project).extractScript("wired_uploader.py").absolutePath

    protected fun bleScriptPath(project: Project) =
        service(project).extractScript("ble_nus_client.py").absolutePath

    /** 弹出容器选择框，必须在 EDT 上调用 */
    protected fun pickContainer(project: Project, title: String): String? {
        val idx = Messages.showChooseDialog(
            project, "请选择要使用的容器：", title, null,
            containers.toTypedArray(), containers[0]
        )
        return if (idx >= 0) containers[idx] else null
    }

    /**
     * 检查依赖并按需安装。在后台线程中调用：弹窗用 invokeLater+CountDownLatch 切回 EDT。
     * 返回 true 表示依赖齐全可以继续。
     */
    protected fun ensureDependenciesBackground(project: Project, forBle: Boolean = false): Boolean {
        val svc = service(project)
        val missing = svc.checkMissingDependencies(forBle)
        if (missing.isEmpty()) return true

        val pkgList = missing.joinToString(", ")
        var userSaidYes = false
        val dialogLatch = CountDownLatch(1)
        ApplicationManager.getApplication().invokeLater {
            try {
                val choice = Messages.showYesNoDialog(
                    project,
                    "星瀚插件需要安装 Python 依赖：$pkgList\n是否自动安装？",
                    "缺少依赖", "自动安装", "取消", Messages.getWarningIcon()
                )
                userSaidYes = (choice == Messages.YES)
            } finally { dialogLatch.countDown() }
        }
        dialogLatch.await()
        if (!userSaidYes) return false

        var output: XinghanOutputPanel? = null
        val panelLatch = CountDownLatch(1)
        ApplicationManager.getApplication().invokeLater {
            try {
                output = showOutput(project)
                output?.clear()
                output?.appendLine("正在安装 Python 依赖...\n")
            } finally { panelLatch.countDown() }
        }
        panelLatch.await()

        val ok = svc.installDependencies(missing, output)
        if (ok) {
            output?.appendLine("\n依赖安装成功")
        } else {
            output?.appendLine("\n依赖安装失败，请手动运行：\n${settings().pythonPath} -m pip install ${missing.joinToString(" ")}")
        }
        return ok
    }

    /**
     * 解析要使用的串口。在后台线程中调用。
     * - 设置中指定了端口 → 直接返回
     * - 0 个设备 → 返回 null
     * - 1 个设备 → 自动返回
     * - 2+ 个设备 → EDT 弹出选择
     */
    protected fun resolvePort(project: Project): String? {
        val cfg = settings()
        if (cfg.serialPort.isNotBlank()) return cfg.serialPort
        val ports = service(project).listXinghanPorts()
        return when {
            ports.isEmpty() -> null
            ports.size == 1 -> ports[0].device
            else -> pickPortOnEdt(project, ports)
        }
    }

    private fun pickPortOnEdt(project: Project, ports: List<PortInfo>): String? {
        var result: String? = null
        val latch = CountDownLatch(1)
        ApplicationManager.getApplication().invokeLater {
            try {
                val labels = ports.map { it.label() }.toTypedArray()
                val idx = Messages.showChooseDialog(
                    project, "检测到多个星瀚控制器，请选择端口：",
                    "选择端口", null, labels, labels[0]
                )
                result = if (idx >= 0) ports[idx].device else null
            } finally { latch.countDown() }
        }
        latch.await()
        return result
    }

    /** 构建 BLE 通用参数 */
    protected fun bleBaseArgs(project: Project): List<String> {
        val svc = service(project)
        val cfg = settings()
        return listOf("--address", svc.bluetoothAddress!!, "--timeout", cfg.bluetoothCommandTimeout.toString())
    }

    /**
     * 阻塞式执行命令，流式输出到面板。适合「上传」等有限时长操作。
     * 可在后台线程调用。
     */
    protected fun runProcess(
        project: Project,
        taskTitle: String,
        command: List<String>,
        onFinish: ((exitCode: Int) -> Unit)? = null
    ) {
        val output = showOutput(project) ?: return
        output.clear()
        output.appendLine("> ${command.joinToString(" ")}")
        output.appendLine("")

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, taskTitle, false) {
            override fun run(indicator: ProgressIndicator) {
                val proc = ProcessBuilder(command).redirectErrorStream(true).start()
                service(project).runProcess = proc
                BufferedReader(InputStreamReader(proc.inputStream, "UTF-8")).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) output.appendLine(line!!)
                }
                val exitCode = proc.waitFor()
                service(project).runProcess = null
                output.appendLine(""); output.appendLine("[退出码 $exitCode]")
                onFinish?.invoke(exitCode)
            }
        })
    }

    /**
     * 启动长驻进程（如「在设备上运行」）。可在后台线程或 EDT 调用。
     * showOutput 需要 EDT；内部用 invokeLater 处理。
     */
    protected fun spawnProcess(
        project: Project,
        command: List<String>,
        onExit: ((exitCode: Int) -> Unit)? = null
    ) {
        val output: XinghanOutputPanel?
        if (SwingUtilities.isEventDispatchThread()) {
            output = showOutput(project)
        } else {
            var panel: XinghanOutputPanel? = null
            val latch = CountDownLatch(1)
            ApplicationManager.getApplication().invokeLater {
                try { panel = showOutput(project) } finally { latch.countDown() }
            }
            latch.await()
            output = panel
        }
        if (output == null) return

        output.clear()
        output.appendLine("> ${command.joinToString(" ")}")
        output.appendLine("")

        val proc = ProcessBuilder(command).redirectErrorStream(true).start()
        service(project).runProcess = proc

        Thread {
            BufferedReader(InputStreamReader(proc.inputStream, "UTF-8")).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) output.appendLine(line!!)
            }
            val exitCode = proc.waitFor()
            service(project).runProcess = null
            output.appendLine(""); output.appendLine("[退出码 $exitCode]")
            onExit?.invoke(exitCode)
        }.also { it.isDaemon = true }.start()
    }
}
