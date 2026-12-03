package com.sorto.app

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.scanner.CategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryClassifierTest {

    @Test
    fun `classifies standard WhatsApp media paths and Sent folder`() {
        val receivedImage = CategoryClassifier.classify(
            WhatsAppAccount.STANDARD,
            "Media/WhatsApp Images/IMG-20261110-WA0001.jpg",
        )
        assertEquals(MediaCategory.IMAGES, receivedImage.category)
        assertFalse(receivedImage.isSent)

        val sentVoice = CategoryClassifier.classify(
            WhatsAppAccount.STANDARD,
            "Media/WhatsApp Voice Notes/202645/Sent/PTT-20261110-WA0002.opus",
        )
        assertEquals(MediaCategory.VOICE_NOTES, sentVoice.category)
        assertTrue(sentVoice.isSent)

        val statusClip = CategoryClassifier.classify(
            WhatsAppAccount.STANDARD,
            "Media/.Statuses/status_clip.mp4",
        )
        assertEquals(MediaCategory.STATUSES, statusClip.category)
        assertFalse(statusClip.isSent)
    }

    @Test
    fun `classifies business WhatsApp folders and extension fallbacks`() {
        val doc = CategoryClassifier.classify(
            WhatsAppAccount.BUSINESS,
            "Media\\WhatsApp Business Documents\\Sent\\invoice.pdf",
        )
        assertEquals(WhatsAppAccount.BUSINESS, doc.account)
        assertEquals(MediaCategory.DOCUMENTS, doc.category)
        assertTrue(doc.isSent)

        val gif = CategoryClassifier.classify(
            WhatsAppAccount.BUSINESS,
            "Media/WhatsApp Business Animated Gifs/loop.mp4",
        )
        assertEquals(MediaCategory.ANIMATED_GIFS, gif.category)

        val fallbackOpus = CategoryClassifier.classify(
            WhatsAppAccount.STANDARD,
            "CustomDrop/clip.opus",
        )
        assertEquals(MediaCategory.VOICE_NOTES, fallbackOpus.category)
    }

    @Test
    fun `skips database backup cache nomedia and pending files`() {
        assertTrue(CategoryClassifier.shouldSkipDirectory("Databases"))
        assertTrue(CategoryClassifier.shouldSkipDirectory("Backups"))
        assertTrue(CategoryClassifier.shouldSkipDirectory(".Thumbs"))
        assertTrue(CategoryClassifier.shouldSkipDirectory("Sorto"))
        assertTrue(CategoryClassifier.shouldSkipDirectory(".trash"))
        assertFalse(CategoryClassifier.shouldSkipDirectory("WhatsApp Images"))

        assertTrue(CategoryClassifier.shouldSkipFile(".nomedia"))
        assertTrue(CategoryClassifier.shouldSkipFile("Thumbs.db"))
        assertTrue(CategoryClassifier.shouldSkipFile(".pending-1700000000-photo.jpg"))
        assertTrue(CategoryClassifier.shouldSkipFile("upload.tmp"))
        assertFalse(CategoryClassifier.shouldSkipFile("IMG-20261110-WA0001.jpg"))
    }

    @Test
    fun `handles trailing slashes nested precedence and extensionless files`() {
        val statusSent = CategoryClassifier.classify(
            WhatsAppAccount.STANDARD,
            "Media/WhatsApp Images/Sent/.Statuses/",
        )
        assertEquals(MediaCategory.STATUSES, statusSent.category)
        assertTrue(statusSent.isSent)

        val noExt = CategoryClassifier.classify(WhatsAppAccount.STANDARD, "Misc/README")
        assertEquals(MediaCategory.OTHER, noExt.category)
        assertFalse(noExt.isSent)
    }
}
