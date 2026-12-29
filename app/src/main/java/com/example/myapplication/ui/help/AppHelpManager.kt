package com.example.myapplication.ui.help

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.myapplication.R
import java.text.Normalizer
import java.util.Locale

data class FAQItem(
    val question: String = "",
    val answer: String = "",
    @StringRes val questionRes: Int? = null,
    @StringRes val answerRes: Int? = null
)

data class HelpTopic(
    val id: String,
    val title: String = "",
    val category: String,
    val summary: String = "",
    val detailedSteps: List<String> = emptyList(),
    val faqs: List<FAQItem> = emptyList(),
    val icon: ImageVector,
    val accentColor: Color,
    val targetKey: String? = null,
    @DrawableRes val guideImageRes: Int? = null,
    @StringRes val titleRes: Int? = null,
    @StringRes val summaryRes: Int? = null,
    val stepResIds: List<Int> = emptyList(),
    val legendItems: List<Pair<Color, Int>> = emptyList(),
    @DrawableRes val anchorIconRes: Int? = null,
    val searchKeywords: List<String> = emptyList()
)

data class OnboardingStep(
    val id: String,
    val title: String = "",
    val description: String = "",
    val targetKey: String? = null,
    val icon: ImageVector = Icons.Default.Info,
    @StringRes val titleRes: Int? = null,
    @StringRes val descriptionRes: Int? = null,
    @DrawableRes val guideImageRes: Int? = null,
    @DrawableRes val anchorIconRes: Int? = null
)

enum class HelpConnection { OFFLINE, INTERNET, LOCAL_NETWORK }
data class HelpCapability(@StringRes val labelRes: Int, val connection: HelpConnection)

object AppHelpManager {
    val categories = listOf("Alle", "Scannen & OCR", "Vorrat & Frische", "Sparen & Rezepte", "Statistik & Smarthome", "Einstellungen & Sicherheit")

    val topics: List<HelpTopic> = listOf(
        HelpTopic(
            id = "receipt_scan",
            category = "Scannen & OCR",
            icon = Icons.Default.ReceiptLong,
            accentColor = Color(0xFF1E88E5),
            titleRes = R.string.manual_ch_receipt_scan_title,
            summaryRes = R.string.manual_ch_receipt_scan_summary,
            targetKey = "scan_btn",
            guideImageRes = R.drawable.guide_receipt_scan_tips,
            stepResIds = listOf(R.string.manual_ch_receipt_scan_step_1, R.string.manual_ch_receipt_scan_step_2, R.string.manual_ch_receipt_scan_step_3, R.string.manual_ch_receipt_scan_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_receipt_scan_faq_1_question, answerRes = R.string.help_receipt_scan_faq_1_answer), FAQItem(questionRes = R.string.help_receipt_scan_faq_2_question, answerRes = R.string.help_receipt_scan_faq_2_answer), FAQItem(questionRes = R.string.help_receipt_scan_faq_3_question, answerRes = R.string.help_receipt_scan_faq_3_answer))
        ),
        HelpTopic(
            id = "barcode_scan",
            category = "Scannen & OCR",
            icon = Icons.Default.QrCodeScanner,
            accentColor = Color(0xFF00897B),
            titleRes = R.string.manual_ch_barcode_mhd_title,
            summaryRes = R.string.manual_ch_barcode_mhd_summary,
            targetKey = "scan_btn",
            guideImageRes = R.drawable.guide_barcode_mhd_scan,
            stepResIds = listOf(R.string.manual_ch_barcode_mhd_step_1, R.string.manual_ch_barcode_mhd_step_2, R.string.manual_ch_barcode_mhd_step_3, R.string.manual_ch_barcode_mhd_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_barcode_scan_faq_1_question, answerRes = R.string.help_barcode_scan_faq_1_answer), FAQItem(questionRes = R.string.help_barcode_scan_faq_2_question, answerRes = R.string.help_barcode_scan_faq_2_answer), FAQItem(questionRes = R.string.help_barcode_scan_faq_3_question, answerRes = R.string.help_barcode_scan_faq_3_answer))
        ),
        HelpTopic(
            id = "article7_correction",
            category = "Scannen & OCR",
            icon = Icons.Default.FactCheck,
            accentColor = Color(0xFF00897B),
            titleRes = R.string.help_article7_correction_title,
            summaryRes = R.string.help_article7_correction_summary,
            targetKey = "preview_help",
            guideImageRes = R.drawable.guide_receipt_preview_learn,
            stepResIds = listOf(R.string.help_article7_correction_step_1, R.string.help_article7_correction_step_2, R.string.help_article7_correction_step_3, R.string.help_article7_correction_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_article7_correction_faq_1_question, answerRes = R.string.help_article7_correction_faq_1_answer), FAQItem(questionRes = R.string.help_article7_correction_faq_2_question, answerRes = R.string.help_article7_correction_faq_2_answer)),
            searchKeywords = listOf("Artikel7", "Artikel 7")
        ),
        HelpTopic(
            id = "mhd_freshness",
            category = "Vorrat & Frische",
            icon = Icons.Default.Traffic,
            accentColor = Color(0xFF43A047),
            titleRes = R.string.manual_ch_mhd_title,
            summaryRes = R.string.manual_ch_mhd_summary,
            targetKey = "storage_tiles",
            guideImageRes = R.drawable.guide_mhd_traffic_light,
            stepResIds = listOf(R.string.help_mhd_freshness_step_1, R.string.help_mhd_freshness_step_2, R.string.help_mhd_freshness_step_3, R.string.help_mhd_freshness_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_mhd_freshness_faq_1_question, answerRes = R.string.help_mhd_freshness_faq_1_answer), FAQItem(questionRes = R.string.help_mhd_freshness_faq_2_question, answerRes = R.string.help_mhd_freshness_faq_2_answer)),
            legendItems = listOf(Color(0xFF2E7D32) to R.string.manual_ch_mhd_green, Color(0xFFF9A825) to R.string.manual_ch_mhd_yellow, Color(0xFFD32F2F) to R.string.manual_ch_mhd_red, Color(0xFF757575) to R.string.manual_ch_mhd_gray)
        ),
        HelpTopic(
            id = "inventory_management",
            category = "Vorrat & Frische",
            icon = Icons.Default.Kitchen,
            accentColor = Color(0xFFFB8C00),
            titleRes = R.string.manual_ch_locations_title,
            summaryRes = R.string.manual_ch_locations_summary,
            targetKey = "storage_tiles",
            guideImageRes = R.drawable.guide_locations_minstock,
            stepResIds = listOf(R.string.manual_ch_locations_step_1, R.string.manual_ch_locations_step_2, R.string.manual_ch_locations_step_3, R.string.manual_ch_locations_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_inventory_management_faq_1_question, answerRes = R.string.help_inventory_management_faq_1_answer), FAQItem(questionRes = R.string.help_inventory_management_faq_2_question, answerRes = R.string.help_inventory_management_faq_2_answer))
        ),
        HelpTopic(
            id = "guide_smart_features",
            category = "Sparen & Rezepte",
            icon = Icons.Default.AutoAwesome,
            accentColor = Color(0xFF8E24AA),
            titleRes = R.string.manual_ch_smart_title,
            summaryRes = R.string.manual_ch_smart_summary,
            targetKey = "plan_tab",
            guideImageRes = R.drawable.guide_smart_features,
            stepResIds = listOf(R.string.manual_ch_smart_step_1, R.string.manual_ch_smart_step_2, R.string.manual_ch_smart_step_3, R.string.manual_ch_smart_step_4)
        ),
        HelpTopic(
            id = "email_receipt_setup",
            category = "Scannen & OCR",
            icon = Icons.Default.Email,
            accentColor = Color(0xFF00796B),
            titleRes = R.string.help_email_receipt_setup_title,
            summaryRes = R.string.help_email_receipt_setup_summary,
            targetKey = "email_setup",
            guideImageRes = R.drawable.guide_gmail_app_password,
            stepResIds = listOf(R.string.help_email_receipt_setup_step_1, R.string.help_email_receipt_setup_step_2, R.string.help_email_receipt_setup_step_3, R.string.help_email_receipt_setup_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_email_receipt_setup_faq_1_question, answerRes = R.string.help_email_receipt_setup_faq_1_answer), FAQItem(questionRes = R.string.help_email_receipt_setup_faq_2_question, answerRes = R.string.help_email_receipt_setup_faq_2_answer), FAQItem(questionRes = R.string.help_email_receipt_setup_faq_3_question, answerRes = R.string.help_email_receipt_setup_faq_3_answer))
        ),
        HelpTopic(
            id = "offers_radar",
            category = "Sparen & Rezepte",
            icon = Icons.Default.LocalOffer,
            accentColor = Color(0xFFD81B60),
            titleRes = R.string.help_offers_radar_title,
            summaryRes = R.string.help_offers_radar_summary,
            targetKey = "watchlist_btn",
            guideImageRes = R.drawable.guide_deals_flyers,
            anchorIconRes = R.drawable.ic_3d_bio_market,
            stepResIds = listOf(R.string.help_offers_radar_step_1, R.string.help_offers_radar_step_2, R.string.help_offers_radar_step_3, R.string.help_offers_radar_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_offers_radar_faq_1_question, answerRes = R.string.help_offers_radar_faq_1_answer), FAQItem(questionRes = R.string.help_offers_radar_faq_2_question, answerRes = R.string.help_offers_radar_faq_2_answer))
        ),
        HelpTopic(
            id = "shopping_list",
            category = "Sparen & Rezepte",
            icon = Icons.Default.ShoppingCart,
            accentColor = Color(0xFFF57C00),
            titleRes = R.string.help_shopping_list_title,
            summaryRes = R.string.help_shopping_list_summary,
            targetKey = "shopping_tab",
            guideImageRes = R.drawable.guide_shopping_budget,
            anchorIconRes = R.drawable.ic_3d_shopping_planner,
            stepResIds = listOf(R.string.help_shopping_list_step_1, R.string.help_shopping_list_step_2, R.string.help_shopping_list_step_3, R.string.help_shopping_list_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_shopping_list_faq_1_question, answerRes = R.string.help_shopping_list_faq_1_answer), FAQItem(questionRes = R.string.help_shopping_list_faq_2_question, answerRes = R.string.help_shopping_list_faq_2_answer))
        ),
        HelpTopic(
            id = "meal_planner",
            category = "Sparen & Rezepte",
            icon = Icons.Default.Restaurant,
            accentColor = Color(0xFFE53935),
            titleRes = R.string.help_meal_planner_title,
            summaryRes = R.string.help_meal_planner_summary,
            targetKey = "plan_tab",
            guideImageRes = R.drawable.guide_mhd_recipes,
            anchorIconRes = R.drawable.ic_3d_recipe,
            stepResIds = listOf(R.string.help_meal_planner_step_1, R.string.help_meal_planner_step_2, R.string.help_meal_planner_step_3, R.string.help_meal_planner_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_meal_planner_faq_1_question, answerRes = R.string.help_meal_planner_faq_1_answer), FAQItem(questionRes = R.string.help_meal_planner_faq_2_question, answerRes = R.string.help_meal_planner_faq_2_answer))
        ),
        HelpTopic(
            id = "statistics_sustainability",
            category = "Statistik & Smarthome",
            icon = Icons.Default.BarChart,
            accentColor = Color(0xFF3949AB),
            titleRes = R.string.help_statistics_sustainability_title,
            summaryRes = R.string.help_statistics_sustainability_summary,
            targetKey = "stats_tab",
            guideImageRes = R.drawable.guide_stats_sustainability,
            anchorIconRes = R.drawable.ic_3d_graphite,
            stepResIds = listOf(R.string.help_statistics_sustainability_step_1, R.string.help_statistics_sustainability_step_2, R.string.help_statistics_sustainability_step_3, R.string.help_statistics_sustainability_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_statistics_sustainability_faq_1_question, answerRes = R.string.help_statistics_sustainability_faq_1_answer), FAQItem(questionRes = R.string.help_statistics_sustainability_faq_2_question, answerRes = R.string.help_statistics_sustainability_faq_2_answer))
        ),
        HelpTopic(
            id = "bluetooth_scale",
            category = "Statistik & Smarthome",
            icon = Icons.Default.Sensors,
            accentColor = Color(0xFF5E35B1),
            titleRes = R.string.help_bluetooth_scale_title,
            summaryRes = R.string.help_bluetooth_scale_summary,
            targetKey = "scale_btn",
            guideImageRes = R.drawable.guide_bluetooth_scale,
            anchorIconRes = R.drawable.ic_3d_household,
            stepResIds = listOf(R.string.help_bluetooth_scale_step_1, R.string.help_bluetooth_scale_step_2, R.string.help_bluetooth_scale_step_3, R.string.help_bluetooth_scale_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_bluetooth_scale_faq_1_question, answerRes = R.string.help_bluetooth_scale_faq_1_answer), FAQItem(questionRes = R.string.help_bluetooth_scale_faq_2_question, answerRes = R.string.help_bluetooth_scale_faq_2_answer))
        ),
        HelpTopic(
            id = "units_management",
            category = "Einstellungen & Sicherheit",
            icon = Icons.Default.Inventory,
            accentColor = Color(0xFF2E7D32),
            titleRes = R.string.help_units_management_title,
            summaryRes = R.string.help_units_management_summary,
            targetKey = "units_card",
            guideImageRes = R.drawable.guide_packaging_units,
            anchorIconRes = R.drawable.ic_3d_pantry,
            stepResIds = listOf(R.string.help_units_management_step_1, R.string.help_units_management_step_2, R.string.help_units_management_step_3, R.string.help_units_management_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_units_management_faq_1_question, answerRes = R.string.help_units_management_faq_1_answer), FAQItem(questionRes = R.string.help_units_management_faq_2_question, answerRes = R.string.help_units_management_faq_2_answer))
        ),
        HelpTopic(
            id = "privacy_offline_security",
            category = "Einstellungen & Sicherheit",
            icon = Icons.Default.Security,
            accentColor = Color(0xFFC2185B),
            titleRes = R.string.help_privacy_offline_security_title,
            summaryRes = R.string.help_privacy_offline_security_summary,
            targetKey = "security_card",
            guideImageRes = R.drawable.guide_offline_privacy_backup,
            anchorIconRes = R.drawable.ic_3d_warning,
            stepResIds = listOf(R.string.help_privacy_offline_security_step_1, R.string.help_privacy_offline_security_step_2, R.string.help_privacy_offline_security_step_3, R.string.help_privacy_offline_security_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_privacy_offline_security_faq_1_question, answerRes = R.string.help_privacy_offline_security_faq_1_answer), FAQItem(questionRes = R.string.help_privacy_offline_security_faq_2_question, answerRes = R.string.help_privacy_offline_security_faq_2_answer))
        ),
        HelpTopic(
            id = "gestures_and_design",
            category = "Einstellungen & Sicherheit",
            icon = Icons.Default.Swipe,
            accentColor = Color(0xFF7B1FA2),
            titleRes = R.string.help_gestures_and_design_title,
            summaryRes = R.string.help_gestures_and_design_summary,
            targetKey = "item_card",
            guideImageRes = R.drawable.guide_swipes_display,
            anchorIconRes = R.drawable.ic_3d_freshness_timer,
            stepResIds = listOf(R.string.help_gestures_and_design_step_1, R.string.help_gestures_and_design_step_2, R.string.help_gestures_and_design_step_3, R.string.help_gestures_and_design_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_gestures_and_design_faq_1_question, answerRes = R.string.help_gestures_and_design_faq_1_answer), FAQItem(questionRes = R.string.help_gestures_and_design_faq_2_question, answerRes = R.string.help_gestures_and_design_faq_2_answer))
        ),
        HelpTopic(
            id = "pdf_folder_import",
            category = "Scannen & OCR",
            icon = Icons.Default.FolderOpen,
            accentColor = Color(0xFF1565C0),
            titleRes = R.string.help_pdf_folder_import_title,
            summaryRes = R.string.help_pdf_folder_import_summary,
            targetKey = "scan_btn",
            guideImageRes = R.drawable.guide_pdf_folder_watch,
            anchorIconRes = R.drawable.ic_3d_sync,
            stepResIds = listOf(R.string.help_pdf_folder_import_step_1, R.string.help_pdf_folder_import_step_2, R.string.help_pdf_folder_import_step_3, R.string.help_pdf_folder_import_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_pdf_folder_import_faq_1_question, answerRes = R.string.help_pdf_folder_import_faq_1_answer), FAQItem(questionRes = R.string.help_pdf_folder_import_faq_2_question, answerRes = R.string.help_pdf_folder_import_faq_2_answer))
        ),
        HelpTopic(
            id = "wifi_family_sync",
            category = "Einstellungen & Sicherheit",
            icon = Icons.Default.Sync,
            accentColor = Color(0xFF00695C),
            titleRes = R.string.help_wifi_family_sync_title,
            summaryRes = R.string.help_wifi_family_sync_summary,
            targetKey = "settings_btn",
            guideImageRes = R.drawable.guide_wlan_family_sync,
            anchorIconRes = R.drawable.ic_3d_sync,
            stepResIds = listOf(R.string.help_wifi_family_sync_step_1, R.string.help_wifi_family_sync_step_2, R.string.help_wifi_family_sync_step_3, R.string.help_wifi_family_sync_step_4),
            faqs = listOf(FAQItem(questionRes = R.string.help_wifi_family_sync_faq_1_question, answerRes = R.string.help_wifi_family_sync_faq_1_answer), FAQItem(questionRes = R.string.help_wifi_family_sync_faq_2_question, answerRes = R.string.help_wifi_family_sync_faq_2_answer))
        )
    )

    private val aliases = mapOf(
        "guide_receipt_scan" to "receipt_scan",
        "guide_barcode_mhd_scan" to "barcode_scan",
        "guide_mhd_traffic_light" to "mhd_freshness",
        "guide_locations_minstock" to "inventory_management",
        "guide_receipt_preview_learn" to "article7_correction"
    )

    fun topicForId(id: String): HelpTopic? = topics.firstOrNull { it.id == (aliases[id] ?: id) }

    val onboardingSteps = listOf(
        OnboardingStep("welcome", icon = Icons.Default.Sensors, titleRes = R.string.onboarding_title_welcome,
            descriptionRes = R.string.onboarding_desc_welcome, guideImageRes = R.drawable.guide_locations_minstock,
            anchorIconRes = R.drawable.ic_fridge),
        OnboardingStep("scan", targetKey = "scan_btn", icon = Icons.Default.ReceiptLong,
            titleRes = R.string.onboarding_title_scan, descriptionRes = R.string.onboarding_desc_scan,
            guideImageRes = R.drawable.guide_receipt_scan_tips, anchorIconRes = R.drawable.ic_3d_barcode),
        OnboardingStep("deals", targetKey = "watchlist_btn", icon = Icons.Default.LocalOffer,
            titleRes = R.string.onboarding_title_offers, descriptionRes = R.string.onboarding_desc_offers,
            guideImageRes = R.drawable.guide_smart_features, anchorIconRes = R.drawable.ic_3d_bio_market),
        OnboardingStep("fridge", targetKey = "storage_tiles", icon = Icons.Default.Kitchen,
            titleRes = R.string.onboarding_title_fridge, descriptionRes = R.string.onboarding_desc_fridge,
            guideImageRes = R.drawable.guide_mhd_traffic_light, anchorIconRes = R.drawable.ic_3d_freshness_timer),
        OnboardingStep("gestures", targetKey = "item_card", icon = Icons.Default.Swipe,
            titleRes = R.string.onboarding_title_gestures, descriptionRes = R.string.onboarding_desc_gestures,
            guideImageRes = R.drawable.guide_swipes_display)
    )

    val connectionCapabilities = listOf(
        HelpCapability(R.string.help_offline_inventory, HelpConnection.OFFLINE),
        HelpCapability(R.string.help_offline_catalog, HelpConnection.OFFLINE),
        HelpCapability(R.string.help_offline_ocr, HelpConnection.OFFLINE),
        HelpCapability(R.string.help_offline_plan, HelpConnection.OFFLINE),
        HelpCapability(R.string.help_online_mail, HelpConnection.INTERNET),
        HelpCapability(R.string.help_online_products, HelpConnection.INTERNET),
        HelpCapability(R.string.help_online_recipes, HelpConnection.INTERNET),
        HelpCapability(R.string.help_online_offers, HelpConnection.INTERNET),
        HelpCapability(R.string.help_local_sync, HelpConnection.LOCAL_NETWORK)
    )

    @StringRes
    fun connectionLabel(connection: HelpConnection): Int = when (connection) {
        HelpConnection.OFFLINE -> R.string.help_connection_offline
        HelpConnection.INTERNET -> R.string.help_connection_online
        HelpConnection.LOCAL_NETWORK -> R.string.help_connection_local
    }

    @StringRes
    fun categoryLabel(category: String): Int = when (category) {
        "Scannen & OCR" -> R.string.help_cat_scan
        "Vorrat & Frische" -> R.string.help_cat_pantry
        "Sparen & Rezepte" -> R.string.help_cat_recipes
        "Statistik & Smarthome" -> R.string.help_cat_stats
        "Einstellungen & Sicherheit" -> R.string.help_cat_settings
        else -> R.string.filter_alle
    }

    private fun normalized(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace("ß", "ss").trim()

    fun searchHelp(query: String, selectedCategory: String = "Alle", resolveString: (Int) -> String): List<HelpTopic> {
        val q = normalized(query)
        return topics.filter { topic ->
            val categoryMatches = selectedCategory == "Alle" || topic.category.equals(selectedCategory, ignoreCase = true)
            if (!categoryMatches) return@filter false
            if (q.isEmpty()) return@filter true
            val text = buildList {
                add(topic.id)
                add(topic.title)
                add(topic.summary)
                add(topic.category)
                add(resolveString(categoryLabel(topic.category)))
                addAll(topic.detailedSteps)
                addAll(topic.searchKeywords)
                topic.titleRes?.let { add(resolveString(it)) }
                topic.summaryRes?.let { add(resolveString(it)) }
                topic.stepResIds.forEach { add(resolveString(it)) }
                topic.legendItems.forEach { add(resolveString(it.second)) }
                topic.faqs.forEach {
                    add(it.question)
                    add(it.answer)
                    it.questionRes?.let { id -> add(resolveString(id)) }
                    it.answerRes?.let { id -> add(resolveString(id)) }
                }
                if (topic.id == "privacy_offline_security") connectionCapabilities.forEach {
                    add(resolveString(it.labelRes))
                    add(resolveString(connectionLabel(it.connection)))
                }
            }.joinToString(" ")
            normalized(text).contains(q)
        }
    }
}
