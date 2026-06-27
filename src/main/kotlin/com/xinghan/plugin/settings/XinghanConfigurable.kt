package com.xinghan.plugin.settings

import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import javax.swing.JComponent
import javax.swing.JPanel

class XinghanConfigurable : Configurable {

    private var panel: JPanel? = null
    private var pythonPathField: JBTextField? = null
    private var serialPortField: JBTextField? = null
    private var bluetoothPrefixField: JBTextField? = null
    private var btScanTimeoutField: JBTextField? = null
    private var btCmdTimeoutField: JBTextField? = null
    private var btRunContainerField: JBTextField? = null
    private var wifiPresetsArea: JBTextArea? = null

    override fun getDisplayName() = "星瀚助手"

    override fun createComponent(): JComponent {
        val settings = XinghanSettings.getInstance()

        pythonPathField = JBTextField(settings.pythonPath)
        serialPortField = JBTextField(settings.serialPort)
        bluetoothPrefixField = JBTextField(settings.bluetoothNamePrefix)
        btScanTimeoutField = JBTextField(settings.bluetoothScanTimeout.toString())
        btCmdTimeoutField = JBTextField(settings.bluetoothCommandTimeout.toString())
        btRunContainerField = JBTextField(settings.bluetoothRunContainer)

        wifiPresetsArea = JBTextArea(settings.wifiPresetsText, 6, 40).apply {
            lineWrap = false
            wrapStyleWord = false
            toolTipText = "每行一个预设，格式：WiFi名称|密码|认证模式(0-4, 默认3)"
        }
        val wifiScroll = JBScrollPane(wifiPresetsArea).also {
            it.border = com.intellij.ui.IdeBorderFactory.createTitledBorder("WiFi 预设（每行：ssid|密码|认证）")
        }

        panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Python 解释器路径:"), pythonPathField!!, 1, false)
            .addLabeledComponent(JBLabel("串口 (留空自动检测):"), serialPortField!!, 1, false)
            .addSeparator()
            .addLabeledComponent(JBLabel("蓝牙名称前缀:"), bluetoothPrefixField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙扫描超时 (秒):"), btScanTimeoutField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙命令超时 (秒):"), btCmdTimeoutField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙运行容器:"), btRunContainerField!!, 1, false)
            .addSeparator()
            .addComponent(wifiScroll)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        return panel!!
    }

    override fun isModified(): Boolean {
        val s = XinghanSettings.getInstance()
        return pythonPathField?.text != s.pythonPath ||
               serialPortField?.text != s.serialPort ||
               bluetoothPrefixField?.text != s.bluetoothNamePrefix ||
               btScanTimeoutField?.text != s.bluetoothScanTimeout.toString() ||
               btCmdTimeoutField?.text != s.bluetoothCommandTimeout.toString() ||
               btRunContainerField?.text != s.bluetoothRunContainer ||
               wifiPresetsArea?.text != s.wifiPresetsText
    }

    override fun apply() {
        val s = XinghanSettings.getInstance()
        s.pythonPath = pythonPathField?.text?.trim() ?: "python3"
        s.serialPort = serialPortField?.text?.trim() ?: ""
        s.bluetoothNamePrefix = bluetoothPrefixField?.text?.trim() ?: "ybc-r2"
        s.bluetoothScanTimeout = btScanTimeoutField?.text?.trim()?.toIntOrNull() ?: 6
        s.bluetoothCommandTimeout = btCmdTimeoutField?.text?.trim()?.toIntOrNull() ?: 8
        s.bluetoothRunContainer = btRunContainerField?.text?.trim() ?: "container1"
        s.wifiPresetsText = wifiPresetsArea?.text?.trim() ?: ""
    }

    override fun reset() {
        val s = XinghanSettings.getInstance()
        pythonPathField?.text = s.pythonPath
        serialPortField?.text = s.serialPort
        bluetoothPrefixField?.text = s.bluetoothNamePrefix
        btScanTimeoutField?.text = s.bluetoothScanTimeout.toString()
        btCmdTimeoutField?.text = s.bluetoothCommandTimeout.toString()
        btRunContainerField?.text = s.bluetoothRunContainer
        wifiPresetsArea?.text = s.wifiPresetsText
    }
}
