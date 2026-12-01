package com.tongdian.bijia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tongdian.bijia.ui.AppRoot
import com.tongdian.bijia.ui.CompareViewModel
import com.tongdian.bijia.ui.VmHolder
import com.tongdian.bijia.ui.theme.BiJiaTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BiJiaTheme {
                val vm: CompareViewModel = viewModel()
                // 让无障碍服务里的悬浮按钮能操作同一份清单
                SideEffect { VmHolder.vm = vm }
                AppRoot(vm)
            }
        }
    }
}
