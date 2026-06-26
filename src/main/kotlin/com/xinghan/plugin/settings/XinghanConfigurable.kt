package com.xinghan.plugin.settings

import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBLabel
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

    override fun getDisplayName() = "星瀚助手"

    override fun createComponent(): JComponent {
        val settings = XinghanSettings.getInstance()

        pythonPathField = JBTextField(settings.pythonPath)
        serialPortField = JBTextField(settings.serialPort)
        bluetoothPrefixField = JBTextField(settings.bluetoothNamePrefix)
        btScanTimeoutField = JBTextField(settings.bluetoothScanTimeout.toString())
        btCmdTimeoutField = JBTextField(settings.bluetoothCommandTimeout.toString())
        btRunContainerField = JBTextField(settings.bluetoothRunContainer)

        panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Python 解释器路径:"), pythonPathField!!, 1, false)
            .addLabeledComponent(JBLabel("串口 (留空自动检测):"), serialPortField!!, 1, false)
            .addSeparator()
            .addLabeledComponent(JBLabel("蓝牙名称前缀:"), bluetoothPrefixField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙扫描超时 (秒):"), btScanTimeoutField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙命令超时 (秒):"), btCmdTimeoutField!!, 1, false)
            .addLabeledComponent(JBLabel("蓝牙运行容器:"), btRunContainerField!!, 1, false)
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
               btRunContainerField?.text != s.bluetoothRunContainer
    }

    override fun apply() {
        val s = XinghanSettings.getInstance()
        s.pythonPath = pythonPathField?.text?.trim() ?: "python3"
        s.serialPort = serialPortField?.text?.trim() ?: ""
        s.bluetoothNamePrefix = bluetoothPrefixField?.text?.trim() ?: "ybc-r2"
        s.bluetoothScanTimeout = btScanTimeoutField?.text?.trim()?.toIntOrNull() ?: 6
        s.bluetoothCommandTimeout = btCmdTimeoutField?.text?.trim()?.toIntOrNull() ?: 8
        s.bluetoothRunContainer = btRunContainerField?.text?.trim() ?: "container1"
    }

    override fun reset() {
        val s = XinghanSettings.getInstance()
        pythonPathField?.text = s.pythonPath
        serialPortField?.text = s.serialPort
        bluetoothPrefixField?.text = s.bluetoothNamePrefix
        btScanTimeoutField?.text = s.bluetoothScanTimeout.toString()
        btCmdTimeoutField?.text = s.bluetoothCommandTimeout.toString()
        btRunContainerField?.text = s.bluetoothRunContainer
    }
}
