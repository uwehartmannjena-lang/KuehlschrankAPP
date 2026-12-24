// FIX: 6 bebilderte Handbuch-Grafiken (Kassenbon-Scan, Vorschau & Lernen, MHD-Ampel, Barcode/MHD-Scan, Lagerorte/Mindestbestand, Smarte Extras) mit Tipp-Zoom und kontextueller Kurz-Hilfe integriert.
package com.example.myapplication.ui.help

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.myapplication.R

data class FAQItem(
    val question: String,
    val answer: String
)

data class HelpTopic(
    val id: String,
    val title: String,
    val category: String,
    val summary: String,
    val detailedSteps: List<String>,
    val faqs: List<FAQItem>,
    val icon: ImageVector,
    val accentColor: Color,
    val targetKey: String? = null,
    @DrawableRes val guideImageRes: Int? = null,
    @StringRes val titleRes: Int? = null,
    @StringRes val summaryRes: Int? = null,
    val stepResIds: List<Int> = emptyList(),
    val legendItems: List<Pair<Color, Int>> = emptyList()
)

data class OnboardingStep(
    val id: String,
    val title: String,
    val description: String,
    val targetKey: String? = null,
    val icon: ImageVector = Icons.Default.Info
)

// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Umfassendes Handbuch und Hilfesystem mit 12 detaillierten Themenbereichen, Kategoriefiltern und erweiterten FAQs implementiert.
object AppHelpManager {

    val categories = listOf(
        "Alle",
        "Scannen & OCR",
        "Vorrat & Frische",
        "Sparen & Rezepte",
        "Statistik & Smarthome",
        "Einstellungen & Sicherheit"
    )

    val topics: List<HelpTopic> = listOf(
        // BEBILDERTE HANDBUCH-KAPITEL (6 Grafiken)
        HelpTopic(
            id = "guide_receipt_scan",
            title = "Kassenbon scannen & eBon teilen",
            category = "Scannen & OCR",
            summary = "So fotografierst du Papier-Kassenbons optimal oder teilst digitale eBons direkt als PDF.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.DocumentScanner,
            accentColor = Color(0xFF1E88E5),
            targetKey = "scan_btn",
            guideImageRes = R.drawable.guide_receipt_scan_tips,
            titleRes = R.string.manual_ch_receipt_scan_title,
            summaryRes = R.string.manual_ch_receipt_scan_summary,
            stepResIds = listOf(
                R.string.manual_ch_receipt_scan_step_1,
                R.string.manual_ch_receipt_scan_step_2,
                R.string.manual_ch_receipt_scan_step_3,
                R.string.manual_ch_receipt_scan_step_4
            )
        ),

        HelpTopic(
            id = "guide_receipt_preview_learn",
            title = "Vorschau prüfen & Lernen",
            category = "Scannen & OCR",
            summary = "Prüfe Summen, korrigiere Artikel per Vorschlagsliste und lass FoodRadar deine Anpassungen automatisch merken.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.FactCheck,
            accentColor = Color(0xFF00897B),
            targetKey = "preview_help",
            guideImageRes = R.drawable.guide_receipt_preview_learn,
            titleRes = R.string.manual_ch_receipt_preview_title,
            summaryRes = R.string.manual_ch_receipt_preview_summary,
            stepResIds = listOf(
                R.string.manual_ch_receipt_preview_step_1,
                R.string.manual_ch_receipt_preview_step_2,
                R.string.manual_ch_receipt_preview_step_3,
                R.string.manual_ch_receipt_preview_step_4
            )
        ),

        HelpTopic(
            id = "guide_mhd_traffic_light",
            title = "MHD-Ampel verstehen",
            category = "Vorrat & Frische",
            summary = "Erkenne auf einen Blick, welche Lebensmittel frisch sind, bald ablaufen oder geprüft werden sollten.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.Traffic,
            accentColor = Color(0xFF43A047),
            targetKey = "mhd_ampel",
            guideImageRes = R.drawable.guide_mhd_traffic_light,
            titleRes = R.string.manual_ch_mhd_title,
            summaryRes = R.string.manual_ch_mhd_summary,
            legendItems = listOf(
                Color(0xFF2E7D32) to R.string.manual_ch_mhd_green,
                Color(0xFFF9A825) to R.string.manual_ch_mhd_yellow,
                Color(0xFFD32F2F) to R.string.manual_ch_mhd_red,
                Color(0xFF757575) to R.string.manual_ch_mhd_gray
            )
        ),

        HelpTopic(
            id = "guide_barcode_mhd_scan",
            title = "Barcode & MHD direkt scannen",
            category = "Scannen & OCR",
            summary = "Erfasse EAN-Barcode und Mindesthaltbarkeitsdatum direkt von der Verpackung in 4 Schritten.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.QrCode2,
            accentColor = Color(0xFF00ACC1),
            targetKey = "barcode_btn",
            guideImageRes = R.drawable.guide_barcode_mhd_scan,
            titleRes = R.string.manual_ch_barcode_mhd_title,
            summaryRes = R.string.manual_ch_barcode_mhd_summary,
            stepResIds = listOf(
                R.string.manual_ch_barcode_mhd_step_1,
                R.string.manual_ch_barcode_mhd_step_2,
                R.string.manual_ch_barcode_mhd_step_3,
                R.string.manual_ch_barcode_mhd_step_4
            )
        ),

        HelpTopic(
            id = "guide_locations_minstock",
            title = "Lagerorte & Mindestbestand",
            category = "Vorrat & Frische",
            summary = "Sortiere Vorräte nach Kühlschrank, Gefrierfach und Vorratskammer und nutze automatische Einkaufslisten-Regeln.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.Kitchen,
            accentColor = Color(0xFFFB8C00),
            targetKey = "storage_tiles",
            guideImageRes = R.drawable.guide_locations_minstock,
            titleRes = R.string.manual_ch_locations_title,
            summaryRes = R.string.manual_ch_locations_summary,
            stepResIds = listOf(
                R.string.manual_ch_locations_step_1,
                R.string.manual_ch_locations_step_2,
                R.string.manual_ch_locations_step_3,
                R.string.manual_ch_locations_step_4
            )
        ),

        HelpTopic(
            id = "guide_smart_features",
            title = "Smarte Extras",
            category = "Sparen & Rezepte",
            summary = "Entdecke Angebotsradar, Mahlzeiten-Plan (MHD-Retter & Rezepte), Einkaufstour nach Markt sowie Statistik & Backup.",
            detailedSteps = emptyList(),
            faqs = emptyList(),
            icon = Icons.Default.AutoAwesome,
            accentColor = Color(0xFF8E24AA),
            targetKey = "plan_tab",
            guideImageRes = R.drawable.guide_smart_features,
            titleRes = R.string.manual_ch_smart_title,
            summaryRes = R.string.manual_ch_smart_summary,
            stepResIds = listOf(
                R.string.manual_ch_smart_step_1,
                R.string.manual_ch_smart_step_2,
                R.string.manual_ch_smart_step_3,
                R.string.manual_ch_smart_step_4
            )
        ),

        // 1. BARCODE & MULTI-SCAN
        HelpTopic(
            id = "barcode_scan",
            title = "Barcode- & Multi-Scan (EAN)",
            category = "Scannen & OCR",
            summary = "Erfasse Einzelartikel oder meherere Produkte nacheinander blitzschnell per Barcode-Kamera mit automatischer Produktdatenbank.",
            detailedSteps = listOf(
                "Schritt 1: Tippe auf das Barcode-Symbol in der oberen Leiste oder wähle 'Multi-Scan' im Plus-Menü.",
                "Schritt 2: Richte die Kamera auf den EAN-Strichcode der Verpackung (EAN-13 oder EAN-8).",
                "Schritt 3: FoodRadar gleicht den Code offline mit der internen Produktdatenbank (100.000+ Artikel) und OpenFoodFacts ab.",
                "Schritt 4: Produktname, Kategorie, empfohlener Lagerort, Nutri-Score und Produktbild werden automatisch ermittelt.",
                "Schritt 5: Bestätige Menge und MHD – im Multi-Scan-Modus kannst du sofort das nächste Produkt hintereinander scannen."
            ),
            faqs = listOf(
                FAQItem("Was passiert bei noch unbekannten Barcodes?", "Gib den Artikelnamen einfach einmalig manuell ein. FoodRadar lernt den Barcode für alle künftigen Scans dauerhaft."),
                FAQItem("Werden Nährwerte und Kalorien mitgespeichert?", "Ja, sofern vorhanden werden Nutri-Score, Brennwert (kcal), Fett, Kohlenhydrate und Eiweiß hinterlegt."),
                FAQItem("Funktioniert der Barcode-Scan auch offline?", "Ja! Die integrierte Markt-Datenbank enthält über 100.000 deutsche Supermarktartikel vollständig offline.")
            ),
            icon = Icons.Default.QrCodeScanner,
            accentColor = Color(0xFF00897B),
            targetKey = "barcode_btn"
        ),

        // 2. KASSENBON-SCAN & PDF
        HelpTopic(
            id = "receipt_scan",
            title = "Kassenbon-Scan, PDF & Ordner-Überwachung",
            category = "Scannen & OCR",
            summary = "Gescannte Papierbelege, digitale PDFs (Lidl Plus, REWE, Kaufland) oder Fotos werden vollautomatisch analysiert, bereinigt und gelernt.",
            detailedSteps = listOf(
                "Schritt 1: Tippe oben auf das Kassenbon-Symbol oder wähle 'Kassenbon scannen' im Plus-Menü.",
                "Schritt 2: Wähle Kamera-Aufnahme, Bild aus der Galerie oder eine PDF-Rechnung aus.",
                "Schritt 3: Die On-Device Text-Erkennung (ML Kit) extrahiert Markt, Datum, Artikel, Pfand und Preise.",
                "Schritt 4: Bei kryptischen Bon-Kürzeln bereinigt die integrierte KI den Text automatisch in verständliche Namen.",
                "Schritt 5: Tippe auf 'Speichern', um den gesamten Einkauf mit einem Klick in den Vorrat einzubuchen."
            ),
            faqs = listOf(
                FAQItem("Wie funktioniert die automatische Ordner-Überwachung?", "In den Einstellungen kannst du ein Scan-Intervall festlegen. FoodRadar prüft deinen Download-Ordner regelmäßig auf neue Kassenbon-PDFs."),
                FAQItem("Werden Pfand und Rabatte berücksichtigt?", "Pfandbeträge werden auf dem virtuellen Pfandkonto verbucht, Rabatte und Pfandrückgaben werden korrekt abgezogen."),
                FAQItem("Was bedeutet 'Gelerntes Wissen'?", "Kassenbon-Korrekturen merkt sich die App in der lokalen Datenbank und wendet sie bei künftigen Belegen automatisch an.")
            ),
            icon = Icons.Default.ReceiptLong,
            accentColor = Color(0xFF1E88E5),
            targetKey = "scan_btn"
        ),

        // 2b. E-MAIL-KASSENBONS EINRICHTEN
        // FIX: Komplette bebilderte E-Mail-Einrichtungshilfe (5 Grafiken, 5 Provider-Tabs mit Auto-Auswahl, Direkt-Links, OAuth2- und POP3-2027-Hinweis) in SettingsScreen.kt und In-App-Handbuch integriert.
        HelpTopic(
            id = "email_receipt_setup",
            title = "E-Mail-Kassenbons einrichten",
            category = "Scannen & OCR",
            summary = "Verbinde dein E-Mail-Postfach (Gmail, T-Online, GMX, WEB.DE, iCloud, Yahoo, IONOS) per IMAP, um REWE- und Netto-eBons automatisch abzurufen.",
            detailedSteps = listOf(
                "Schritt 1: Öffne die Einstellungen und scrolle zum Bereich 'Digitalen Bon-Import (E-Mail)'.",
                "Schritt 2: Gib deine E-Mail-Adresse ein – der passende IMAP-Server wird automatisch vorgeschlagen.",
                "Schritt 3: Erstelle bei deinem Anbieter ein App-Passwort bzw. aktiviere IMAP (Gmail: 16-stelliges Google-App-Passwort; T-Online: Passwort für E-Mail-Programme; GMX/WEB.DE: POP3/IMAP erlauben).",
                "Schritt 4: Nutze die bebilderte Schritt-für-Schritt-Anleitung direkt über den Button unten oder am Passwortfeld.",
                "Schritt 5: Tipp: Bei automatischer Weiterleitung von T-Online, GMX, WEB.DE oder Outlook an Gmail reicht es, nur Gmail + Google-App-Passwort einzutragen."
            ),
            faqs = listOf(
                FAQItem("Warum funktioniert mein normales Passwort bei Gmail oder T-Online nicht?", "Gmail verlangt ein 16-stelliges Google-App-Passwort (bei aktiver 2FA) und T-Online ein separates 'Passwort für E-Mail-Programme'."),
                FAQItem("Was gilt für Outlook / Hotmail / Live?", "Microsoft erfordert für IMAP auf Privatkonten OAuth2 / Modern Authentication – ein Standard-Passwort wird dort nicht mehr unterstützt. Nutze alternativ eine Weiterleitung an Gmail."),
                FAQItem("Warum Weiterleitung statt Gmail POP3-Abruf?", "Laut Google endet der POP3-Abruf ('Nachrichten von anderen Konten abrufen') im Gmail-Web im Januar 2027. Richte daher direkt eine automatische Weiterleitung im Quell-Postfach ein.")
            ),
            icon = Icons.Default.Email,
            accentColor = Color(0xFF00796B),
            targetKey = "email_setup"
        ),

        // 3. ANGEBOTSRADAR & PROSPEKTE
        HelpTopic(
            id = "offers_radar",
            title = "Angebotsradar & Online-Prospekte",
            category = "Sparen & Rezepte",
            summary = "Gleiche Vorräte und Favoriten mit aktuellen Aktionen regionaler Supermärkte ab und springe direkt zum Online-Prospekt.",
            detailedSteps = listOf(
                "Schritt 1: Setze Lieblingsartikel auf deine dauerhafte Watchlist (Herz-Symbol in der oberen Leiste).",
                "Schritt 2: FoodRadar prüft automatisch Aktionsangebote von Kaufland, Netto, REWE, Lidl, Aldi und Edeka.",
                "Schritt 3: Entdeckst du ein Angebot im Angebots-Radar, tippe einfach auf die Angebotskarte.",
                "Schritt 4: Der Browser öffnet direkt den aktuellen Online-Prospekt oder die Angebotsseite des Marktes.",
                "Schritt 5: Mit dem Warenkorb-Symbol übernimmst du das Schnäppchen direkt auf deine Einkaufsliste."
            ),
            faqs = listOf(
                FAQItem("Wie passe ich meine Postleitzahl / Region an?", "Tippe im Angebots-Radar oben auf 'Standort ändern' und trage deine Postleitzahl oder Stadt ein."),
                FAQItem("Muss ein Artikel im Vorrat sein, um Angebote zu erhalten?", "Nein! Artikel auf deiner Watchlist werden immer überwacht, auch wenn dein Kühlschrank aktuell leer ist.")
            ),
            icon = Icons.Default.LocalOffer,
            accentColor = Color(0xFFD81B60),
            targetKey = "watchlist_btn"
        ),

        // 4. VORRATSVERWALTUNG & LAGERORTE
        HelpTopic(
            id = "inventory_management",
            title = "Vorratsverwaltung & Lagerorte",
            category = "Vorrat & Frische",
            summary = "Verwalte Lebensmittel flexibel nach Kühlschrank, Vorratskammer und Gefrierfach mit verschiedenen Ansichten.",
            detailedSteps = listOf(
                "Schritt 1: Nutze die oberen Lagerort-Karten (Kühlschrank, Vorratskammer, Gefrierfach).",
                "Schritt 2: Ändere die Stückzahl oder Gramm-Menge blitzschnell per +/- Tasten direkt auf der Karte.",
                "Schritt 3: Tippe auf das Stift-Symbol für Details wie Mindesthaltbarkeit, Preis, Nährwerte, Notizen und Foto.",
                "Schritt 4: Wechsle im oberen Menü zwischen Karten-, Kachel-, Regal-, Kalender- und Board-Ansicht.",
                "Schritt 5: Nutze die Schnellsuche oder Kategorie-Filter für sofortigen Überblick."
            ),
            faqs = listOf(
                FAQItem("Was bedeutet der Mindestbestand?", "Wird der Mindestbestand unterschritten, weist FoodRadar darauf hin und schlägt einen Nachkauf vor."),
                FAQItem("Kann ich mehrere Artikel gleichzeitig bearbeiten?", "Ja, halte eine Karte länger gedrückt, um die Mehrfachauswahl zu aktivieren.")
            ),
            icon = Icons.Default.Kitchen,
            accentColor = Color(0xFF43A047),
            targetKey = "storage_tiles"
        ),

        // 5. MHD-AMPEL & FRISCHE-TRACKER
        HelpTopic(
            id = "mhd_freshness",
            title = "MHD-Ampel, Haltbarkeit & Verzehrzeiten",
            category = "Vorrat & Frische",
            summary = "Die visuelle MHD-Ampel warnt rechtzeitig vor Ablauf und berechnet geöffnete Packungen präzise nach.",
            detailedSteps = listOf(
                "Schritt 1: FoodRadar schätzt oder liest das Mindesthaltbarkeitsdatum beim Erfassen automatisch ein.",
                "Schritt 2: Die Ampel signalisiert Dringlichkeit: Grün = frisch, Gelb = bald verbrauchen, Rot = abgelaufen.",
                "Schritt 3: Markiere Packungen als 'Geöffnet', um den Kurzzeit-Timer (z. B. 3 Tage für Milch) zu starten.",
                "Schritt 4: In den Einstellungen legst du mit den Stepper-Schiebereglern deine Vorwarnzeit (1–14 Tage) fest.",
                "Schritt 5: Tägliche Morgen-Benachrichtigungen erinnern dich zuverlässig an kritische Lebensmittel."
            ),
            faqs = listOf(
                FAQItem("Ist ein Produkt nach Ablauf des MHD sofort verdorben?", "Nein! Die Ampel dient als Orientierung, damit du Lebensmittel vor dem Wegwerfen prüfst."),
                FAQItem("Wie ändere ich die Frischezeit nach Anbruch?", "In den Einstellungen unter 'Vorrat & Haltbarkeit' mit dem Schieberegler 'Haltbarkeit nach Anbruch'.")
            ),
            icon = Icons.Default.Warning,
            accentColor = Color(0xFFFB8C00),
            targetKey = "expiry_filter"
        ),

        // 6. EINKAUFSLISTE & BUDGET
        HelpTopic(
            id = "shopping_list",
            title = "Intelligente Einkaufsliste & Budget-Warnung",
            category = "Sparen & Rezepte",
            summary = "Plane deine Einkäufe mit automatischer Preissumme, Budget-Obergrenze und automatischer Bereinigung.",
            detailedSteps = listOf(
                "Schritt 1: Wechsle in der unteren Navigationsleiste auf den Tab 'Einkauf'.",
                "Schritt 2: Füge Artikel manuell hinzu oder übernimm sie direkt aus ablaufenden Vorräten oder Angeboten.",
                "Schritt 3: Die App summiert geschätzte Preise und warnt, falls dein Monats-Budget überschritten wird.",
                "Schritt 4: Hake Artikel während deines Einkaufs im Supermarkt bequem mit einem Klick ab.",
                "Schritt 5: Tippe auf 'In Vorrat einräumen' – abgehakte Artikel werden mit aktiver Auto-Bereinigung sofort aufgeräumt."
            ),
            faqs = listOf(
                FAQItem("Wie aktiviere ich die automatische Bereinigung?", "In den Einstellungen unter 'Automatisierung & KI' den Schalter 'Einkaufsliste auto-bereinigen' aktivieren."),
                FAQItem("Wo stelle ich mein Budget-Limit ein?", "Unter 'Budget & Ausgaben' in den Einstellungen den gewünschten Euro-Betrag hinterlegen.")
            ),
            icon = Icons.Default.ShoppingCart,
            accentColor = Color(0xFF00ACC1),
            targetKey = "shopping_tab"
        ),

        // 7. ESSENSPLANER & CHEFKOCH
        HelpTopic(
            id = "meal_planner",
            title = "Essensplaner, Rezept-Roulette & Chefkoch",
            category = "Sparen & Rezepte",
            summary = "Plane Mahlzeiten, koche gezielt mit vorhandenen Vorräten und lass dich vom Rezept-Roulette inspirieren.",
            detailedSteps = listOf(
                "Schritt 1: Öffne den Tab 'Plan' in der unteren Leiste.",
                "Schritt 2: Teile deine Gerichte flexibel auf Frühstück, Mittagessen und Abendessen auf.",
                "Schritt 3: Starte das 'Rezept-Roulette' für spontane Ideen aus Zutaten, die du bereits im Kühlschrank hast.",
                "Schritt 4: Wähle Zutaten aus und tippe auf 'Chefkoch Rezepte', um passende Kochanleitungen zu öffnen.",
                "Schritt 5: Fehlende Zutaten lassen sich mit einem Fingertipp direkt auf deine Einkaufsliste setzen."
            ),
            faqs = listOf(
                FAQItem("Werden ablaufende Lebensmittel bevorzugt?", "Ja, das Rezept-Roulette schlägt vorrangig Zutaten vor, deren Mindesthaltbarkeit bald endet."),
                FAQItem("Kann ich eigene Notizen zu Gerichten speichern?", "Ja, jedes Rezept im Planer kann mit Portionsgrößen und individuellen Notizen versehen werden.")
            ),
            icon = Icons.Default.Restaurant,
            accentColor = Color(0xFFE53935),
            targetKey = "plan_tab"
        ),

        // 8. STATISTIKEN & NACHHALTIGKEIT
        HelpTopic(
            id = "statistics_sustainability",
            title = "Statistiken, Nachhaltigkeit & Kostenkontrolle",
            category = "Statistik & Smarthome",
            summary = "Analysiere dein Konsumverhalten, minimiere Abfälle und spare bares Geld mit übersichtlichen Diagrammen.",
            detailedSteps = listOf(
                "Schritt 1: Wechsle in der unteren Navigationsleiste auf den Tab 'Statistik'.",
                "Schritt 2: Wähle den Auswertungszeitraum: Woche, Monat, Jahr oder Gesamtlaufzeit.",
                "Schritt 3: Sieh die genaue Quote verbrauchter vs. weggeworfener Artikel sowie deinen Nachhaltigkeits-Score.",
                "Schritt 4: Die Kosten-Prognose zeigt dir den finanziellen Wert geretteter und weggeworfener Lebensmittel.",
                "Schritt 5: Über 'Bericht teilen' exportierst du deinen persönlichen Haushaltsbericht."
            ),
            faqs = listOf(
                FAQItem("Wie werden 'Verbraucht' und 'Müll' gebucht?", "Über die Buttons oder Wischgesten: Rechts wischen = Verbraucht, Links wischen = Müll."),
                FAQItem("Welche Warengruppen verderben am häufigsten?", "Das Warengruppen-Diagramm schlüsselt exakt auf, wo das meiste Sparpotenzial liegt.")
            ),
            icon = Icons.Default.BarChart,
            accentColor = Color(0xFF3949AB),
            targetKey = "stats_tab"
        ),

        // 9. BLUETOOTH-KÜCHENWAAGEN (BLE)
        HelpTopic(
            id = "bluetooth_scale",
            title = "Bluetooth-Küchenwaagen & Sensoren (BLE)",
            category = "Statistik & Smarthome",
            summary = "Kopple smarte Bluetooth-Küchenwaagen, um Füllstände und Gramm-Mengen ohne Eintippen exakt zu erfassen.",
            detailedSteps = listOf(
                "Schritt 1: Schalte deine kompatible Bluetooth-Küchenwaage ein.",
                "Schritt 2: Tippe im Artikel-Editor oder Plus-Menü auf das Waagen- bzw. Sensor-Symbol.",
                "Schritt 3: Die App koppelt sich per Bluetooth Low Energy (BLE) automatisch mit der Küchenwaage.",
                "Schritt 4: Stelle die Packung oder Schüssel auf die Waage – das Gewicht wird in Echtzeit übernommen.",
                "Schritt 5: Speichere den Artikel, um den exakten Restbestand in Gramm oder Kilogramm zu führen."
            ),
            faqs = listOf(
                FAQItem("Welche Waagen werden unterstützt?", "Alle Bluetooth-Küchenwaagen mit Standard-GATT-Weight-Profile."),
                FAQItem("Wozu benötigt die App Standortrechte bei Bluetooth?", "Unter Android ist die Standort-/Nearby-Berechtigung systemseitig für den BLE-Scan erforderlich; dein GPS-Standort wird dafür nicht ausgelesen.")
            ),
            icon = Icons.Default.Sensors,
            accentColor = Color(0xFF5E35B1),
            targetKey = "scale_btn"
        ),

        // 10. VERPACKUNGSEINHEITEN VERWALTEN
        HelpTopic(
            id = "units_management",
            title = "Verpackungseinheiten & Einheitenverwaltung",
            category = "Einstellungen & Sicherheit",
            summary = "Ergänze Standardeinheiten flexibel um eigene Verpackungsgrößen wie Sack, Kiste, Karton oder Bund.",
            detailedSteps = listOf(
                "Schritt 1: Öffne die 'Einstellungen' über das Zahnrad oben rechts.",
                "Schritt 2: Scrolle zur Karte 'Verpackungseinheiten'.",
                "Schritt 3: Standard-Einheiten (Stk., g, kg, ml, L, Packung) sind dauerhaft hinterlegt.",
                "Schritt 4: Gib im Textfeld eine neue Einheit ein (z. B. 'Karton', 'Sack', 'Bund', 'Glas') und tippe auf 'Neu'.",
                "Schritt 5: Die Einheit steht ab sofort überall im Artikel-Editor und beim Kassenbon-Scan zur Verfügung."
            ),
            faqs = listOf(
                FAQItem("Wie lösche ich eine eigene Einheit wieder?", "Tippe auf das rote X auf dem entsprechenden Einheiten-Chip in den Einstellungen."),
                FAQItem("Was passiert mit Artikeln, die gelöschte Einheiten nutzen?", "Bestehende Artikel behalten ihre Einheit unverändert; sie wird lediglich nicht mehr als Vorschlag angeboten.")
            ),
            icon = Icons.Default.Inventory,
            accentColor = Color(0xFF2E7D32),
            targetKey = "units_card"
        ),

        // 11. DATENSCHUTZ, OFFLINE-KI & BACKUPS
        HelpTopic(
            id = "privacy_offline_security",
            title = "Datenschutz, Offline-KI & Backups",
            category = "Einstellungen & Sicherheit",
            summary = "100 % Privatsphäre: Vollständige On-Device Datenhaltung, Offline-KI-Zwang und sichere JSON-Backups.",
            detailedSteps = listOf(
                "Schritt 1: Alle Vorräte, Kassenbons und Einstellungen verbleiben lokal in deiner Room-Datenbank auf dem Smartphone.",
                "Schritt 2: Aktiviere in den Einstellungen 'Offline-KI-Zwang', damit weder Texte noch Bilder externe Server kontaktieren.",
                "Schritt 3: Erstelle regelmäßige Sicherungen über 'Backup exportieren' (JSON-Datei im internen Speicher).",
                "Schritt 4: Unter 'Datenverwaltung' kannst du den gelernten Kassenbon-Wortschatz jederzeit einsehen oder komplett zurücksetzen."
            ),
            faqs = listOf(
                FAQItem("Werden meine Daten mit Dritten geteilt?", "Nein, niemals! FoodRadar arbeitet ohne Werbe-Tracker und ohne Datenverkauf."),
                FAQItem("Kann ich meine Daten auf ein neues Smartphone mitnehmen?", "Ja, erstelle ein Backup als JSON-Datei und wähle auf dem neuen Smartphone 'Backup importieren'.")
            ),
            icon = Icons.Default.Security,
            accentColor = Color(0xFFC2185B),
            targetKey = "security_card"
        ),

        // 12. WISCHGESTEN & PERSONALISIERUNG
        HelpTopic(
            id = "gestures_and_design",
            title = "Wischgesten, Stepper & Glasmorphism",
            category = "Einstellungen & Sicherheit",
            summary = "Passe die App an deinen Geschmack an: Halbtransparenter Plus-Button, Wischgesten und Stepper-Regler.",
            detailedSteps = listOf(
                "Schritt 1: Wische eine Artikelkarte nach rechts für 'Verbraucht' oder nach links für 'Müll'.",
                "Schritt 2: Wische nach oben für 'Favorit' oder nach unten für 'Geöffnet'.",
                "Schritt 3: Der transparente Glasmorphism-Plus-Button erlaubt dir freie Sicht auf darunterliegende Listenelemente beim Scrollen.",
                "Schritt 4: In den Einstellungen kannst du die Karten-Abrundung mit den neuen Stepper-Buttons (+ / -) stufenlos anpassen.",
                "Schritt 5: Wähle aus 15 individuellen Favoriten-Symbolen (Stern, Herz, Krone, Flamme, Diamant u.v.m.)."
            ),
            faqs = listOf(
                FAQItem("Was bewirkt der Kompaktmodus?", "Er verkleinert die Innenabstände der Produktkarten, sodass mehr Artikel gleichzeitig auf den Bildschirm passen."),
                FAQItem("Warum reagieren die neuen Schieberegler so präzise?", "Sie kombinieren stufenloses Schieben mit taktilen Stepper-Buttons für exaktes Einstellen auf den Punkt.")
            ),
            icon = Icons.Default.Swipe,
            accentColor = Color(0xFF7B1FA2),
            targetKey = "gestures_card"
        )
    )

    val onboardingSteps: List<OnboardingStep> = listOf(
        OnboardingStep(
            id = "welcome",
            title = "Willkommen bei FoodRadar 🍏!",
            description = "Dein intelligenter All-in-One Begleiter für Vorrat, Mindesthaltbarkeit, Angebote und mühelose Kassenbon-Erfassung.",
            icon = Icons.Default.Sensors
        ),
        OnboardingStep(
            id = "scan",
            title = "Kassenbon- & Barcode-Scan",
            description = "Scanne Belege per Kamera, PDF oder Galerie. Die KI erkennt Artikel, Preise und Einheiten automatisch.",
            targetKey = "scan_btn",
            icon = Icons.Default.ReceiptLong
        ),
        OnboardingStep(
            id = "deals",
            title = "Angebots-Radar & Watchlist",
            description = "Füge Lieblingsartikel hinzu. Sobald Kaufland, Netto, REWE, Lidl oder Edeka ein Angebot haben, führt ein Klick direkt zum Prospekt.",
            targetKey = "watchlist_btn",
            icon = Icons.Default.LocalOffer
        ),
        OnboardingStep(
            id = "fridge",
            title = "Vorratsfilter & MHD-Ampel",
            description = "Filtere nach Lagerort (Kühlschrank, Vorrat, Gefrierfach) und behalte ablaufende Lebensmittel per Farb-Ampel im Blick.",
            targetKey = "storage_tiles",
            icon = Icons.Default.Kitchen
        ),
        OnboardingStep(
            id = "gestures",
            title = "Schnelle Wischgesten",
            description = "Wische Karten nach rechts für 'Verbraucht', links für 'Müll' oder nach oben für 'Favorit'. Vollständig konfigurierbar!",
            targetKey = "item_card",
            icon = Icons.Default.Swipe
        )
    )

    fun searchHelp(query: String, selectedCategory: String = "Alle"): List<HelpTopic> {
        val categoryFiltered = if (selectedCategory == "Alle") {
            topics
        } else {
            topics.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }

        if (query.isBlank()) return categoryFiltered
        val q = query.trim().lowercase()
        return categoryFiltered.filter { topic ->
            topic.title.lowercase().contains(q) ||
            topic.summary.lowercase().contains(q) ||
            topic.category.lowercase().contains(q) ||
            topic.detailedSteps.any { it.lowercase().contains(q) } ||
            topic.faqs.any { it.question.lowercase().contains(q) || it.answer.lowercase().contains(q) }
        }
    }
}
