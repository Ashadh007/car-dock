package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DestinationParserTest {

    @Test
    fun verifiedSharedPlacePayload() {
        val raw = "www.google.com/maps?q=Amwaj+Mall,+Prince+Faisal+Bin+Fahd+Road," +
            "+Al+Dawhah+Al+Janubiyah,+Dhahran+34455" +
            "&ftid=0x3e49e63a9ea7f131:0xb0b4b39ea822c2ca&entry=gps&shh=CAE&"

        assertEquals(
            "Amwaj Mall, Prince Faisal Bin Fahd Road, Al Dawhah Al Janubiyah, Dhahran 34455",
            DestinationParser.parse(raw)
        )
    }

    @Test
    fun markdownWrappedPayloadUsesTheSamePath() {
        val raw = "[www.google.com/maps?q=Amwaj+Mall&entry=gps]" +
            "(https://www.google.com/maps?q=Amwaj+Mall&entry=gps)"

        assertEquals("Amwaj Mall", DestinationParser.parse(raw))
    }

    @Test
    fun percentEncodedQueryIsDecoded() {
        assertEquals(
            "Café Bateel, Al Khobar",
            DestinationParser.parse("https://www.google.com/maps?q=Caf%C3%A9+Bateel%2C+Al+Khobar")
        )
    }

    @Test
    fun droppedPinUrlFallsBackToAtCoordinates() {
        assertEquals(
            "26.2794,50.2083",
            DestinationParser.parse("https://www.google.com/maps/@26.2794,50.2083,15z")
        )
    }

    @Test
    fun placeUrlWithoutQueryFallsBackToAtCoordinates() {
        assertEquals(
            "26.3927,49.9777",
            DestinationParser.parse("https://www.google.com/maps/place/Amwaj+Mall/@26.3927,49.9777,17z/data=!3m1")
        )
    }

    @Test
    fun negativeCoordinatesAreParsed() {
        assertEquals(
            "-33.8688,-151.2093",
            DestinationParser.parse("https://maps.google.com/maps/@-33.8688,-151.2093,12z")
        )
    }

    @Test
    fun emptyQueryParameterFallsThrough() {
        assertEquals(
            "26.2794,50.2083",
            DestinationParser.parse("https://www.google.com/maps?q=&entry=gps#@26.2794,50.2083,15z")
        )
    }

    @Test
    fun rawCoordinatesPassThrough() {
        assertEquals("26.2794,50.2083", DestinationParser.parse("26.2794,50.2083"))
    }

    @Test
    fun plainTextPassesThroughTrimmed() {
        assertEquals("Amwaj Mall Dhahran", DestinationParser.parse("  Amwaj Mall Dhahran  "))
    }

    @Test
    fun blankAndTriggeredReturnNull() {
        assertNull(DestinationParser.parse(null))
        assertNull(DestinationParser.parse(""))
        assertNull(DestinationParser.parse("   "))
        assertNull(DestinationParser.parse("triggered"))
        assertNull(DestinationParser.parse("Triggered"))
        assertNull(DestinationParser.parse("  TRIGGERED "))
    }
}
