package com.xinghan.plugin.toolwindow

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory
import javax.swing.SwingUtilities

class XinghanToolWindowFactory : ToolWindowFactory {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val contentFactory = ContentFactory.getInstance()
        val cm = toolWindow.contentManager

        val outputPanel = XinghanOutputPanel()
        cm.addContent(contentFactory.createContent(outputPanel, "输出", false))

        val deviceFilesPanel = DeviceFilesPanel(project)
        cm.addContent(contentFactory.createContent(deviceFilesPanel, "设备文件", false))

        val replPanel = ReplPanel(project)
        cm.addContent(contentFactory.createContent(replPanel, "REPL", false))
    }

    companion object {

        private fun toolWindow(project: Project) =
            ToolWindowManager.getInstance(project).getToolWindow("星瀚助手")

        // ---- 输出面板 ----

        fun getOutputPanel(project: Project): XinghanOutputPanel? {
            val cm = toolWindow(project)?.contentManager ?: return null
            for (i in 0 until cm.contentCount) {
                val comp = cm.getContent(i)?.component
                if (comp is XinghanOutputPanel) return comp
            }
            return null
        }

        /** 显示工具窗口，选中输出标签，返回面板。必须在 EDT 上调用。 */
        fun show(project: Project): XinghanOutputPanel? {
            val tw = toolWindow(project) ?: return null
            tw.show()
            val cm = tw.contentManager
            for (i in 0 until cm.contentCount) {
                val content = cm.getContent(i)
                if (content?.component is XinghanOutputPanel) {
                    cm.setSelectedContent(content!!)
                    return content.component as XinghanOutputPanel
                }
            }
            return null
        }

        // ---- 设备文件面板 ----

        fun getDeviceFilesPanel(project: Project): DeviceFilesPanel? {
            val cm = toolWindow(project)?.contentManager ?: return null
            for (i in 0 until cm.contentCount) {
                val comp = cm.getContent(i)?.component
                if (comp is DeviceFilesPanel) return comp
            }
            return null
        }

        fun showDeviceFilesTab(project: Project) {
            val tw = toolWindow(project) ?: return
            tw.show()
            val cm = tw.contentManager
            for (i in 0 until cm.contentCount) {
                val content = cm.getContent(i)
                if (content?.component is DeviceFilesPanel) {
                    cm.setSelectedContent(content!!)
                    break
                }
            }
        }

        // ---- REPL 面板 ----

        fun getReplPanel(project: Project): ReplPanel? {
            val cm = toolWindow(project)?.contentManager ?: return null
            for (i in 0 until cm.contentCount) {
                val comp = cm.getContent(i)?.component
                if (comp is ReplPanel) return comp
            }
            return null
        }

        fun showReplTab(project: Project) {
            SwingUtilities.invokeLater {
                val tw = toolWindow(project) ?: return@invokeLater
                tw.show()
                val cm = tw.contentManager
                for (i in 0 until cm.contentCount) {
                    val content = cm.getContent(i)
                    if (content?.component is ReplPanel) {
                        cm.setSelectedContent(content!!)
                        break
                    }
                }
            }
        }

        // ---- Legacy alias ----

        /** Alias kept for backward compatibility with BaseXinghanAction.showOutput(). */
        fun getPanel(project: Project): XinghanOutputPanel? = getOutputPanel(project)
    }
}
