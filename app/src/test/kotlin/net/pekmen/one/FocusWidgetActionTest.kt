package net.pekmen.one

import net.pekmen.one.core.model.FocusSessionStatus
import net.pekmen.one.widget.WidgetCommand
import net.pekmen.one.widget.widgetActionMatches
import net.pekmen.one.widget.widgetProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusWidgetActionTest {
    @Test
    fun staleWidgetActionCannotControlAnotherSession() {
        assertFalse(widgetActionMatches("old", "new", FocusSessionStatus.RUNNING, WidgetCommand.PAUSE))
        assertFalse(widgetActionMatches("same", "same", FocusSessionStatus.PAUSED, WidgetCommand.PAUSE))
        assertTrue(widgetActionMatches("same", "same", FocusSessionStatus.RUNNING, WidgetCommand.PAUSE))
        assertTrue(widgetActionMatches("same", "same", FocusSessionStatus.PAUSED, WidgetCommand.RESUME))
        assertFalse(widgetActionMatches("", "new", FocusSessionStatus.RUNNING, WidgetCommand.EVENT))
        assertFalse(widgetActionMatches(null, null, null, WidgetCommand.START))
        assertTrue(widgetActionMatches("", null, null, WidgetCommand.START))
        assertFalse(widgetActionMatches("old", "new", FocusSessionStatus.RUNNING, WidgetCommand.FINISH))
        assertTrue(widgetActionMatches("same", "same", FocusSessionStatus.PAUSED, WidgetCommand.FINISH))
    }

    @Test
    fun progressIsEmptyAtZeroAndCappedAtTheGoal() {
        assertEquals(0f, widgetProgress(0, 30), 0f)
        assertEquals(0f, widgetProgress(900, 0), 0f)
        assertEquals(0.5f, widgetProgress(900, 30), 0f)
        assertEquals(1f, widgetProgress(2400, 30), 0f)
    }
}
