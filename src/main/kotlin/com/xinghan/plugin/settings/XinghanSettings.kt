package com.xinghan.plugin.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil
import com.xinghan.plugin.model.WifiPreset

@State(
    name = "XinghanSettings",
    storages = [Storage("XinghanSettings.xml")]
)
class XinghanSettings : PersistentStateComponent<XinghanSettings> {

    var pythonPath: String = "python3"
    var serialPort: String = ""
    var bluetoothNamePrefix: String = "ybc-r2"
    var bluetoothScanTimeout: Int = 6
    var bluetoothCommandTimeout: Int = 8
    var bluetoothRunContainer: String = "container1"
    /** 格式：每行一条 "SSID|密码|authMode"，authMode 可省略默认为 3 */
    var wifiPresetsText: String = ""

    fun getWifiPresets(): List<WifiPreset> =
        wifiPresetsText.lines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size >= 2)
                    WifiPreset(parts[0].trim(), parts[1].trim(), parts.getOrNull(2)?.toIntOrNull() ?: 3)
                else null
            }

    override fun getState(): XinghanSettings = this

    override fun loadState(state: XinghanSettings) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        fun getInstance(): XinghanSettings =
            ApplicationManager.getApplication().getService(XinghanSettings::class.java)
    }
}
