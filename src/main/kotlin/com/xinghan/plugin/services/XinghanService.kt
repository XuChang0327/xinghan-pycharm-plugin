package com.xinghan.plugin.services

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import java.io.File
import java.io.InputStream

@Service(Service.Level.PROJECT)
class XinghanService(private val project: Project) : Disposable {

    @Volatile var runProcess: Process? = null
    @Volatile var bluetoothAddress: String? = null
    @Volatile var bluetoothName: String? = null

    val isBluetoothConnected get() = bluetoothAddress != null
    val isRunning get() = runProcess?.isAlive == true

    /**
     * 将 resources/scripts/ 中的脚本提取到临时目录，每次覆写以确保版本最新。
     * 返回提取后的本地文件路径。
     */
    fun extractScript(scriptName: String): File {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "xinghan-plugin")
        tempDir.mkdirs()
        val target = File(tempDir, scriptName)
        val stream: InputStream = javaClass.getResourceAsStream("/scripts/$scriptName")
            ?: throw IllegalStateException("Plugin resource not found: /scripts/$scriptName")
        target.outputStream().use { stream.copyTo(it) }
        return target
    }

    fun stopRunProcess() {
        runProcess?.let { proc ->
            try {
                proc.descendants().forEach { it.destroy() }
                proc.destroy()
            } catch (_: Exception) {}
        }
        runProcess = null
    }

    override fun dispose() {
        stopRunProcess()
    }

    companion object {
        fun getInstance(project: Project): XinghanService =
            project.getService(XinghanService::class.java)
    }
}
