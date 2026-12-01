package com.tongdian.bijia.ui

/**
 * 单 Activity 应用里，让无障碍服务那边的悬浮按钮能直接操作同一个 ViewModel。
 * ViewModel 本身是 Application 作用域的，不会泄漏 Activity。
 */
object VmHolder {
    @Volatile
    var vm: CompareViewModel? = null
}
