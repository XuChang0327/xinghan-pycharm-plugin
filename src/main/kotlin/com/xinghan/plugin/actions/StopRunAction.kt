package com.xinghan.plugin.actions

import com.intellij.openapi.actionSystem.AnActionEvent
import com.xinghan.plugin.toolwindow.XinghanToolWindowFactory

class StopRunAction : BaseXinghanAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val svc = service(project)
        val output = XinghanToolWindowFactory.show(project)

        if (!svc.isRunning) {
            output?.appendLine("[信息] 当前没有在设备上运行的程序。")
            return
        }

        svc.stopRunProcess()
        output?.appendLine("[信息] 已停止设备上的程序。")
    }

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
    }
}
