package pt.mcampilho.atestar.i18n

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StringsTest {
    private fun keys(folder: String): Set<String> {
        val file = File("src/main/res/$folder/strings.xml")
        assertTrue(file.exists(), "missing ${file.absolutePath}")
        return Regex("""<string name="([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }

    @Test fun everyLanguageHasEveryEnglishKey() {
        val en = keys("values")
        assertTrue(en.isNotEmpty())
        for (lang in Languages.ALL) {
            val k = keys(lang.resFolder)
            assertEquals(emptySet(), en - k, "${lang.tag} is missing keys")
            assertEquals(emptySet(), k - en, "${lang.tag} has unknown keys")
        }
    }

    @Test fun localesConfigMatchesLanguageList() {
        val text = File("src/main/res/xml/locales_config.xml").readText()
        val tags = Regex("""android:name="([^"]+)"""").findAll(text).map { it.groupValues[1] }.toSet()
        assertEquals(Languages.ALL.map { it.tag }.toSet(), tags)
    }
}
