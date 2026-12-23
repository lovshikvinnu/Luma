package com.lovshikvinnu.luma.platform.notifications

internal const val CHANNEL_IMPORTANCE_NONE = 0
internal const val CHANNEL_IMPORTANCE_DEFAULT = 3
internal const val CHANNEL_IMPORTANCE_HIGH = 4
internal const val CHANNEL_VISIBILITY_NO_OVERRIDE = -1000

/**
 * Snapshot of an existing legacy notification channel's configuration and user modifications.
 */
data class LegacyChannelSnapshot(
    val id: String,
    val name: String,
    val description: String?,
    val importance: Int,
    val userSetImportance: Boolean,
    val userSetSound: Boolean,
    val hasCustomSound: Boolean,
    val vibrationEnabled: Boolean,
    val hasVibrationPattern: Boolean,
    val showLights: Boolean,
    val lightColor: Int,
    val bypassDnd: Boolean,
    val lockscreenVisibility: Int,
    val showBadge: Boolean,
)

/**
 * Migration plan for creating a v2 reminder channel while respecting legacy user preferences.
 */
data class MigratedChannelPlan(
    val targetImportance: Int,
    val preserveLegacyAudioAndAttributes: Boolean,
    val enableVibration: Boolean,
    val copyVibrationPattern: Boolean,
    val enableLights: Boolean,
    val lightColor: Int,
    val bypassDnd: Boolean,
    val lockscreenVisibility: Int?,
    val showBadge: Boolean,
    val updatedLegacyName: String?,
)

internal object ReminderChannelMigrationPolicy {

    fun legacyLabel(baseName: String): String = "$baseName (legacy)"

    fun plan(
        baseName: String,
        legacy: LegacyChannelSnapshot?,
    ): MigratedChannelPlan {
        if (legacy == null) {
            return MigratedChannelPlan(
                targetImportance = CHANNEL_IMPORTANCE_HIGH,
                preserveLegacyAudioAndAttributes = false,
                enableVibration = false,
                copyVibrationPattern = false,
                enableLights = false,
                lightColor = 0,
                bypassDnd = false,
                lockscreenVisibility = null,
                showBadge = true,
                updatedLegacyName = null,
            )
        }

        val targetImportance = when {
            legacy.importance == CHANNEL_IMPORTANCE_NONE -> CHANNEL_IMPORTANCE_NONE
            legacy.importance in 1 until CHANNEL_IMPORTANCE_HIGH &&
                (legacy.userSetImportance || legacy.importance != CHANNEL_IMPORTANCE_DEFAULT) ->
                legacy.importance
            else -> CHANNEL_IMPORTANCE_HIGH
        }

        val targetLegacyLabel = legacyLabel(baseName)
        val updatedLegacyName = if (legacy.name == targetLegacyLabel) null else targetLegacyLabel

        return MigratedChannelPlan(
            targetImportance = targetImportance,
            preserveLegacyAudioAndAttributes = legacy.userSetSound || legacy.hasCustomSound,
            enableVibration = legacy.vibrationEnabled,
            copyVibrationPattern = legacy.vibrationEnabled && legacy.hasVibrationPattern,
            enableLights = legacy.showLights,
            lightColor = if (legacy.showLights || legacy.lightColor != 0) legacy.lightColor else 0,
            bypassDnd = legacy.bypassDnd,
            lockscreenVisibility = legacy.lockscreenVisibility.takeIf {
                it != CHANNEL_VISIBILITY_NO_OVERRIDE
            },
            showBadge = legacy.showBadge,
            updatedLegacyName = updatedLegacyName,
        )
    }
}
