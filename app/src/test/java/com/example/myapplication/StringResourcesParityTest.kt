package com.example.myapplication

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringResourcesParityTest {

    @Test
    fun testAllLanguagesHaveCompleteStringResourceKeys() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".")
        val resDir = File(projectRoot, "src/main/res").takeIf { it.exists() }
            ?: File(projectRoot, "app/src/main/res").takeIf { it.exists() }
            ?: error("res Ordner nicht gefunden")

        val mainStringsFile = File(resDir, "values/strings.xml")
        assertTrue("Haupt-strings.xml unter ${mainStringsFile.absolutePath} muss existieren", mainStringsFile.exists())

        fun extractKeys(file: File): Set<String> {
            val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val doc = docBuilder.parse(file)
            doc.documentElement.normalize()
            val nodes = doc.getElementsByTagName("string")
            val keys = mutableSetOf<String>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i) as? Element ?: continue
                val isTranslatable = node.getAttribute("translatable") != "false"
                val name = node.getAttribute("name")
                if (isTranslatable && name.isNotBlank()) {
                    keys.add(name)
                }
            }
            return keys
        }

        val baseKeys = extractKeys(mainStringsFile)
        assertTrue("Haupt-strings.xml muss mindestens 10 Translatable Keys enthalten", baseKeys.size > 10)

        val langDirs = resDir.listFiles { dir ->
            dir.isDirectory && dir.name.startsWith("values-") && File(dir, "strings.xml").exists()
        } ?: emptyArray()

        assertTrue("Mindestens 7 Fremdsprachen-Ordner müssen existieren", langDirs.size >= 7)

        val missingReport = mutableListOf<String>()

        for (langDir in langDirs) {
            val langFile = File(langDir, "strings.xml")
            val langKeys = extractKeys(langFile)
            val missingInLang = baseKeys - langKeys
            if (missingInLang.isNotEmpty()) {
                missingReport.add(
                    "Sprachdatei '${langDir.name}/strings.xml' fehlen ${missingInLang.size} Keys:\n" +
                        missingInLang.sorted().joinToString(", ")
                )
            }
        }

        assertTrue(
            "Fehlende String-Übersetzungen in Fremdsprachen:\n" + missingReport.joinToString("\n\n"),
            missingReport.isEmpty()
        )
    }
}
