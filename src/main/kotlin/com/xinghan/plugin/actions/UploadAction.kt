package com.xinghan.plugin.actions

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.Messages

class UploadAction : BaseXinghanAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = getSelectedFile(e) ?: run {
            Messages.showWarningDialog(project, "请先打开或选择要上传的 .py 文件。", "星瀚助手")
            return
        }
        val container = pickContainer(project, "上传到容器") ?: return
        val cfg = settings()

        runProcess(
            project,
            "上传到星瀚控制器",
            buildList {
                add(cfg.pythonPath)
                add(wiredScriptPath(project))
                add(file.path)
                add("--container"); add(container)
                if (cfg.serialPort.isNotBlank()) { add("--port"); add(cfg.serialPort) }
            }
        )
    }
}
