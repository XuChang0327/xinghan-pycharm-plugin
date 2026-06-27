package com.xinghan.plugin.model

data class PortInfo(
    val device: String,
    val display: String? = null,
    val serialNumber: String? = null,
    val deviceId: String? = null
) {
    fun label(): String = deviceId ?: display ?: device
}
