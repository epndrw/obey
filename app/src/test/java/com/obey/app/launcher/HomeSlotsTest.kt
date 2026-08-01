package com.obey.app.launcher

import com.obey.app.data.apps.AppItem
import com.obey.app.data.apps.AppRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The home screen renders exactly APP_SLOT_COUNT rows and reads each app's
 * position from favouriteOrder. Everything here guards that contract; break it
 * and an app becomes a favourite that has nowhere to appear.
 */
class HomeSlotsTest {

    private fun app(label: String, order: Int) = AppItem(
        componentKey = "$label/$order",
        packageName = "com.example.${label.lowercase()}",
        className = "Main",
        userSerial = 0,
        systemLabel = label,
        customLabel = null,
        isHidden = false,
        isFavourite = true,
        favouriteOrder = order,
        launchCount = 0,
    )

    @Test
    fun `a favourite can never outnumber the slots that render it`() {
        assertEquals(APP_SLOT_COUNT, AppRepository.MAX_FAVOURITES)
    }

    @Test
    fun `always exactly six rows, even with nothing chosen`() {
        val slots = slotsFrom(emptyList())
        assertEquals(APP_SLOT_COUNT, slots.size)
        assertEquals(List(APP_SLOT_COUNT) { null }, slots)
    }

    @Test
    fun `a gap stays a gap`() {
        // Slot 0 and slot 4 taken: the app in 4 must not slide up to 1.
        val slots = slotsFrom(listOf(app("Phone", 0), app("Maps", 4)))

        assertEquals("Phone", slots[0]?.displayLabel)
        assertNull(slots[1])
        assertNull(slots[3])
        assertEquals("Maps", slots[4]?.displayLabel)
        assertNull(slots[5])
    }

    @Test
    fun `an order past the last row is dropped, not wrapped`() {
        // A stale row from an older build could carry order 7. Rendering it at
        // index 1 would silently move an app the user never touched.
        val slots = slotsFrom(listOf(app("Stale", 7), app("Phone", 1)))

        assertEquals("Phone", slots[1]?.displayLabel)
        assertEquals(1, slots.count { it != null })
    }
}
