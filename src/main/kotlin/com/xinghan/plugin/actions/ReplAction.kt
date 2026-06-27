package com.xinghan.plugin.actions

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.xinghan.plugin.services.XinghanService
import com.xinghan.plugin.toolwindow.XinghanToolWindowFactory

class ReplAction : BaseXinghanAction() {

    override fun update(e: AnActionEvent) {
        val svc = e.project?.let { XinghanService.getInstance(it) }
        e.presentation.isEnabled = e.project != null
        e.presentation.text = if (svc?.isReplRunning == true) "REPL 断开" else "REPL 连接"
        e.presentation.icon = AllIcons.Debugger.Console
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val svc = service(project)

        if (svc.isReplRunning) {
            svc.stopReplProcess()
            showOutput(project)?.appendLine("[REPL] 已断开。")
            return
        }

        // 显示 REPL 标签页并触发连接
        val replPanel = XinghanToolWindowFactory.getReplPanel(project)
        if (replPanel != null) {
            XinghanToolWindowFactory.showReplTab(project)
            replPanel.connectRepl()
        }
    }
}
