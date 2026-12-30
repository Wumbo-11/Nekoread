package eu.kanade.tachiyomi.source.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Verifies ABI compatibility with keiyoushi/extensions-source (tachiyomix 1.7) AppSupport checks.
 *
 * Keiyoushi's `AppSupport` reflects on `SManga::class.java.getMethod("getRating")`; if that method
 * exists, it calls `SManga.setRating(SManga.Rating)` at runtime. Having a Float `rating` caused
 * `NoSuchMethodError` on every updated Keiyoushi extension.
 */
class KeiyoushiAbiCompatTest {

    @Test
    fun smangaRatingMatchesTachiyomix17Signature() {
        val getter = SManga::class.java.getMethod("getRating")
        assertEquals(SManga.Rating::class.java, getter.returnType)

        val setter = SManga::class.java.getMethod("setRating", SManga.Rating::class.java)
        assertEquals(Void.TYPE, setter.returnType)
    }

    @Test
    fun smangaRatingCopyAndDefaults() {
        val manga = SManga.create()
        assertNull(manga.rating)

        val rating = SManga.Rating(score = 88, votes = 1234)
        manga.rating = rating
        val copied = manga.copy()
        assertEquals(88, copied.rating?.score)
        assertEquals(1234, copied.rating?.votes)
    }

    @Test
    fun smangaHasDroppedAndUpcomingConstants() {
        assertEquals(7, SManga::class.java.getField("DROPPED").getInt(null))
        assertEquals(8, SManga::class.java.getField("UPCOMING").getInt(null))
    }
}
