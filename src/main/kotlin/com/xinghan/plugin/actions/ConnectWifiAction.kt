package com.xinghan.plugin.actions

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.ui.Messages
import java.util.concurrent.CountDownLatch

class ConnectWifiAction : BaseXinghanAction() {

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
        e.presentation.icon = AllIcons.General.Web
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val cfg = settings()
        val presets = cfg.getWifiPresets()

        // 构建选项：预设 + 手动输入
        val optionLabels = (presets.map { "${it.ssid}（预设）" } + listOf("手动输入 WiFi...")).toTypedArray()

        val idx = Messages.showChooseDialog(
            project, "选择要连接的 WiFi：", "WiFi 连接", null, optionLabels, optionLabels[0]
        )
        if (idx < 0) return

        var ssid: String
        var password: String
        var authMode: Int

        if (idx < presets.size) {
            val preset = presets[idx]
            ssid = preset.ssid; password = preset.password; authMode = preset.authMode
        } else {
            // 手动输入
            val input = Messages.showInputDialog(
                project,
                "格式：WiFi名称 密码（用空格分隔）",
                "手动输入 WiFi",
                Messages.getQuestionIcon()
            ) ?: return
            val spaceIdx = input.indexOf(' ')
            if (spaceIdx < 0) {
                Messages.showErrorDialog(project, "格式错误，请输入：WiFi名称 密码（用空格分隔）", "星瀚助手")
                return
            }
            ssid = input.substring(0, spaceIdx)
            password = input.substring(spaceIdx + 1)
            authMode = 3
        }

        val finalSsid = ssid; val finalPassword = password; val finalAuth = authMode

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "星瀚：连接 WiFi", false) {
            override fun run(indicator: ProgressIndicator) {
                if (!ensureDependenciesBackground(project)) return

                val port = resolvePort(project)
                if (port == null) {
                    showOutput(project)?.appendLine("[警告] 未找到星瀚控制器，请连接设备后重试。")
                    return
                }

                runProcess(project, "WiFi 连接", buildList {
                    add(cfg.pythonPath); add(wiredScriptPath(project))
                    add("--wifi"); add(finalSsid); add(finalPassword)
                    add("--wifi-auth"); add(finalAuth.toString())
                    add("--port"); add(port)
                })
            }
        })
    }
}
