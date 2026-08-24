package com.diego.dj.feature.mixer

internal enum class MixerWindowMode {
    COMPACT_SINGLE,
    COMPACT_DUAL,
    MEDIUM,
    EXPANDED,
}

internal fun resolveMixerWindowMode(widthDp: Float, heightDp: Float): MixerWindowMode = when {
    heightDp > widthDp || widthDp < MIN_DUAL_DECK_WIDTH_DP -> MixerWindowMode.COMPACT_SINGLE
    widthDp >= EXPANDED_WIDTH_DP && heightDp >= MEDIUM_HEIGHT_DP -> MixerWindowMode.EXPANDED
    heightDp < MEDIUM_HEIGHT_DP || widthDp < MEDIUM_WIDTH_DP -> MixerWindowMode.COMPACT_DUAL
    else -> MixerWindowMode.MEDIUM
}

private const val MIN_DUAL_DECK_WIDTH_DP = 520f
private const val MEDIUM_WIDTH_DP = 700f
private const val EXPANDED_WIDTH_DP = 1050f
private const val MEDIUM_HEIGHT_DP = 500f
