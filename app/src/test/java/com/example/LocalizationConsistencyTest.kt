package com.example

import com.example.domain.model.AppLanguage
import com.example.localization.LocaleHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationConsistencyTest {

    private val placeholderRegex = Regex("""%\d+\$[sd]""")

    private fun parseStrings(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes.getNamedItem("name").nodeValue
            map[name] = node.textContent
        }
        return map
    }

    private fun parsePlurals(file: File): Map<String, Map<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("plurals")
        val map = linkedMapOf<String, Map<String, String>>()
        for (i in 0 until nodes.length) {
            val pluralEl = nodes.item(i) as Element
            val name = pluralEl.getAttribute("name")
            val items = pluralEl.getElementsByTagName("item")
            val quantities = linkedMapOf<String, String>()
            for (j in 0 until items.length) {
                val itemEl = items.item(j) as Element
                quantities[itemEl.getAttribute("quantity")] = itemEl.textContent
            }
            map[name] = quantities
        }
        return map
    }

    private fun resolveResDir(): File {
        val direct = File("src/main/res")
        if (direct.exists()) return direct
        return File("app/src/main/res")
    }

    @Test
    fun appLanguageAndLocaleHelperSupportTelugu() {
        assertEquals(AppLanguage.TELUGU, AppLanguage.fromTag("te"))
        assertEquals(AppLanguage.TELUGU, AppLanguage.fromTag("TE"))
        assertEquals("te", LocaleHelper.localeFor(AppLanguage.TELUGU).language)
    }

    @Test
    fun teluguAndHindiMatchAllEnglishKeysAndPlaceholders() {
        val resDir = resolveResDir()
        val en = parseStrings(File(resDir, "values/strings.xml"))
        val hi = parseStrings(File(resDir, "values-hi/strings.xml"))
        val te = parseStrings(File(resDir, "values-te/strings.xml"))

        assertTrue("English strings should not be empty", en.isNotEmpty())
        assertEquals("Missing or extra keys in Hindi strings.xml", en.keys, hi.keys)
        assertEquals("Missing or extra keys in Telugu strings.xml", en.keys, te.keys)

        for ((key, enVal) in en) {
            val teVal = te.getValue(key)
            assertTrue("Telugu translation blank for key: $key", teVal.isNotBlank())

            val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.toSet()
            val tePlaceholders = placeholderRegex.findAll(teVal).map { it.value }.toSet()
            assertEquals("Format placeholder mismatch in Telugu for key: $key", enPlaceholders, tePlaceholders)

            val hiVal = hi.getValue(key)
            val hiPlaceholders = placeholderRegex.findAll(hiVal).map { it.value }.toSet()
            assertEquals("Format placeholder mismatch in Hindi for key: $key", enPlaceholders, hiPlaceholders)
        }
    }

    @Test
    fun teluguAndHindiMatchAllEnglishPluralsAndPlaceholders() {
        val resDir = resolveResDir()
        val en = parsePlurals(File(resDir, "values/strings.xml"))
        val hi = parsePlurals(File(resDir, "values-hi/strings.xml"))
        val te = parsePlurals(File(resDir, "values-te/strings.xml"))

        assertTrue("English plurals should not be empty", en.isNotEmpty())
        assertEquals("Missing or extra plural keys in Hindi strings.xml", en.keys, hi.keys)
        assertEquals("Missing or extra plural keys in Telugu strings.xml", en.keys, te.keys)

        for ((key, enQuantities) in en) {
            val hiQuantities = hi.getValue(key)
            val teQuantities = te.getValue(key)
            assertEquals("Quantity mismatch in Hindi plural: $key", enQuantities.keys, hiQuantities.keys)
            assertEquals("Quantity mismatch in Telugu plural: $key", enQuantities.keys, teQuantities.keys)

            for ((qty, enVal) in enQuantities) {
                val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.toSet()
                val hiVal = hiQuantities.getValue(qty)
                val teVal = teQuantities.getValue(qty)
                assertTrue("Hindi plural blank for $key[$qty]", hiVal.isNotBlank())
                assertTrue("Telugu plural blank for $key[$qty]", teVal.isNotBlank())
                assertEquals(
                    "Format placeholder mismatch in Hindi plural $key[$qty]",
                    enPlaceholders,
                    placeholderRegex.findAll(hiVal).map { it.value }.toSet()
                )
                assertEquals(
                    "Format placeholder mismatch in Telugu plural $key[$qty]",
                    enPlaceholders,
                    placeholderRegex.findAll(teVal).map { it.value }.toSet()
                )
            }
        }
    }
}
