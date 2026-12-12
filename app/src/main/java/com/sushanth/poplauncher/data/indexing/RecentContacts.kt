package com.sushanth.poplauncher.data.indexing

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers when each contact was last called or messaged from PopLauncher, so contact
 * search can show recent people first. (Reading the system call log needs a permission
 * Play only grants to dialer apps, so we track our own launches instead.)
 */
object RecentContacts {
    private const val PREFS = "pop_recent_contacts"
    private const val MAX_ENTRIES = 50

    fun markContacted(context: Context, contactId: String) {
        if (contactId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            putLong(contactId, System.currentTimeMillis())
            // Keep the store small: drop the oldest entries.
            val all = prefs.all.mapNotNull { (k, v) -> (v as? Long)?.takeIf { k != contactId }?.let { k to it } }
            if (all.size >= MAX_ENTRIES) {
                all.sortedBy { it.second }.take(all.size - MAX_ENTRIES + 1).forEach { remove(it.first) }
            }
        }
    }

    /** contactId -> last contacted time (ms). */
    fun lastContacted(context: Context): Map<String, Long> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }
            .toMap()
}
