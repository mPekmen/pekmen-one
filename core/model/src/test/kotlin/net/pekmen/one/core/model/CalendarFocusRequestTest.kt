package net.pekmen.one.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarFocusRequestTest {
    @Test
    fun preservesTimedDurationAndDistinguishesRecurringOccurrences() {
        val event = ExternalCalendarItem(2L, "Reading", 5_000L, 680_000L, allDay = false)
        val first = requireNotNull(CalendarFocusRequest.fromEvent(event))
        val later = event.copy(beginWallMs = 86_405_000L, endWallMs = 87_080_000L)
        val second = requireNotNull(CalendarFocusRequest.fromEvent(later))
        assertEquals(675L, first.plannedSeconds)
        assertEquals(first.occurrence.eventId, second.occurrence.eventId)
        assertNotEquals(first.occurrence, second.occurrence)
        assertNull(CalendarFocusRequest.fromEvent(event.copy(allDay = true)))
        assertEquals(1_500L, CalendarFocusRequest.fromEvent(event.copy(allDay = true), 25)?.plannedSeconds)
    }
}
