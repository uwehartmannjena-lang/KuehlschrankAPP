package com.example.myapplication.ui.help

import androidx.compose.ui.geometry.Rect
import com.example.myapplication.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class AppHelpManagerTest {
    private val resourceDirectory = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private val idNames = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    private fun strings(language: String): Map<String, String> {
        val folder = if (language == "de") "values" else "values-$language"
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(resourceDirectory, "$folder/strings.xml"))
        val entries = document.getElementsByTagName("string")
        return (0 until entries.length).associate { index ->
            val element = entries.item(index) as org.w3c.dom.Element
            element.getAttribute("name") to element.textContent.replace("\\'", "'").replace("\\\"", "\"")
        }
    }

    private fun resolver(language: String): (Int) -> String {
        val values = strings(language)
        return { id -> requireNotNull(values[idNames[id]]) { "Fehlende Ressource $id in $language" } }
    }

    @Test fun bildkapitelSchritteUndLegendeSindDurchsuchbar() {
        val resolve = resolver("de")
        AppHelpManager.topics.filter { it.guideImageRes != null }.forEach { topic ->
            topic.stepResIds.firstOrNull()?.let {
                assertTrue(AppHelpManager.searchHelp(resolve(it), resolveString = resolve).any { result -> result.id == topic.id })
            }
        }
        assertTrue(AppHelpManager.searchHelp(resolve(R.string.manual_ch_mhd_gray), resolveString = resolve)
            .any { it.id == "mhd_freshness" })
    }

    @Test fun sucheNutztAktuelleSpracheUndFaqs() {
        for (language in listOf("de", "en", "es", "pt", "fr", "it", "nl", "pl", "tr")) {
            val resolve = resolver(language)
            val question = resolve(R.string.help_email_receipt_setup_faq_1_question)
            assertTrue("FAQ-Suche in $language", AppHelpManager.searchHelp(question, resolveString = resolve)
                .any { it.id == "email_receipt_setup" })
            val step = resolve(R.string.help_wifi_family_sync_step_2)
            assertTrue("Schrittsuche in $language", AppHelpManager.searchHelp(step, resolveString = resolve)
                .any { it.id == "wifi_family_sync" })
        }
    }

    @Test fun sucheBeachtetKategorieLeertextUndUmlaute() {
        val resolve = resolver("de")
        assertEquals(AppHelpManager.topics.size, AppHelpManager.searchHelp("  ", resolveString = resolve).size)
        val selected = AppHelpManager.searchHelp("", "Scannen & OCR", resolve)
        assertTrue(selected.isNotEmpty())
        assertTrue(selected.all { it.category == "Scannen & OCR" })
        assertTrue(AppHelpManager.searchHelp("UnbekannterBegriff12345", resolveString = resolve).isEmpty())
        assertTrue(AppHelpManager.searchHelp("Kuhlschrank", resolveString = resolve).isNotEmpty())
        assertTrue(AppHelpManager.searchHelp("Artikel7", resolveString = resolve).any { it.id == "article7_correction" })
    }

    @Test fun alteKapitelIdsFuehrenZumZusammengefuehrtenKapitel() {
        assertEquals(17, AppHelpManager.topics.size)
        assertEquals(17, AppHelpManager.topics.map { it.id }.toSet().size)
        assertEquals("receipt_scan", AppHelpManager.topicForId("guide_receipt_scan")?.id)
        assertEquals("barcode_scan", AppHelpManager.topicForId("guide_barcode_mhd_scan")?.id)
        assertEquals("mhd_freshness", AppHelpManager.topicForId("guide_mhd_traffic_light")?.id)
        assertEquals("inventory_management", AppHelpManager.topicForId("guide_locations_minstock")?.id)
        assertEquals("article7_correction", AppHelpManager.topicForId("guide_receipt_preview_learn")?.id)
    }

    @Test fun alleHilferessourcenSindInNeunSprachenVorhanden() {
        val used = buildSet {
            AppHelpManager.topics.forEach { topic ->
                add(requireNotNull(topic.titleRes)); add(requireNotNull(topic.summaryRes))
                assertTrue(topic.stepResIds.isNotEmpty())
                addAll(topic.stepResIds)
                addAll(topic.legendItems.map { it.second })
                topic.faqs.forEach { add(requireNotNull(it.questionRes)); add(requireNotNull(it.answerRes)) }
            }
            AppHelpManager.onboardingSteps.forEach { add(requireNotNull(it.titleRes)); add(requireNotNull(it.descriptionRes)) }
            add(R.string.onboarding_btn_finish)
            AppHelpManager.connectionCapabilities.forEach { add(it.labelRes); add(AppHelpManager.connectionLabel(it.connection)) }
        }
        for (language in listOf("de", "en", "es", "pt", "fr", "it", "nl", "pl", "tr")) {
            val resolve = resolver(language)
            used.forEach { id ->
                val text = resolve(id)
                assertTrue("Leerer Text in $language", text.isNotBlank())
                assertFalse(text.contains("ZXQ")); assertFalse(text.contains("ZZKEEP"))
            }
        }
    }

    @Test fun verbindungsuebersichtTrenntLokalUndInternet() {
        val matrix = AppHelpManager.connectionCapabilities
        assertEquals(4, matrix.count { it.connection == HelpConnection.OFFLINE })
        assertEquals(4, matrix.count { it.connection == HelpConnection.INTERNET })
        assertEquals(1, matrix.count { it.connection == HelpConnection.LOCAL_NETWORK })
        assertEquals(5, AppHelpManager.onboardingSteps.size)
        assertEquals("scan_btn", AppHelpManager.onboardingSteps.first { it.id == "scan" }.targetKey)
        assertTrue(AppHelpManager.onboardingSteps.any { it.guideImageRes != null })
    }

    @Test fun spotlightPositionIstRelativZurBildschirmhoehe() {
        val target = Rect(10f, 100f, 50f, 140f)
        assertEquals(OnboardingCardPlacement.BELOW_TARGET, onboardingCardPlacement(target, 300f))
        assertEquals(OnboardingCardPlacement.ABOVE_TARGET, onboardingCardPlacement(target, 180f))
        assertEquals(OnboardingCardPlacement.BELOW_TARGET, onboardingCardPlacement(Rect(30f, 300f, 150f, 420f), 900f))
        assertEquals(OnboardingCardPlacement.CENTER, onboardingCardPlacement(null, 300f))
        assertEquals(OnboardingCardPlacement.CENTER, onboardingCardPlacement(Rect(10f, 400f, 20f, 500f), 300f))
    }
}
