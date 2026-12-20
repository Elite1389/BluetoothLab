package com.bluetoothlab.data.repository

import android.content.Context
import com.bluetoothlab.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Persists device configuration and app settings locally (SharedPreferences + JSON). */
class DeviceConfigurationRepository(context: Context) {
    private val prefs = context.getSharedPreferences("bluetooth_lab", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<DeviceConfig> = _config.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    @Synchronized
    fun updateConfig(transform: (DeviceConfig) -> DeviceConfig) {
        val n = transform(_config.value)
        _config.value = n
        prefs.edit().putString(KEY_CONFIG, encode(n)).apply()
    }

    @Synchronized
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val n = transform(_settings.value)
        _settings.value = n
        prefs.edit()
            .putBoolean("haptics", n.haptics).putBoolean("animations", n.animations)
            .putBoolean("autoCleanup", n.autoCleanup).putInt("advTimeoutSec", n.advTimeoutSec)
            .putInt("maxClients", n.maxClients).apply()
    }

    private fun loadSettings() = AppSettings(
        haptics = prefs.getBoolean("haptics", true),
        animations = prefs.getBoolean("animations", true),
        autoCleanup = prefs.getBoolean("autoCleanup", true),
        advTimeoutSec = prefs.getInt("advTimeoutSec", 0),
        maxClients = prefs.getInt("maxClients", 1),
    )

    private fun loadConfig(): DeviceConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return DeviceConfig()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(DeviceConfig())
    }

    private fun encode(c: DeviceConfig): String = JSONObject().apply {
        put("name", c.name); put("description", c.description)
        put("category", c.category.name); put("advMode", c.advMode.name)
        put("connectable", c.connectable)
        put("uuids", JSONArray(c.advertisedUuids))
        put("mfrEnabled", c.manufacturerDataEnabled); put("mfrHex", c.manufacturerDataHex)
        put("services", JSONArray(c.services.map { s ->
            JSONObject().apply {
                put("uuid", s.uuid); put("name", s.name)
                put("chars", JSONArray(s.characteristics.map { ch ->
                    JSONObject().apply {
                        put("uuid", ch.uuid); put("name", ch.name); put("type", ch.dataType.name)
                        put("value", ch.value); put("r", ch.read); put("w", ch.write)
                        put("n", ch.notify); put("i", ch.indicate); put("test", ch.isTestData)
                    }
                }))
            }
        }))
    }.toString()

    private fun decode(o: JSONObject): DeviceConfig {
        val d = DeviceConfig()
        val uuids = o.optJSONArray("uuids")?.let { a -> List(a.length()) { a.getString(it) } } ?: d.advertisedUuids
        val services = o.optJSONArray("services")?.let { sa ->
            List(sa.length()) { i ->
                val s = sa.getJSONObject(i)
                val ca = s.getJSONArray("chars")
                ServiceConfig(s.getString("uuid"), s.getString("name"), List(ca.length()) { j ->
                    val c = ca.getJSONObject(j)
                    CharacteristicConfig(
                        c.getString("uuid"), c.getString("name"),
                        runCatching { DataType.valueOf(c.getString("type")) }.getOrDefault(DataType.TEXT),
                        c.optString("value"), c.optBoolean("r", true), c.optBoolean("w"),
                        c.optBoolean("n"), c.optBoolean("i"), c.optBoolean("test", true),
                    )
                })
            }
        } ?: d.services
        return DeviceConfig(
            name = o.optString("name", d.name), description = o.optString("description", d.description),
            category = runCatching { DeviceCategory.valueOf(o.getString("category")) }.getOrDefault(d.category),
            advMode = runCatching { AdvMode.valueOf(o.getString("advMode")) }.getOrDefault(d.advMode),
            connectable = o.optBoolean("connectable", true), advertisedUuids = uuids,
            manufacturerDataEnabled = o.optBoolean("mfrEnabled"), manufacturerDataHex = o.optString("mfrHex"),
            services = services,
        )
    }

    private companion object { const val KEY_CONFIG = "config_v1" }
}
