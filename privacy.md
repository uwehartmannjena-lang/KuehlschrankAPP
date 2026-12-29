# Datenschutzerklärung & Haftungsausschluss (Disclaimer) – FridgeSave

**Stand:** 29.12.2026  
**Verantwortlicher Entwickler:**  
Uwe Hartmann  
fridgeapp.support@gmail.com

---

## 1. Datenschutzerklärung (DSGVO)

### Grundsatz: Lokale Datenspeicherung (Offline-First)
Der Schutz deiner Daten steht bei **FridgeSave** an erster Stelle. Alle von dir erfassten Vorräte, Einkaufslisten, Kassenbon-Daten und Einstellungen werden **ausschließlich lokal auf deinem Smartphone** gespeichert. Es findet keine Übertragung deiner persönlichen Vorratslisten an einen Server des Entwicklers statt.

### Kamera- & Dateizugriff (Kassenbon- und Barcode-Scan)
* **Kamera:** Wird ausschließlich auf deinen ausdrücklichen Wunsch genutzt, um Barcodes, Mindesthaltbarkeitsdaten (MHD) oder Kassenbons zu scannen.
* **PDF- & Bild-Import:** Eingelesene Kassenbons werden lokal auf dem Gerät ausgewertet; temporäre Cache-Dateien werden nach dem Import automatisch gelöscht.

### Optionaler E-Mail-Abruf (Kassenbons per E-Mail)
Sofern du den automatischen Abruf digitaler Kassenbons über dein eigenes E-Mail-Postfach (IMAP) einrichtest, werden deine Zugangsdaten ausschließlich verschlüsselt lokal auf deinem Gerät gespeichert. Die App verbindet sich direkt mit deinem E-Mail-Anbieter, um Kassenbon-Anhänge auszulesen.

### Abruf externer Produkt-, Nährwert-, KI- & Angebotsdaten
* **Open-Facts-Datenbanken (ODbL):** Beim Scannen eines Barcodes, bei der Produktsuche oder beim Nachladen von Produktdaten/-bildern kann die App sequenziell Anfragen an die offenen, kostenlosen Datenbanken **Open Food Facts**, **Open Products Facts**, **Open Beauty Facts** und **Open Pet Food Facts** senden. Dabei werden ausschließlich der gescannte Barcode bzw. Suchbegriff sowie ein technischer App-Header (`FridgeSave-Android/1.0`) übermittelt – keine persönlichen Nutzerdaten.
* **USDA FoodData Central (CC0):** Bei der Freitextsuche nach unverpackten Grundlebensmitteln ohne Barcode kann ergänzend eine Abfrage an die öffentliche Nährwertdatenbank **USDA FoodData Central** (U.S. Department of Agriculture) erfolgen, sofern lokal und in Open Food Facts kein passender Treffer vorliegt. Es werden keine personenbezogenen Daten übermittelt.
* **KI-Auswertung (Google Gemini / Gemini Nano):** Zur optionalen Verbesserung von Kassenbon-Ergebnissen oder Rezeptvorschlägen nutzt FridgeSave bevorzugt das lokale On-Device-Modell **Gemini Nano** (ML Kit GenAI / AICore direkt auf dem Gerät ohne Cloud-Übertragung). Nur wenn du ausdrücklich einen eigenen **Google Gemini**-API-Key in den Einstellungen hinterlegst und die Online-KI aktivierst, werden der jeweilige Kassenbon-Text bzw. deine Rezeptanfrage direkt an die Google Gemini API übermittelt.
* **Regionale Prospekte & Angebote:** Wenn du im Angebotsradar nach Wochenangeboten suchst oder auf ein Prospekt tippst, wird deine eingegebene oder grob ermittelte Postleitzahl (PLZ) an den jeweiligen Prospekt- oder Händlerinformationsdienst übergeben, um regionale Angebote anzuzeigen.
* **Lebensmittelwarnungen:** Zur Anzeige offizieller Produktrückrufe ruft die App öffentliche Warnmeldungen des Bundesamtes für Verbraucherschutz und Lebensmittelsicherheit (BVL / lebensmittelwarnung.de) ab.

### In-App-Käufe & Testphase
Während der geschlossenen Testphase ist die Nutzung kostenlos. Spätere Abonnements oder Käufe werden ausschließlich über die offizielle Zahlungsabwicklung von **Google Play Billing** abgewickelt. Der Entwickler erhält keinen Zugriff auf deine Zahlungsdaten.

### Deine Rechte
Da alle App-Daten lokal auf deinem Gerät liegen, kannst du diese jederzeit durch Löschen einzelner Einträge, Zurücksetzen der App-Daten oder Deinstallation der App vollständig entfernen. Bei Fragen zum Datenschutz erreichst du uns unter der oben genannten E-Mail-Adresse.

---

## 2. Haftungsausschluss (Disclaimer) & Nutzungsbedingungen

* **Unverbindliche Alltagshilfe:** FridgeSave dient ausschließlich als organisatorische Unterstützung für deinen Haushalt.
* **Keine Garantie auf Erkennungs- & MHD-Daten:** Die automatische Texterkennung (OCR) von Kassenbons, die Zuordnung von Produkten, Nährwerten, Inhaltsstoffen (INCI), Preisen sowie berechnete Mindesthaltbarkeitsdaten (MHD) erfolgen ohne Gewähr. Bitte prüfe Lebensmittel vor dem Verzehr stets eigenständig durch Sehen, Riechen und Schmecken auf ihre Genießbarkeit.
* **Angebote & Preise:** Im Angebotsradar angezeigte Preise und Verfügbarkeiten stammen von externen Prospektquellen und sind unverbindlich. Maßgeblich sind immer die Preise im jeweiligen Markt.
* **Markenhinweis:** Genannte Supermarkt- und Markennamen dienen ausschließlich der Beschreibung der Kompatibilität mit Kassenbons und Prospekten und sind Eigentum der jeweiligen Rechteinhaber.
