package com.tongdian.bijia.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun AppRoot(vm: CompareViewModel) {
    val snackbarHost = remember { SnackbarHostState() }

    // 悬浮按钮可能在 App 处于后台时改写清单，回到前台就同步一次
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshFromDraft()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vm.toast) {
        val msg = vm.toast
        if (msg != null) {
            snackbarHost.showSnackbar(msg)
            vm.consumeToast()
        }
    }

    BackHandler(enabled = vm.route != Route.HOME) { vm.back() }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHost) }) { inner ->
            Box(modifier = Modifier.fillMaxSize().padding(inner)) {
                when (vm.route) {
                    Route.HOME -> HomeScreen(vm)
                    Route.EDIT -> EditScreen(vm)
                    Route.RESULT -> ResultScreen(vm)
                    Route.HISTORY -> HistoryScreen(vm)
                    Route.SETTINGS -> SettingsScreen(vm)
                }
                if (vm.busy) BusyOverlay()
            }
        }
    }
}
