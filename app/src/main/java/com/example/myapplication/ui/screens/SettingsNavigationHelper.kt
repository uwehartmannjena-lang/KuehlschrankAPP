// FIX: Einstellungen komplett neu strukturiert (6 Themen-Kacheln mit Live-Status, globale Suchleiste mit Synonym-Index, Basis vs. Erweitert/Design-Studio, Akkordeon-Regel mit sticky Live-Vorschau, gebündelte Hilfe/Wartung und sichere Einzel-Resets pro Bereich).
package com.example.myapplication.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.R

object SettingsCategories {
    const val CAT_APPEARANCE = "appearance"
    const val CAT_INVENTORY = "inventory"
    const val CAT_EMAIL = "email"
    const val CAT_NOTIFICATIONS = "notifications"
    const val CAT_DATA = "data"
    const val CAT_HELP = "help"

    // Untersektionen (Akkordeon + Suche + Highlight)
    const val SUB_THEME_ANIM = "sub_theme_anim"
    const val SUB_BG_COLORS = "sub_bg_colors"
    const val SUB_CARDS_ICONS = "sub_cards_icons"
    const val SUB_FONT_NAV = "sub_font_nav"
    const val SUB_DESIGN_BACKUP = "sub_design_backup"

    const val SUB_FILTER_MODE = "sub_filter_mode"
    const val SUB_INVENTORY_CARDS = "sub_inventory_cards"
    const val SUB_UNITS_BUDGET = "sub_units_budget"

    const val SUB_EMAIL_CONFIG = "sub_email_config"

    const val SUB_MHD_HOUSEHOLD = "sub_mhd_household"
    const val SUB_AUTOMATION_AI = "sub_automation_ai"

    const val SUB_CLEANUP_BACKUP = "sub_cleanup_backup"
    const val SUB_LANGUAGE_SYNC = "sub_language_sync"
    const val SUB_BLE_SCALE = "sub_ble_scale"

    const val SUB_MANUAL_GUIDE = "sub_manual_guide"
    const val SUB_BETA_FEEDBACK = "sub_beta_feedback"
    const val SUB_LEGAL = "sub_legal"
}

data class SettingsSearchItem(
    val id: String,
    val categoryId: String,
    val subSectionId: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    @param:StringRes val categoryTitleRes: Int,
    val keywords: List<String>
)

val SETTINGS_SEARCH_REGISTRY: List<SettingsSearchItem> = listOf(
    SettingsSearchItem(
        id = "search_theme_mode",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_THEME_ANIM,
        titleRes = R.string.set_theme_mode_title,
        subtitleRes = R.string.set_hub_appearance_sub_hint,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("hell", "dunkel", "dunkelmodus", "dark", "light", "oled", "theme", "modus", "system", "profil", "design")
    ),
    SettingsSearchItem(
        id = "search_startup_anim",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_THEME_ANIM,
        titleRes = R.string.setting_startup_animation,
        subtitleRes = R.string.setting_preview_animation,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("start-animation", "animation", "radar", "kühlschranktür", "orbit", "tacho", "glaskarte", "apfel", "datenströme", "vorschau")
    ),
    SettingsSearchItem(
        id = "search_bg_colors",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_BG_COLORS,
        titleRes = R.string.set_bg_lighting_sec,
        subtitleRes = R.string.set_colors_accents_sec,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("hintergrund", "bild", "blur", "unschärfe", "abdunklung", "wärmefilter", "akzent", "farbe", "farben", "lagerort", "ampel", "eisblau")
    ),
    SettingsSearchItem(
        id = "search_cards_icons",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_CARDS_ICONS,
        titleRes = R.string.set_cards_glass_sec,
        subtitleRes = R.string.set_cat_appearance_title,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("karte", "karten", "glas", "deckkraft", "ecken", "radius", "icon", "favorit", "symbol", "stern", "herz")
    ),
    SettingsSearchItem(
        id = "search_font_nav",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_FONT_NAV,
        titleRes = R.string.set_font_size_sec,
        subtitleRes = R.string.set_nav_motion_sec,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("schrift", "schriftgröße", "lesbarkeit", "kontrast", "dichte", "kompakt", "bildgröße", "mhd-format", "navigation", "haptik", "vibration")
    ),
    SettingsSearchItem(
        id = "search_design_backup",
        categoryId = SettingsCategories.CAT_APPEARANCE,
        subSectionId = SettingsCategories.SUB_DESIGN_BACKUP,
        titleRes = R.string.set_save_share_design,
        subtitleRes = R.string.set_restore_default,
        categoryTitleRes = R.string.set_cat_appearance_title,
        keywords = listOf("design-code", "design export", "design import", "standard", "zurücksetzen")
    ),
    SettingsSearchItem(
        id = "search_filter_mode",
        categoryId = SettingsCategories.CAT_INVENTORY,
        subSectionId = SettingsCategories.SUB_FILTER_MODE,
        titleRes = R.string.set_filter_mode_label,
        subtitleRes = R.string.set_show_urgency_cards_title,
        categoryTitleRes = R.string.set_cat_inventory_title,
        keywords = listOf("filter", "bottomsheet", "aufklappbar", "akkordeon", "dringlichkeit", "scrollen", "einklappen", "vorrat")
    ),
    SettingsSearchItem(
        id = "search_inventory_cards",
        categoryId = SettingsCategories.CAT_INVENTORY,
        subSectionId = SettingsCategories.SUB_INVENTORY_CARDS,
        titleRes = R.string.set_inventory_design_sec,
        subtitleRes = R.string.stack_identical_items,
        categoryTitleRes = R.string.set_cat_inventory_title,
        keywords = listOf("vorratskarten", "ticket", "raster", "gruppierung", "stapeln", "schnellaktionen", "ablauf-anzeige")
    ),
    SettingsSearchItem(
        id = "search_units_budget",
        categoryId = SettingsCategories.CAT_INVENTORY,
        subSectionId = SettingsCategories.SUB_UNITS_BUDGET,
        titleRes = R.string.set_units_card_title,
        subtitleRes = R.string.set_budget_card_title,
        categoryTitleRes = R.string.set_cat_inventory_title,
        keywords = listOf("einheiten", "verpackung", "budget", "ausgaben", "währung", "euro", "limit")
    ),
    SettingsSearchItem(
        id = "search_email_import",
        categoryId = SettingsCategories.CAT_EMAIL,
        subSectionId = SettingsCategories.SUB_EMAIL_CONFIG,
        titleRes = R.string.set_email_import_title,
        subtitleRes = R.string.set_email_import_sub,
        categoryTitleRes = R.string.set_cat_email_title,
        keywords = listOf("e-mail", "email", "passwort", "app-passwort", "imap", "gmail", "t-online", "gmx", "web.de", "icloud", "ebon", "kassenbon", "weiterleitung")
    ),
    SettingsSearchItem(
        id = "search_mhd_notify",
        categoryId = SettingsCategories.CAT_NOTIFICATIONS,
        subSectionId = SettingsCategories.SUB_MHD_HOUSEHOLD,
        titleRes = R.string.set_pantry_shelf_life_card,
        subtitleRes = R.string.set_mhd_warning_title,
        categoryTitleRes = R.string.set_cat_notifications_title,
        keywords = listOf("mhd", "haltbarkeit", "warnung", "warntage", "push", "benachrichtigung", "haushalt", "personen", "geöffnet")
    ),
    SettingsSearchItem(
        id = "search_automation_ai",
        categoryId = SettingsCategories.CAT_NOTIFICATIONS,
        subSectionId = SettingsCategories.SUB_AUTOMATION_AI,
        titleRes = R.string.set_automation_ai_card,
        subtitleRes = R.string.set_automation_ai_sub,
        categoryTitleRes = R.string.set_cat_notifications_title,
        keywords = listOf("ki", "offline", "kategorisierung", "einkaufsliste", "angebote", "popup", "automatisch")
    ),
    SettingsSearchItem(
        id = "search_cleanup_backup",
        categoryId = SettingsCategories.CAT_DATA,
        subSectionId = SettingsCategories.SUB_CLEANUP_BACKUP,
        titleRes = R.string.cleanup_open_btn,
        subtitleRes = R.string.set_export_json_backup,
        categoryTitleRes = R.string.set_cat_data_title,
        keywords = listOf("duplikate", "tippfehler", "bereinigen", "backup", "json", "export", "import", "gelernt", "korrektur", "daten")
    ),
    SettingsSearchItem(
        id = "search_language_sync",
        categoryId = SettingsCategories.CAT_DATA,
        subSectionId = SettingsCategories.SUB_LANGUAGE_SYNC,
        titleRes = R.string.sprache_titel,
        subtitleRes = R.string.set_sync_card_title,
        categoryTitleRes = R.string.set_cat_data_title,
        keywords = listOf("sprache", "language", "deutsch", "english", "währung", "sync", "koppeln", "gerät", "quick-share")
    ),
    SettingsSearchItem(
        id = "search_ble_scale",
        categoryId = SettingsCategories.CAT_DATA,
        subSectionId = SettingsCategories.SUB_BLE_SCALE,
        titleRes = R.string.set_ble_scale_title,
        subtitleRes = R.string.set_ble_scale_sub,
        categoryTitleRes = R.string.set_cat_data_title,
        keywords = listOf("waage", "bluetooth", "ble", "küchenwaage", "sensor", "gramm")
    ),
    SettingsSearchItem(
        id = "search_help_manual",
        categoryId = SettingsCategories.CAT_HELP,
        subSectionId = SettingsCategories.SUB_MANUAL_GUIDE,
        titleRes = R.string.help_title,
        subtitleRes = R.string.email_guide_open_btn,
        categoryTitleRes = R.string.set_cat_help_title,
        keywords = listOf("handbuch", "hilfe", "anleitung", "faq", "tour", "e-mail-hilfe")
    ),
    SettingsSearchItem(
        id = "search_beta_feedback",
        categoryId = SettingsCategories.CAT_HELP,
        subSectionId = SettingsCategories.SUB_BETA_FEEDBACK,
        titleRes = R.string.set_beta_feedback_title,
        subtitleRes = R.string.set_beta_feedback_sub,
        categoryTitleRes = R.string.set_cat_help_title,
        keywords = listOf("beta", "feedback", "diagnose", "logs", "fehlerbericht", "version")
    ),
    SettingsSearchItem(
        id = "search_legal",
        categoryId = SettingsCategories.CAT_HELP,
        subSectionId = SettingsCategories.SUB_LEGAL,
        titleRes = R.string.set_legal_title,
        subtitleRes = R.string.set_legal_sub,
        categoryTitleRes = R.string.set_cat_help_title,
        keywords = listOf("datenschutz", "privacy", "lizenz", "lizenzen", "open-source", "rechtliches", "disclaimer", "impressum")
    )
)

fun formatEmailLiveStatus(
    email: String,
    imapServer: String,
    notConfiguredText: String,
    activeTemplate: (String) -> String
): String {
    if (email.isBlank()) return notConfiguredText
    val lowerEmail = email.trim().lowercase()
    val lowerHost = imapServer.trim().lowercase()
    val provider = when {
        lowerEmail.contains("gmail") || lowerEmail.contains("googlemail") || lowerHost.contains("gmail") -> "Gmail"
        lowerEmail.contains("t-online") || lowerHost.contains("t-online") -> "T-Online"
        lowerEmail.contains("gmx") || lowerHost.contains("gmx") -> "GMX"
        lowerEmail.contains("web.de") || lowerHost.contains("web.de") -> "WEB.DE"
        lowerEmail.contains("icloud") || lowerEmail.contains("me.com") || lowerHost.contains("mail.me.com") -> "iCloud"
        lowerEmail.contains("yahoo") || lowerHost.contains("yahoo") -> "Yahoo"
        lowerEmail.contains("ionos") || lowerEmail.contains("1und1") || lowerHost.contains("ionos") -> "IONOS"
        else -> "IMAP"
    }
    return activeTemplate(provider)
}

@Composable
fun SettingsCategoryTile(
    title: String,
    statusText: String,
    icon: ImageVector,
    iconContainerColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SettingsHighlightWrapper(
    isHighlighted: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 350),
        label = "settings_highlight_border"
    )
    val bgTint by animateColorAsState(
        targetValue = if (isHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else Color.Transparent,
        animationSpec = tween(durationMillis = 350),
        label = "settings_highlight_bg"
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bgTint,
        border = if (isHighlighted) BorderStroke(2.dp, borderColor) else null
    ) {
        content()
    }
}
