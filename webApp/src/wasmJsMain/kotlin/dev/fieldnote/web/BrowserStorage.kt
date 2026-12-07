// The parameters below are used inside the js(...) code, which detekt cannot see.
@file:Suppress("UnusedParameter")

package dev.fieldnote.web

import dev.fieldnote.ui.selffill.DraftStorage

/** Keeps the respondent's draft in `localStorage`, so a reload does not lose answers. */
internal object BrowserStorage : DraftStorage {
    override fun load(key: String): String? = localStorageGet(key)

    override fun save(key: String, value: String) = localStorageSet(key, value)

    override fun remove(key: String) = localStorageRemove(key)

    /** The address of the laptop that served this page. */
    fun origin(): String = locationOrigin()
}

private fun localStorageGet(key: String): String? = js("window.localStorage.getItem(key)")

private fun localStorageSet(key: String, value: String): Unit = js("window.localStorage.setItem(key, value)")

private fun localStorageRemove(key: String): Unit = js("window.localStorage.removeItem(key)")

private fun locationOrigin(): String = js("window.location.origin")
