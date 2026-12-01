package com.example.collabpro.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun AutoRefreshEffect(vararg keys: Any?, refresh: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current = rememberUpdatedState(refresh)
    val keyboardVisible = rememberUpdatedState(WindowInsets.isImeVisible)
    LaunchedEffect(owner, *keys) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                if (!keyboardVisible.value) current.value()
                delay(5_000)
            }
        }
    }
}
