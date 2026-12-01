package com.tongdian.bijia.data

import android.content.Context

object Prefs {
    private const val NAME = "bijia_prefs"
    private const val KEY_FLOATING = "floating_on"

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun floating(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_FLOATING, false)

    fun setFloating(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean(KEY_FLOATING, on).apply()
    }
}
