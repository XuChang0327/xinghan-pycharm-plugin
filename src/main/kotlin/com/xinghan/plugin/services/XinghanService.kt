package com.xinghan.plugin.services

import com.google.gson.JsonParser
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.xinghan.plugin.model.BleDeviceInfo
import com.xinghan.plugin.model.DeviceFileInfo
import com.xinghan.plugin.model.PortInfo
import com.xinghan.plugin.settings.XinghanSettings
import com.xinghan.plugin.toolwindow.XinghanOutputPanel
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader

@Service(Service.Level.PROJECT)
class XinghanService(private val project: Project) : Disposable {

    @Volatile var runProcess: Process? = null
    @Volatile var replProcess: Process? = null
    @Volatile var bluetoothAddress: String? = null
    @Volatile var bluetoothName: String? = null

    val isBluetoothConnected get() = bluetoothAddress != null
    val isRunning get() = runProcess?.isAlive == true
    val isReplRunning get() = replProcess?.isAlive == true

    fun extractScript(scriptName: String): File {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "xinghan-plugin")
        tempDir.mkdirs()
        val target = File(tempDir, scriptName)
        val stream: InputStream = javaClass.getResourceAsStream("/scripts/$scriptName")
            ?: throw IllegalStateException("Plugin resource not found: /scripts/$scriptName")
        target.outputStream().use { stream.copyTo(it) }
        return target
    }

    private fun runCapture(command: List<String>): String {
        return try {
            val proc = ProcessBuilder(command).redirectErrorStream(false).start()
            val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
            proc.waitFor()
            out.trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun listXinghanPorts(): List<PortInfo> {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        val json = runCapture(listOf(settings.pythonPath, script, "--list-ports-xinghan-with-mac"))
        return parsePortList(json)
    }

    fun checkMissingDependencies(forBle: Boolean = false): List<String> {
        val settings = XinghanSettings.getInstance()
        val checkCode = if (forBle) {
            "missing=[]\ntry:\n import bleak\nexcept ImportError:\n missing.append('bleak')\nprint(','.join(missing))"
        } else {
            "missing=[]\ntry:\n import serial\nexcept ImportError:\n missing.append('pyserial')\ntry:\n import mpremote\nexcept ImportError:\n missing.append('mpremote')\nprint(','.join(missing))"
        }
        val result = runCapture(listOf(settings.pythonPath, "-c", checkCode))
        return if (result.isBlank()) emptyList() else result.split(",").filter { it.isNotBlank() }
    }

    fun installDependencies(packages: List<String>, output: XinghanOutputPanel?): Boolean {
        val settings = XinghanSettings.getInstance()
        val cmd = listOf(settings.pythonPath, "-m", "pip", "install") + packages
        output?.appendLine("> ${cmd.joinToString(" ")}")
        return try {
            val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
            BufferedReader(InputStreamReader(proc.inputStream, "UTF-8")).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    output?.appendLine(line!!)
                }
            }
            proc.waitFor() == 0
        } catch (e: Exception) {
            output?.appendLine("安装失败: ${e.message}")
            false
        }
    }

    fun listDeviceFiles(port: String, container: String): List<DeviceFileInfo> {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        val json = runCapture(listOf(settings.pythonPath, script,
            "--list-files", "--container", container, "--port", port))
        return try {
            JsonParser.parseString(json).asJsonArray.mapNotNull { el ->
                val obj = el.asJsonObject
                DeviceFileInfo(
                    name = obj.get("name")?.asString ?: return@mapNotNull null,
                    size = obj.get("size")?.asString ?: "?"
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun readDeviceFile(port: String, container: String, filename: String): String? {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        return try {
            val proc = ProcessBuilder(listOf(settings.pythonPath, script,
                "--read-file", filename, "--container", container, "--port", port))
                .redirectErrorStream(false).start()
            val content = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
            if (proc.waitFor() == 0) content else null
        } catch (_: Exception) { null }
    }

    fun deleteDeviceFile(port: String, container: String, filename: String): Int {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        return try {
            ProcessBuilder(listOf(settings.pythonPath, script,
                "--delete", filename, "--container", container, "--port", port))
                .redirectErrorStream(true).start().waitFor()
        } catch (_: Exception) { -1 }
    }

    fun renameDeviceFile(port: String, container: String, oldName: String, newName: String): Int {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        return try {
            ProcessBuilder(listOf(settings.pythonPath, script,
                "--rename", oldName, newName, "--container", container, "--port", port))
                .redirectErrorStream(true).start().waitFor()
        } catch (_: Exception) { -1 }
    }

    fun softReset(port: String?) {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("wired_uploader.py").absolutePath
        val cmd = buildList {
            add(settings.pythonPath); add(script); add("--soft-reset")
            if (!port.isNullOrBlank()) { add("--port"); add(port) }
        }
        try {
            val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
            Thread { proc.waitFor() }.also { it.isDaemon = true }.start()
        } catch (_: Exception) {}
    }

    fun scanBleDevices(namePrefix: String): List<BleDeviceInfo> {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("ble_nus_client.py").absolutePath
        val args = buildList {
            add(settings.pythonPath); add(script); add("--scan")
            add("--timeout"); add(settings.bluetoothScanTimeout.toString())
            if (namePrefix.isNotBlank()) { add("--name-prefix"); add(namePrefix) }
        }
        val json = runCapture(args)
        return parseBleDevices(json)
    }

    fun bleConnectCheck(address: String): Int {
        val settings = XinghanSettings.getInstance()
        val script = extractScript("ble_nus_client.py").absolutePath
        return try {
            ProcessBuilder(listOf(settings.pythonPath, script,
                "--address", address,
                "--timeout", settings.bluetoothCommandTimeout.toString(),
                "--connect-check"))
                .redirectErrorStream(true).start().waitFor()
        } catch (_: Exception) { -1 }
    }

    fun stopRunProcess() {
        runProcess?.let { proc ->
            try { proc.descendants().forEach { it.destroy() }; proc.destroy() } catch (_: Exception) {}
        }
        runProcess = null
    }

    fun stopReplProcess() {
        replProcess?.let { proc ->
            try { proc.descendants().forEach { it.destroy() }; proc.destroy() } catch (_: Exception) {}
        }
        replProcess = null
    }

    override fun dispose() {
        stopRunProcess()
        stopReplProcess()
    }

    companion object {
        fun getInstance(project: Project): XinghanService =
            project.getService(XinghanService::class.java)

        fun parsePortList(json: String): List<PortInfo> = try {
            JsonParser.parseString(json).asJsonArray.mapNotNull { el ->
                val obj = el.asJsonObject
                val device = obj.get("device")?.asString ?: return@mapNotNull null
                PortInfo(
                    device = device,
                    display = obj.get("display")?.asString,
                    serialNumber = obj.get("serial_number")?.let { if (it.isJsonNull) null else it.asString },
                    deviceId = obj.get("device_id")?.let { if (it.isJsonNull) null else it.asString }
                )
            }
        } catch (_: Exception) { emptyList() }

        fun parseBleDevices(json: String): List<BleDeviceInfo> = try {
            JsonParser.parseString(json).asJsonArray.mapNotNull { el ->
                val obj = el.asJsonObject
                BleDeviceInfo(
                    name = obj.get("name")?.asString ?: return@mapNotNull null,
                    address = obj.get("address")?.asString ?: return@mapNotNull null,
                    rssi = obj.get("rssi")?.let { if (it.isJsonNull) null else it.asInt }
                )
            }
        } catch (_: Exception) { emptyList() }
    }
}
