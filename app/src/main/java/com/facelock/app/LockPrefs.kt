package com.facelock.app

import android.content.Context

object LockPrefs {
    private const val PREFS = "lock_prefs"
    private const val KEY_LOCKED = "locked_apps"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getLocked(context: Context): MutableSet<String> =
        prefs(context).getStringSet(KEY_LOCKED, emptySet())?.toMutableSet() ?: mutableSetOf()

    fun setLocked(context: Context, packageName: String, locked: Boolean) {
        val set = getLocked(context)
        if (locked) set.add(packageName) else set.remove(packageName)
        prefs(context).edit().putStringSet(KEY_LOCKED, set).apply()
    }

    fun isLocked(context: Context, packageName: String): Boolean =
        getLocked(context).contains(packageName)
}
