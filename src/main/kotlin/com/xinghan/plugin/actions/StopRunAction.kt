package com.xinghan.plugin.actions

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.xinghan.plugin.toolwindow.XinghanToolWindowFactory

class StopRunAction : BaseXinghanAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val svc = service(project)
        val output = XinghanToolWindowFactory.show(project)

        if (!svc.isRunning && !svc.isBluetoothConnected) {
            output?.appendLine("[信息] 当前没有在设备上运行的程序。")
            return
        }

        val cfg = settings()

        // 记录当前是否为蓝牙模式
        val isBle = svc.isBluetoothConnected

        // 先停止本机进程
        if (svc.isRunning) {
            svc.stopRunProcess()
        }

        if (isBle) {
            // 蓝牙模式：向设备发送停止命令
            output?.appendLine("[信息] 正在通过蓝牙停止设备...")
            ProgressManager.getInstance().run(object : Task.Backgroundable(project, "星瀚：停止", false) {
                override fun run(indicator: ProgressIndicator) {
                    Thread.sleep(300)
                    val proc = ProcessBuilder(buildList {
                        add(cfg.pythonPath); add(bleScriptPath(project))
                        addAll(bleBaseArgs(project)); add("--stop")
                    }).redirectErrorStream(true).start()
                    proc.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { output?.appendLine(it) }
                    val code = proc.waitFor()
                    if (code == 0) output?.appendLine("[信息] 已通过蓝牙停止设备运行。")
                    else output?.appendLine("[警告] 蓝牙停止命令失败（退出码 $code），请手动复位设备。")
                }
            })
        } else {
            // 有线模式：发送软复位
            output?.appendLine("[信息] 已停止本机进程，正在向设备发送软复位...")
            ProgressManager.getInstance().run(object : Task.Backgroundable(project, "星瀚：复位", false) {
                override fun run(indicator: ProgressIndicator) {
                    Thread.sleep(500) // 等待串口释放
                    svc.softReset(cfg.serialPort.ifBlank { null })
                    output?.appendLine("[信息] 已发送软复位。")
                }
            })
        }
    }

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
        e.presentation.icon = AllIcons.Actions.Suspend
    }
}
