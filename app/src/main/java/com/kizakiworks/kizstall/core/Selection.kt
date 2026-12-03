package com.kizakiworks.kizstall.core

/**
 * Bulk selection over the rows currently on screen. Rows hidden by a search keep whatever
 * they had. [excluded] is never picked up in bulk, only by tapping it.
 */
object Selection {

    fun all(selected: Set<String>, visible: Set<String>, excluded: String): Set<String> =
        selected + (visible - excluded)

    fun invert(selected: Set<String>, visible: Set<String>, excluded: String): Set<String> =
        (selected - visible) + (visible - selected - excluded)
}
