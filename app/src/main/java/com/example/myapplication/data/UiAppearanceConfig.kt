package com.example.myapplication.data

import androidx.compose.runtime.compositionLocalOf

enum class BackgroundPreset(val displayName: String) {
    WARM_LINEN("Warmes Leinen"),
    FRESH_MINT("Frische Minze"),
    ICE_BLUE("Eisblau"),
    SLATE_DARK("Dunkler Schiefer"),
    SAGE_KITCHEN("Salbei Küche"),
    TERRACOTTA_WARM("Terracotta Warm"),
    CUSTOM_IMAGE("Eigenes Foto")
}

enum class AppThemeMode(val displayName: String) {
    SYSTEM("System-Standard"),
    LIGHT("Helles Theme"),
    DARK("Dunkles Theme"),
    OLED_BLACK("OLED Tiefschwarz")
}

enum class AppAccentColor(val displayName: String, val colorHex: Long) {
    SAGE("Salbei", 0xFF6B8E23),
    TERRACOTTA("Terracotta", 0xFFD97706),
    OCEAN("Ozeanblau", 0xFF0284C7),
    HONEY("Honiggelb", 0xFFEAB308),
    BERRY("Beerenrot", 0xFFE11D48),
    DYNAMIC_SYSTEM("Dynamisches System", 0xFF4A7C59)
}

enum class CardStyle(val displayName: String) {
    GLASSMORPHISM("Glasklar (Glassmorphism)"),
    ELEVATED_3D("3D Erhaben"),
    OUTLINED_FLAT("Flach mit Rahmen"),
    WARM_PAPER("Warmes Papier")
}

enum class MhdTrafficLightStyle(val displayName: String) {
    CLASSIC("Klassisch Knallig"),
    PASTEL("Sanftes Pastell"),
    HIGH_CONTRAST("Hoher Kontrast")
}

enum class LayoutDensity(val displayName: String) {
    COMPACT("Kompakt"),
    STANDARD("Standard"),
    COMFORT_LARGE("Komfortabel Groß")
}

enum class ProductImageMode(val displayName: String) {
    LARGE("Großes Bild"),
    SMALL_THUMB("Kleines Vorschaubild"),
    HIDDEN("Ausgeblendet")
}

enum class MhdDisplayFormat(val displayName: String) {
    DAYS_LEFT("Tage verbleibend"),
    EXACT_DATE("Exaktes Datum"),
    PROGRESS_BAR("Fortschrittsbalken")
}

enum class NavBarStyle(val displayName: String) {
    FLOATING_3D_PILL("Schwebende 3D-Pille"),
    STANDARD_BAR("Klassische Leiste"),
    ICONS_ONLY("Nur Symbole")
}

enum class InventoryCardStyle(val displayName: String) {
    CLASSIC("Klassisch"),
    GLASSMORPHISM("Glasmorphismus"),
    TICKET("Ticket-Stil"),
    GRID_2COL("2-Spalten-Raster")
}

enum class ExpiryIndicatorStyle(val displayName: String) {
    HORIZONTAL_BAR("Horizontaler Balken"),
    RADIAL_RING("Rundes Ablauf-Tachometer"),
    LEFT_STRIPE("Linke Status-Linie")
}

enum class InventoryGroupingMode(val displayName: String) {
    NONE("Keine Gruppierung"),
    BY_LOCATION("Nach Lagerort"),
    HERO_URGENT("Dringend / Hero oben")
}

// FIX: 10 leichtgewichtige Compose-Start-Animationen (StartupAnimationStyle) definiert.
enum class StartupAnimationStyle(val displayName: String) {
    NONE("Aus"),
    RADAR_SWEEP("Radar-Sweep"),
    OPENING_FRIDGE("Kühlschranktür"),
    RECEIPT_LASER_SCAN("Bon-Scanner"),
    FRESHNESS_GAUGE("Frische-Tacho"),
    ISOMETRIC_FRIDGE("Kühlschrank-Orbit"),
    BARCODE_SONAR("Barcode-Sonar"),
    ORGANIC_SPROUT("Blatt-Radar"),
    GLASS_CARD("Glaskarte"),
    APPLE_CLOCK("Apfel-Uhr"),
    DATA_STREAMS("Datenströme")
}

// FIX: Filter-BottomSheet (Nr. 2), Dringlichkeits-Karten (Nr. 4) und Auto-Einklappen beim Scrollen (Nr. 6) crashsicher in FridgeScreen.kt umgesetzt, persistent in SettingsScreen.kt/UiAppearanceConfig integriert und Akkordeon-Logik für übersichtlichere Einstellungen ergänzt.
enum class FilterPresentationMode(val displayName: String) {
    BOTTOM_SHEET("BottomSheet"),
    ACCORDION("Aufklappbar")
}

data class UiAppearanceConfig(
    val backgroundPreset: BackgroundPreset = BackgroundPreset.WARM_LINEN,
    val customBackgroundUri: String? = null,
    val backgroundBlurDp: Float = 0f,
    val backgroundDimAlpha: Float = 0f,

    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val autoWarmEveningFilter: Boolean = false,
    val accentPreset: AppAccentColor = AppAccentColor.SAGE,
    val mhdTrafficLightStyle: MhdTrafficLightStyle = MhdTrafficLightStyle.PASTEL,

    val locationColors: Map<String, Int> = mapOf(
        "Kühlschrank" to 0xFFE0F2FE.toInt(),
        "Gefrierfach" to 0xFFD8B4FE.toInt(),
        "Vorratskammer" to 0xFFFEF08A.toInt(),
        "Obstkorb" to 0xFFFED7AA.toInt()
    ),

    val cardStyle: CardStyle = CardStyle.WARM_PAPER,
    val cardOpacity: Float = 0.95f,
    val cardCornerRadiusDp: Int = 20,

    val inventoryCardStyle: InventoryCardStyle = InventoryCardStyle.CLASSIC,
    val expiryIndicatorStyle: ExpiryIndicatorStyle = ExpiryIndicatorStyle.LEFT_STRIPE,
    val inventoryGroupingMode: InventoryGroupingMode = InventoryGroupingMode.NONE,
    val stackIdenticalItems: Boolean = false,
    val showCardQuickActions: Boolean = false,

    val filterPresentationMode: FilterPresentationMode = FilterPresentationMode.BOTTOM_SHEET,
    val showUrgencySummaryCards: Boolean = true,
    val autoCollapseFilterOnScroll: Boolean = true,

    val layoutDensity: LayoutDensity = LayoutDensity.STANDARD,
    val appFontScale: Float = 1.0f,
    val highContrastText: Boolean = false,
    val highContrastMode: Boolean = false,
    val productImageMode: ProductImageMode = ProductImageMode.LARGE,
    val mhdDisplayMode: MhdDisplayFormat = MhdDisplayFormat.DAYS_LEFT,

    val navBarStyle: NavBarStyle = NavBarStyle.FLOATING_3D_PILL,
    val appDesignStyle: String = "FRIDGE_3D",
    val startupAnimationStyle: StartupAnimationStyle = StartupAnimationStyle.RADAR_SWEEP,
    val enableAnimations: Boolean = true,
    val enableHaptics: Boolean = true
)

val LocalUiAppearanceConfig = compositionLocalOf { UiAppearanceConfig() }
