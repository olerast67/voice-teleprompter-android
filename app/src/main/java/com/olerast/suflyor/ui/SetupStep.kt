package com.olerast.suflyor.ui

internal enum class SetupStep { MIC, SERVICE, PACK, DONE }

internal fun setupStep(mic: Boolean, running: Boolean, model: Boolean) = when {
    !mic -> SetupStep.MIC
    !running -> SetupStep.SERVICE
    !model -> SetupStep.PACK
    else -> SetupStep.DONE
}

internal fun offerDetails(api: Int, returned: Boolean, enabled: Boolean) =
    api >= 33 && returned && !enabled
