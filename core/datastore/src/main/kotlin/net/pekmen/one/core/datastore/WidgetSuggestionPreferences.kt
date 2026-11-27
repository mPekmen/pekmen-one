package net.pekmen.one.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.map
import net.pekmen.one.core.model.AccountId

class WidgetSuggestionPreferences internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val account: AccountId?
) {
    val calendarIds = dataStore.data.map { it[CALENDAR_IDS].orEmpty() }
    val markedEvents = dataStore.data.map { it[MARKED_EVENTS].orEmpty() }

    suspend fun selectCalendar(calendarId: Long, enabled: Boolean) {
        check(account != null)
        dataStore.edit { prefs ->
            val existing = prefs[CALENDAR_IDS].orEmpty()
            val id = calendarId.toString()
            prefs[CALENDAR_IDS] = if (enabled) existing + id else existing - id
        }
    }

    suspend fun markEvent(key: String, enabled: Boolean) {
        check(account != null)
        dataStore.edit { prefs ->
            val existing = prefs[MARKED_EVENTS].orEmpty()
            prefs[MARKED_EVENTS] = if (enabled) {
                (existing + key).toList().takeLast(200).toSet()
            } else existing - key
        }
    }

    private companion object {
        val CALENDAR_IDS = stringSetPreferencesKey("widget_calendar_ids")
        val MARKED_EVENTS = stringSetPreferencesKey("widget_marked_occurrences")
    }
}
