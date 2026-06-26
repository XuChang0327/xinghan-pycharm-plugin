package com.xinghan.plugin.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil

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

    override fun getState(): XinghanSettings = this

    override fun loadState(state: XinghanSettings) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        fun getInstance(): XinghanSettings =
            ApplicationManager.getApplication().getService(XinghanSettings::class.java)
    }
}
