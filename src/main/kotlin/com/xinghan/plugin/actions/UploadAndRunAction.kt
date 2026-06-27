package com.xinghan.plugin.actions

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.ui.Messages
import java.util.concurrent.CountDownLatch

class UploadAndRunAction : BaseXinghanAction() {

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
        e.presentation.icon = AllIcons.Actions.Rerun
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = getSelectedFile(e) ?: run {
            Messages.showWarningDialog(project, "请先打开或选择要上传并运行的 .py 文件。", "星瀚助手")
            return
        }
        val svc = service(project)
        val cfg = settings()

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "星瀚：上传运行", false) {
            override fun run(indicator: ProgressIndicator) {
                if (svc.isRunning) { svc.stopRunProcess(); Thread.sleep(300) }

                // 选择容器（需要 EDT）
                var container: String? = null
                val latch = CountDownLatch(1)
                ApplicationManager.getApplication().invokeLater {
                    try { container = pickContainer(project, "上传并运行到容器") } finally { latch.countDown() }
                }
                latch.await()
                container ?: return

                if (svc.isBluetoothConnected) {
                    if (!ensureDependenciesBackground(project, forBle = true)) return
                    spawnProcess(project, buildList {
                        add(cfg.pythonPath); add(bleScriptPath(project))
                        addAll(bleBaseArgs(project))
                        add("--upload-and-run"); add(file.path)
                        add("--container"); add(container!!)
                    })
                    return
                }

                if (!ensureDependenciesBackground(project)) return
                val port = resolvePort(project)
                if (port == null) {
                    showOutput(project)?.appendLine("[警告] 未找到星瀚控制器，请连接设备后重试。")
                    return
                }
                spawnProcess(project, buildList {
                    add(cfg.pythonPath); add(wiredScriptPath(project))
                    add(file.path)
                    add("--upload-and-run"); add("--container"); add(container!!)
                    add("--port"); add(port)
                })
            }
        })
    }
}
