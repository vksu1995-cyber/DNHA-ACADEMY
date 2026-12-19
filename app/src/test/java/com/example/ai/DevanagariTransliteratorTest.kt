package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DevanagariTransliteratorTest {

    @Test
    fun testTransliterationOfIndianNames() {
        // Test exact examples from user specification
        val abhishek = DevanagariTransliterator.transliterate("अभिषेक")
        assertEquals("Abhishek", abhishek)

        val vimal = DevanagariTransliterator.transliterate("विमल")
        assertEquals("Vimal", vimal)

        val rahul = DevanagariTransliterator.transliterate("राहुल")
        assertEquals("Rahul", rahul)

        val amit = DevanagariTransliterator.transliterate("अमित")
        assertEquals("Amit", amit)

        val sandeep = DevanagariTransliterator.transliterate("संदीप")
        assertEquals("Sandeep", sandeep)
        val sandeepVariants = DevanagariTransliterator.generateSearchVariants(sandeep)
        assertTrue(sandeepVariants.contains("Sandeep"))
        assertTrue(sandeepVariants.contains("Sandip"))

        val sunil = DevanagariTransliterator.transliterate("सुनील")
        val sunilVariants = DevanagariTransliterator.generateSearchVariants(sunil)
        assertTrue(sunil == "Sunil" || sunil == "Suneel")
        assertTrue(sunilVariants.contains("Sunil") || sunilVariants.contains("Suneel"))

        val rajesh = DevanagariTransliterator.transliterate("राजेश")
        assertEquals("Rajesh", rajesh)
    }

    @Test
    fun testTransliterationOfTransportNames() {
        val seaHawk = DevanagariTransliterator.transliterate("सी हॉक")
        assertEquals("Sea Hawk", seaHawk)

        val rajeev = DevanagariTransliterator.transliterate("राजीव ट्रेवल्स")
        assertEquals("Rajeev Travels", rajeev)
    }

    @Test
    fun testDevanagariDigitsNormalization() {
        val digits = DevanagariTransliterator.normalizeDevanagariDigits("५१८१")
        assertEquals("5181", digits)

        val page = DevanagariTransliterator.normalizeDevanagariDigits("पेज २५")
        assertEquals("पेज 25", page)
    }
}
