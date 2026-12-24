// FIX: Tippfehler "Packing" sowie Packungs-Abkürzungen in getLocalizedUnit sauber auf unit_packung ("Packung") gemappt.
// FIX: P0 OOM-Crash, Bitmap-Recycle, Locale.ROOT, Widget-Timeout/RemoteViews, Atomares Auto-Backup und CurrencyFormatter behoben.
package com.example.myapplication.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.myapplication.R
import java.util.Locale

@Composable
fun getLocalizedUnit(unit: String): String {
    return when (unit.lowercase(Locale.ROOT).trim()) {
        "stk.", "stk", "stück", "stueck", "pcs.", "pcs", "pzas.", "un.", "pz.", "st.", "szt.", "adet" -> stringResource(R.string.unit_stk)
        "packung", "packing", "pack", "pack.", "pkg", "pkg.", "pck", "pck.", "paquete", "pacote", "paquet", "confezione", "verpakking", "opakowanie", "paket" -> stringResource(R.string.unit_packung)
        "kiste", "crate", "caja", "caixa", "caisse", "cassa", "kist", "skrzynka", "kasa", "kst." -> stringResource(R.string.unit_kiste)
        "sack", "bag", "saco", "sac", "sacco", "zak", "worek", "torba", "sck." -> stringResource(R.string.unit_sack)
        "flasche", "bottle", "botella", "garrafa", "bouteille", "bottiglia", "fles", "butelka", "şişe", "fl.", "flaschen" -> stringResource(R.string.unit_flasche)
        "g", "gramm" -> stringResource(R.string.unit_g)
        "kg", "kilogramm" -> stringResource(R.string.unit_kg)
        "ml", "milliliter" -> stringResource(R.string.unit_ml)
        "l", "liter" -> stringResource(R.string.unit_l)
        else -> unit
    }
}

@Composable
fun getLocalizedLocation(location: String): String {
    return when (location.lowercase(Locale.ROOT).trim()) {
        "kühlschrank", "kuehlschrank", "fridge", "nevera", "frigorífico", "réfrigérateur", "frigorifero", "koelkast", "lodówka", "buzdolabı" -> stringResource(R.string.kuehlschrank)
        "gefrierfach", "freezer", "congelador", "congélateur", "vriezer", "zamrażarka", "dondurucu" -> stringResource(R.string.gefrierfach)
        "vorratskammer", "vorrat", "speisekammer", "pantry", "despensa", "garde-manger", "dispensa", "voorraadkast", "spiżarnia", "kiler" -> stringResource(R.string.vorratskammer)
        "alle lagerorte", "alle", "all locations", "todos los lugares" -> stringResource(R.string.loc_alle)
        else -> location
    }
}

@Composable
fun getLocalizedCategory(category: String): String {
    return when (category.lowercase(Locale.ROOT).trim()) {
        "alle kategorien", "alle", "all categories" -> stringResource(R.string.cat_alle)
        "milchprodukte", "dairy", "lácteos", "lacticínios", "produits laitiers", "latticini", "zuivel", "nabiał", "süt ürünleri" -> stringResource(R.string.cat_milch)
        "fleisch & wurst", "fleisch", "meat & sausage", "carne y embutidos", "carne e enchidos", "viande & charcuterie", "carne e salumi", "vlees & waren", "mięso i wędliny", "et ve şarküteri" -> stringResource(R.string.cat_fleisch)
        "obst & gemüse", "obst", "gemüse", "fruits & veggies", "frutas y verduras", "frutas e legumes", "fruits & légumes", "frutta e verdura", "groente & fruit", "owoce i warzywa", "meyve ve sebze" -> stringResource(R.string.cat_obst)
        "getränke", "beverages", "bebidas", "boissons", "bevande", "dranken", "napoje", "içecekler" -> stringResource(R.string.cat_getraenke)
        "backwaren", "bakery", "panadería", "padaria", "boulangerie", "prodotti da forno", "bakkerij", "pieczywo", "unlu mamuller" -> stringResource(R.string.cat_backwaren)
        "tiefkühlkost", "frozen food", "congelados", "surgelés", "surgelati", "diepvries", "mrożonki", "dondurulmuş gıda" -> stringResource(R.string.cat_tiefkuehlschrank)
        "konserven & soßen", "konserven", "canned & sauces", "conservas y salsas", "conservas e molhos", "conserves & sauces", "conserve e salse", "conserven & soßen", "konserwy i sosy", "konserve ve soslar" -> stringResource(R.string.cat_konserven)
        "snacks & süßes", "snacks & sweets", "snacks y dulces", "snacks e doces", "snacks & confiseries", "snack e dolci", "snacks & snoep", "przekąski i słodycze", "atıştırmalık ve tatlılar" -> stringResource(R.string.cat_snack)
        "sonstiges", "other", "otros", "outros", "autres", "altro", "overig", "inne", "diğer" -> stringResource(R.string.cat_sonstiges)
        else -> category
    }
}

@Composable
fun getLocalizedHelpCategory(category: String): String {
    return when (category.lowercase(Locale.ROOT).trim()) {
        "alle", "all", "todos", "toutes", "tutti", "wszystkie", "hepsi" -> stringResource(R.string.filter_alle)
        "scannen & ocr", "scanning & ocr" -> stringResource(R.string.help_cat_scan)
        "vorrat & frische", "pantry & freshness" -> stringResource(R.string.help_cat_pantry)
        "sparen & rezepte", "savings & recipes" -> stringResource(R.string.help_cat_recipes)
        "statistik & smarthome", "stats & smart home" -> stringResource(R.string.help_cat_stats)
        "einstellungen & sicherheit", "settings & security" -> stringResource(R.string.help_cat_settings)
        else -> category
    }
}

@Composable
fun getLocalizedTimeFrameTitle(timeFrame: com.example.myapplication.data.StatisticsTimeFrame): String {
    return when (timeFrame) {
        com.example.myapplication.data.StatisticsTimeFrame.DIESER_MONAT -> stringResource(R.string.stat_this_month)
        com.example.myapplication.data.StatisticsTimeFrame.LETZTE_30_TAGE -> stringResource(R.string.stat_30_days)
        com.example.myapplication.data.StatisticsTimeFrame.DIESES_JAHR -> stringResource(R.string.stat_this_year)
        com.example.myapplication.data.StatisticsTimeFrame.GESAMT -> stringResource(R.string.cat_alle)
    }
}

@Composable
fun getLocalizedLayoutDensity(density: com.example.myapplication.data.LayoutDensity): String {
    return when (density) {
        com.example.myapplication.data.LayoutDensity.COMPACT -> stringResource(R.string.set_compact)
        com.example.myapplication.data.LayoutDensity.STANDARD -> stringResource(R.string.set_standard)
        com.example.myapplication.data.LayoutDensity.COMFORT_LARGE -> stringResource(R.string.set_comfort)
    }
}

@Composable
fun getLocalizedProductImageMode(mode: com.example.myapplication.data.ProductImageMode): String {
    return when (mode) {
        com.example.myapplication.data.ProductImageMode.LARGE -> stringResource(R.string.set_img_large)
        com.example.myapplication.data.ProductImageMode.SMALL_THUMB -> stringResource(R.string.set_img_small)
        com.example.myapplication.data.ProductImageMode.HIDDEN -> stringResource(R.string.set_img_hidden)
    }
}

@Composable
fun getLocalizedMhdDisplayFormat(fmt: com.example.myapplication.data.MhdDisplayFormat): String {
    return when (fmt) {
        com.example.myapplication.data.MhdDisplayFormat.DAYS_LEFT -> stringResource(R.string.set_mhd_days_left)
        com.example.myapplication.data.MhdDisplayFormat.EXACT_DATE -> stringResource(R.string.set_mhd_exact_date)
        com.example.myapplication.data.MhdDisplayFormat.PROGRESS_BAR -> stringResource(R.string.set_mhd_progress_bar)
    }
}

@Composable
fun getLocalizedNavBarStyle(style: com.example.myapplication.data.NavBarStyle): String {
    return when (style) {
        com.example.myapplication.data.NavBarStyle.FLOATING_3D_PILL -> stringResource(R.string.set_nav_3d_pill)
        com.example.myapplication.data.NavBarStyle.STANDARD_BAR -> stringResource(R.string.set_nav_classic_bar)
        com.example.myapplication.data.NavBarStyle.ICONS_ONLY -> stringResource(R.string.set_nav_icons_only)
    }
}
