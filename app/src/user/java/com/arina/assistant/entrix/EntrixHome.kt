package com.arina.assistant.entrix

import androidx.compose.runtime.Composable
import com.arina.assistant.ui.ArinaEngine

/** Entrix screen exists only in the Entrix edition; the other editions never call this. */
@Composable
fun EntrixHome(vm: ArinaEngine, onMicClick: () -> Unit, onPower: () -> Unit, classic: @Composable () -> Unit, settings: @Composable () -> Unit) {
    classic()
}
