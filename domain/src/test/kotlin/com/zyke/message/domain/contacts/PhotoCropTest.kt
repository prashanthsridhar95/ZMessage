package com.zyke.message.domain.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoCropTest {
    @Test fun atZoomOneTheMiddleSquareOfThePictureIsKept() {
        assertEquals(CropSquare(left = 500, top = 0, side = 1000), PhotoCrop.square(2000, 1000, frame = 300f, zoom = 1f, offsetX = 0f, offsetY = 0f))
        assertEquals(CropSquare(0, 250, 600), PhotoCrop.square(600, 1100, 300f, 1f, 0f, 0f))
    }

    @Test fun zoomingKeepsASmallerSquare_andMovingThePictureMovesTheSquareTheOtherWay() {
        // Zoom 2 on a 1000 px square under a 500 px frame: 500 px of the picture, from its middle.
        assertEquals(CropSquare(250, 250, 500), PhotoCrop.square(1000, 1000, 500f, 2f, 0f, 0f))
        // The picture moved 100 screen px right (scale 1): the square starts 100 px further left in it.
        assertEquals(CropSquare(150, 250, 500), PhotoCrop.square(1000, 1000, 500f, 2f, 100f, 0f))
    }

    @Test fun theFrameNeverShowsPastThePicture() {
        assertEquals(150f, PhotoCrop.clampOffset(400f, shown = 800f, frame = 500f))
        assertEquals(-150f, PhotoCrop.clampOffset(-400f, 800f, 500f))
        assertEquals(0f, PhotoCrop.clampOffset(50f, 500f, 500f))
        assertEquals(CropSquare(0, 0, 1000), PhotoCrop.square(1000, 1000, 500f, 1f, 9999f, 9999f))
        assertEquals(1f, PhotoCrop.clampZoom(0.2f))
        assertEquals(PhotoCrop.MAX_ZOOM, PhotoCrop.clampZoom(40f))
    }
}
