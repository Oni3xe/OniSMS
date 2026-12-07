package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.ui.PhotoSize
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSizeTest {
    private val delta = 0.01f

    @Test fun portraitDoesNotFillTheWidth() {
        val box = PhotoSize.fit(3000, 4000)
        assertEquals(PhotoSize.MAX_HEIGHT_DP, box.heightDp, delta)
        assertTrue(box.widthDp < PhotoSize.MAX_WIDTH_DP)
        assertEquals(3f / 4f, box.widthDp / box.heightDp, 0.001f)
    }

    @Test fun tallPortraitIsNarrow() {
        val box = PhotoSize.fit(1080, 2400)
        assertEquals(PhotoSize.MAX_HEIGHT_DP, box.heightDp, delta)
        assertEquals(135f, box.widthDp, delta)
    }

    @Test fun landscapeIsCappedByWidth() {
        val box = PhotoSize.fit(4000, 3000)
        assertEquals(PhotoSize.MAX_WIDTH_DP, box.widthDp, delta)
        assertEquals(180f, box.heightDp, delta)
    }

    @Test fun squareFitsTheSmallerCap() {
        val box = PhotoSize.fit(1000, 1000)
        assertEquals(PhotoSize.MAX_WIDTH_DP, box.widthDp, delta)
        assertEquals(PhotoSize.MAX_WIDTH_DP, box.heightDp, delta)
    }

    @Test fun neverExceedsEitherCap() {
        for ((w, h) in listOf(1 to 5000, 5000 to 1, 640 to 480, 480 to 640, 17 to 9)) {
            val box = PhotoSize.fit(w, h)
            assertTrue(box.widthDp <= PhotoSize.MAX_WIDTH_DP + delta)
            assertTrue(box.heightDp <= PhotoSize.MAX_HEIGHT_DP + delta)
        }
    }

    @Test fun unknownSizeFallsBackToASquare() {
        val box = PhotoSize.fit(0, 0)
        assertEquals(box.widthDp, box.heightDp, delta)
    }

    @Test fun pictureViewDrawsTheBitmapUnaltered() {
        val text = File("src/main/java/com/oni3xe/cybrsms/ui/SmsOverlays.kt").readText()
        val photo = text.substringAfter("fun MmsPhoto").substringBefore("@Composable")
        assertFalse(photo.contains("ColorFilter"))
        assertFalse(photo.contains("drawWithContent"))
        assertFalse(photo.contains("drawRect"))
    }
}
