package com.xinghan.plugin.toolwindow

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory

class XinghanToolWindowFactory : ToolWindowFactory {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = XinghanOutputPanel()
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }

    companion object {

        /** 获取输出面板，不自动显示窗口 */
        fun getPanel(project: Project): XinghanOutputPanel? {
            val tw = ToolWindowManager.getInstance(project).getToolWindow("星瀚助手") ?: return null
            return tw.contentManager.getContent(0)?.component as? XinghanOutputPanel
        }

        /** 显示输出窗口并返回面板 */
        fun show(project: Project): XinghanOutputPanel? {
            val tw = ToolWindowManager.getInstance(project).getToolWindow("星瀚助手") ?: return null
            tw.show()
            return tw.contentManager.getContent(0)?.component as? XinghanOutputPanel
        }
    }
}
