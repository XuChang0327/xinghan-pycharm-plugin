package com.xinghan.plugin.actions

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.xinghan.plugin.services.XinghanService
import com.xinghan.plugin.settings.XinghanSettings
import com.xinghan.plugin.toolwindow.XinghanToolWindowFactory
import java.io.BufferedReader
import java.io.InputStreamReader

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

    /** 弹出容器选择框，返回所选容器名，取消则返回 null */
    protected fun pickContainer(project: Project, title: String): String? {
        val idx = Messages.showChooseDialog(
            project,
            "请选择要使用的容器：",
            title,
            null,
            containers.toTypedArray(),
            containers[0]
        )
        return if (idx >= 0) containers[idx] else null
    }

    /**
     * 在后台线程中执行命令并等待结束，把输出流式写入输出面板。
     * 适合「上传」这类有限时长的操作。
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
                val proc = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                service(project).runProcess = proc

                BufferedReader(InputStreamReader(proc.inputStream, "UTF-8")).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        output.appendLine(line!!)
                    }
                }

                val exitCode = proc.waitFor()
                service(project).runProcess = null
                output.appendLine("")
                output.appendLine("[退出码 $exitCode]")
                onFinish?.invoke(exitCode)
            }
        })
    }

    /**
     * 启动长驻进程（如「在设备上运行」），后台线程读取输出，不阻塞 UI。
     * 进程引用存入 XinghanService.runProcess，供 StopRunAction 终止。
     */
    protected fun spawnProcess(
        project: Project,
        command: List<String>,
        onExit: ((exitCode: Int) -> Unit)? = null
    ) {
        val output = showOutput(project) ?: return
        output.clear()
        output.appendLine("> ${command.joinToString(" ")}")
        output.appendLine("")

        val proc = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        service(project).runProcess = proc

        Thread {
            BufferedReader(InputStreamReader(proc.inputStream, "UTF-8")).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    output.appendLine(line!!)
                }
            }
            val exitCode = proc.waitFor()
            service(project).runProcess = null
            output.appendLine("")
            output.appendLine("[退出码 $exitCode]")
            onExit?.invoke(exitCode)
        }.also { it.isDaemon = true }.start()
    }
}
