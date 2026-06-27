package com.xinghan.plugin.actions

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.ui.Messages
import com.xinghan.plugin.services.XinghanService
import java.util.concurrent.CountDownLatch

class BluetoothAction : BaseXinghanAction() {

    override fun update(e: AnActionEvent) {
        val svc = e.project?.let { XinghanService.getInstance(it) }
        e.presentation.isEnabled = e.project != null
        e.presentation.text = if (svc?.isBluetoothConnected == true) "蓝牙断开" else "蓝牙连接"
        e.presentation.icon = if (svc?.isBluetoothConnected == true)
            AllIcons.Actions.Checked else AllIcons.Actions.Share
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val svc = service(project)

        if (svc.isBluetoothConnected) {
            val name = svc.bluetoothName ?: svc.bluetoothAddress
            svc.bluetoothAddress = null
            svc.bluetoothName = null
            showOutput(project)?.appendLine("[蓝牙] 已断开连接：$name，恢复有线模式。")
            return
        }

        val cfg = settings()
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "扫描蓝牙设备...", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true

                if (!ensureDependenciesBackground(project, forBle = true)) return

                val output = showOutput(project)
                output?.clear()
                output?.appendLine("正在扫描星瀚蓝牙设备（前缀：${cfg.bluetoothNamePrefix}）...\n")

                var devices = svc.scanBleDevices(cfg.bluetoothNamePrefix)

                if (devices.isEmpty() && cfg.bluetoothNamePrefix.isNotBlank()) {
                    output?.appendLine("未找到前缀为「${cfg.bluetoothNamePrefix}」的设备，尝试扫描全部 BLE 设备...\n")
                    devices = svc.scanBleDevices("")
                }

                if (devices.isEmpty()) {
                    ApplicationManager.getApplication().invokeLater {
                        Messages.showInfoMessage(project, "未找到可连接的蓝牙设备。", "蓝牙扫描")
                    }
                    return
                }

                // 在 EDT 上弹出选择框
                var chosenIdx = -1
                val latch = CountDownLatch(1)
                ApplicationManager.getApplication().invokeLater {
                    try {
                        val labels = devices.map { d ->
                            val rssiStr = if (d.rssi != null) "  RSSI: ${d.rssi} dBm" else ""
                            "${d.name}  (${d.address})$rssiStr"
                        }.toTypedArray()
                        chosenIdx = Messages.showChooseDialog(
                            project, "请选择要连接的蓝牙设备：",
                            "蓝牙连接", null, labels, labels[0]
                        )
                    } finally { latch.countDown() }
                }
                latch.await()

                if (chosenIdx < 0) return
                val target = devices[chosenIdx]

                output?.appendLine("正在验证连接：${target.name} (${target.address})...")
                val rc = svc.bleConnectCheck(target.address)
                if (rc != 0) {
                    ApplicationManager.getApplication().invokeLater {
                        Messages.showErrorDialog(
                            project,
                            "蓝牙连接验证失败（退出码 $rc）。\n请确认设备已开启 Nordic UART Service。",
                            "蓝牙连接失败"
                        )
                    }
                    return
                }

                svc.bluetoothAddress = target.address
                svc.bluetoothName = target.name
                output?.appendLine("\n[蓝牙] 已连接：${target.name}")
                output?.appendLine("[蓝牙] 后续运行/上传操作将通过蓝牙执行。")
            }
        })
    }
}
