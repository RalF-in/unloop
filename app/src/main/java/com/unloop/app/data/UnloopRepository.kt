package com.unloop.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class UnloopRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UnloopSettings> = _settings.asStateFlow()

    @Synchronized
    fun updateSettings(transform: (UnloopSettings) -> UnloopSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        saveSettings(updated)
    }

    fun setAppEnabled(packageName: String, enabled: Boolean) {
        updateSettings { current ->
            val existing = current.rules[packageName]
            val updatedRules = current.rules.toMutableMap()
            if (existing != null) {
                updatedRules[packageName] = existing.copy(enabled = enabled)
            } else if (enabled) {
                updatedRules[packageName] = AppRule(
                    packageName = packageName,
                    enabled = true,
                    useCustomTimings = false,
                    usageLimitSeconds = current.defaultUsageLimitSeconds,
                    freezeDurationSeconds = current.defaultFreezeDurationSeconds,
                    idleResetSeconds = current.defaultIdleResetSeconds
                )
            }
            current.copy(rules = updatedRules)
        }
    }

    fun upsertRule(rule: AppRule) {
        updateSettings { current ->
            val updatedRules = current.rules.toMutableMap()
            updatedRules[rule.packageName] = rule
            current.copy(rules = updatedRules)
        }
    }

    fun removeRule(packageName: String) {
        updateSettings { current ->
            val updatedRules = current.rules.toMutableMap()
            updatedRules.remove(packageName)
            current.copy(rules = updatedRules)
        }
    }

    // DND Backup helpers so original user DND state restores cleanly
    fun hasDndBackup(): Boolean = prefs.getBoolean(KEY_DND_BACKUP_SAVED, false)

    fun saveDndBackup(
        interruptionFilter: Int,
        priorityCategories: Int,
        priorityCallSenders: Int,
        priorityMessageSenders: Int,
        suppressedVisualEffects: Int
    ) {
        prefs.edit()
            .putBoolean(KEY_DND_BACKUP_SAVED, true)
            .putInt(KEY_DND_BACKUP_FILTER, interruptionFilter)
            .putInt(KEY_DND_BACKUP_CATS, priorityCategories)
            .putInt(KEY_DND_BACKUP_CALLS, priorityCallSenders)
            .putInt(KEY_DND_BACKUP_MSGS, priorityMessageSenders)
            .putInt(KEY_DND_BACKUP_VISUAL, suppressedVisualEffects)
            .apply()
    }

    data class DndBackup(
        val interruptionFilter: Int,
        val priorityCategories: Int,
        val priorityCallSenders: Int,
        val priorityMessageSenders: Int,
        val suppressedVisualEffects: Int
    )

    fun consumeDndBackup(): DndBackup? {
        if (!hasDndBackup()) return null
        val backup = DndBackup(
            interruptionFilter = prefs.getInt(KEY_DND_BACKUP_FILTER, 1),
            priorityCategories = prefs.getInt(KEY_DND_BACKUP_CATS, 0),
            priorityCallSenders = prefs.getInt(KEY_DND_BACKUP_CALLS, 0),
            priorityMessageSenders = prefs.getInt(KEY_DND_BACKUP_MSGS, 0),
            suppressedVisualEffects = prefs.getInt(KEY_DND_BACKUP_VISUAL, 0)
        )
        prefs.edit().putBoolean(KEY_DND_BACKUP_SAVED, false).apply()
        return backup
    }

    private fun saveSettings(s: UnloopSettings) {
        val root = JSONObject().apply {
            put("focusModeActive", s.focusModeActive)
            put("focusStartedAtMillis", s.focusStartedAtMillis)
            put("focusLockedUntilMillis", s.focusLockedUntilMillis)
            put("defaultUsageLimitSeconds", s.defaultUsageLimitSeconds)
            put("defaultFreezeDurationSeconds", s.defaultFreezeDurationSeconds)
            put("defaultIdleResetSeconds", s.defaultIdleResetSeconds)
            put("kickOutMode", s.kickOutMode.name)
            put("lockMode", s.lockMode.name)
            put("holdUnlockSeconds", s.holdUnlockSeconds)
            put("pinCode", s.pinCode)
            put("timedLockMinutes", s.timedLockMinutes)
            put("autoRestoreOnBoot", s.autoRestoreOnBoot)

            put("silenceConfig", JSONObject().apply {
                put("enableDnd", s.silenceConfig.enableDnd)
                put("blockCallsAndMessages", s.silenceConfig.blockCallsAndMessages)
                put("blockAlarms", s.silenceConfig.blockAlarms)
                put("allowMediaAudio", s.silenceConfig.allowMediaAudio)
                put("hideAllNotifications", s.silenceConfig.hideAllNotifications)
                put("dismissIncomingNotifications", s.silenceConfig.dismissIncomingNotifications)
                put("showMinimalDot", s.silenceConfig.showMinimalDot)
            })

            put("uiConfig", JSONObject().apply {
                put("transparentWallpaperMode", s.uiConfig.transparentWallpaperMode)
                put("glassOpacity", s.uiConfig.glassOpacity.toDouble())
                put("backdropDim", s.uiConfig.backdropDim.toDouble())
                put("accentIndex", s.uiConfig.accentIndex)
            })

            val rulesArr = JSONArray()
            s.rules.values.forEach { r ->
                rulesArr.put(JSONObject().apply {
                    put("packageName", r.packageName)
                    put("enabled", r.enabled)
                    put("useCustomTimings", r.useCustomTimings)
                    put("usageLimitSeconds", r.usageLimitSeconds)
                    put("freezeDurationSeconds", r.freezeDurationSeconds)
                    put("idleResetSeconds", r.idleResetSeconds)
                })
            }
            put("rules", rulesArr)
        }
        prefs.edit().putString(KEY_SETTINGS_JSON, root.toString()).apply()
    }

    private fun loadSettings(): UnloopSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return UnloopSettings()
        return try {
            val root = JSONObject(raw)
            val silenceObj = root.optJSONObject("silenceConfig")
            val silence = SilenceConfig(
                enableDnd = silenceObj?.optBoolean("enableDnd", true) ?: true,
                blockCallsAndMessages = silenceObj?.optBoolean("blockCallsAndMessages", true) ?: true,
                blockAlarms = silenceObj?.optBoolean("blockAlarms", true) ?: true,
                allowMediaAudio = silenceObj?.optBoolean("allowMediaAudio", true) ?: true,
                hideAllNotifications = silenceObj?.optBoolean("hideAllNotifications", true) ?: true,
                dismissIncomingNotifications = silenceObj?.optBoolean("dismissIncomingNotifications", false) ?: false,
                showMinimalDot = silenceObj?.optBoolean("showMinimalDot", true) ?: true
            )

            val uiObj = root.optJSONObject("uiConfig")
            val ui = UiConfig(
                transparentWallpaperMode = uiObj?.optBoolean("transparentWallpaperMode", true) ?: true,
                glassOpacity = uiObj?.optDouble("glassOpacity", 0.20)?.toFloat() ?: 0.20f,
                backdropDim = uiObj?.optDouble("backdropDim", 0.48)?.toFloat() ?: 0.48f,
                accentIndex = uiObj?.optInt("accentIndex", 0) ?: 0
            )

            val rulesMap = LinkedHashMap<String, AppRule>()
            val rulesArr = root.optJSONArray("rules")
            if (rulesArr != null) {
                for (i in 0 until rulesArr.length()) {
                    val obj = rulesArr.optJSONObject(i) ?: continue
                    val pkg = obj.optString("packageName", "")
                    if (pkg.isNotEmpty()) {
                        rulesMap[pkg] = AppRule(
                            packageName = pkg,
                            enabled = obj.optBoolean("enabled", true),
                            useCustomTimings = obj.optBoolean("useCustomTimings", false),
                            usageLimitSeconds = obj.optInt("usageLimitSeconds", 600),
                            freezeDurationSeconds = obj.optInt("freezeDurationSeconds", 300),
                            idleResetSeconds = obj.optInt("idleResetSeconds", 180)
                        )
                    }
                }
            }

            UnloopSettings(
                focusModeActive = root.optBoolean("focusModeActive", false),
                focusStartedAtMillis = root.optLong("focusStartedAtMillis", 0L),
                focusLockedUntilMillis = root.optLong("focusLockedUntilMillis", 0L),
                defaultUsageLimitSeconds = root.optInt("defaultUsageLimitSeconds", 600),
                defaultFreezeDurationSeconds = root.optInt("defaultFreezeDurationSeconds", 300),
                defaultIdleResetSeconds = root.optInt("defaultIdleResetSeconds", 180),
                kickOutMode = runCatching {
                    KickOutMode.valueOf(root.optString("kickOutMode", KickOutMode.SILENT_BOUNCE.name))
                }.getOrDefault(KickOutMode.SILENT_BOUNCE),
                lockMode = runCatching {
                    LockMode.valueOf(root.optString("lockMode", LockMode.NONE.name))
                }.getOrDefault(LockMode.NONE),
                holdUnlockSeconds = root.optInt("holdUnlockSeconds", 8),
                pinCode = root.optString("pinCode", ""),
                timedLockMinutes = root.optInt("timedLockMinutes", 60),
                silenceConfig = silence,
                uiConfig = ui,
                autoRestoreOnBoot = root.optBoolean("autoRestoreOnBoot", true),
                rules = rulesMap
            )
        } catch (_: Exception) {
            UnloopSettings()
        }
    }

    companion object {
        private const val PREFS_NAME = "unloop_prefs_v1"
        private const val KEY_SETTINGS_JSON = "settings_json"
        private const val KEY_DND_BACKUP_SAVED = "dnd_backup_saved"
        private const val KEY_DND_BACKUP_FILTER = "dnd_backup_filter"
        private const val KEY_DND_BACKUP_CATS = "dnd_backup_cats"
        private const val KEY_DND_BACKUP_CALLS = "dnd_backup_calls"
        private const val KEY_DND_BACKUP_MSGS = "dnd_backup_msgs"
        private const val KEY_DND_BACKUP_VISUAL = "dnd_backup_visual"
    }
}
