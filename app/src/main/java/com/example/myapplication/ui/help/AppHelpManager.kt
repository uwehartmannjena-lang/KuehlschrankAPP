package com.example.myapplication.ui.help

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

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
    val targetKey: String? = null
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
