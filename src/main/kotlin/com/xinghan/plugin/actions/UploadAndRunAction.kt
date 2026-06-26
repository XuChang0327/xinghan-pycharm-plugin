package com.xinghan.plugin.actions

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.Messages

class UploadAndRunAction : BaseXinghanAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = getSelectedFile(e) ?: run {
            Messages.showWarningDialog(project, "请先打开或选择要上传并运行的 .py 文件。", "星瀚助手")
            return
        }
        val container = pickContainer(project, "上传并运行到容器") ?: return
        val cfg = settings()
        val svc = service(project)

        if (svc.isRunning) {
            svc.stopRunProcess()
            Thread.sleep(300)
        }

        spawnProcess(
            project,
            buildList {
                add(cfg.pythonPath)
                add(wiredScriptPath(project))
                add(file.path)
                add("--upload-and-run")
                add("--container"); add(container)
                if (cfg.serialPort.isNotBlank()) { add("--port"); add(cfg.serialPort) }
            }
        )
    }
}
