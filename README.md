# WA-Archiv

Kleine Android-App, die eingehende WhatsApp-Nachrichten (Text) aus den Benachrichtigungen
mitliest und lokal auf dem Handy speichert. Löscht jemand eine Nachricht „für alle“,
bleibt deine Kopie in dieser App erhalten.

## Bauen

1. Android Studio öffnen → **Open** → den Ordner `WaArchiv` wählen.
2. Warten, bis der Gradle-Sync fertig ist (Android Studio lädt Gradle und die SDK-Teile selbst nach;
   falls es ein Upgrade der Plugin-Versionen vorschlägt, kannst du es annehmen).
3. Handy per USB anschließen (Entwickleroptionen + USB-Debugging aktiv) und auf **Run ▶** klicken,
   oder unter *Build → Build APK(s)* eine APK erzeugen und aufs Handy kopieren.

## Einrichten auf dem Handy

1. App „WA-Archiv“ öffnen und **Benachrichtigungszugriff öffnen** tippen, dann WA-Archiv aktivieren.
2. **Android 13 und neuer, bei per APK installierter App:** Ist der Schalter ausgegraut, einmal
   *Einstellungen → Apps → WA-Archiv → ⋮ (oben rechts) → Eingeschränkte Einstellungen zulassen*
   wählen und danach den Zugriff erneut aktivieren.
3. **Akku-Optimierung prüfen** tippen und WA-Archiv auf „Nicht optimieren“ / „Unbeschränkt“ stellen,
   sonst beendet Android den Dienst im Hintergrund. Bei manchen Herstellern (Xiaomi, Huawei,
   Samsung, OnePlus) gibt es zusätzlich einen Autostart- bzw. Hintergrund-Schalter.
4. In WhatsApp müssen Benachrichtigungen für die Chats aktiv sein (nicht stummgeschaltet,
   Inhalt in Benachrichtigungen nicht ausgeblendet).

## Bedienung

- Startseite: Liste aller gespeicherten Chats. Antippen öffnet den Verlauf.
- Suchfeld: durchsucht alle gespeicherten Nachrichten.
- Chat lange gedrückt halten: Chat aus dem Archiv löschen.
- Rot markierte Einträge („⚠ vermutlich gelöscht“): WhatsApp hat danach den Hinweis
  „Diese Nachricht wurde gelöscht“ gemeldet. Die Zuordnung ist eine Vermutung
  (gleicher Zeitstempel, sonst letzte Nachricht dieses Absenders).

## Grenzen

- Gespeichert wird nur, was als Benachrichtigung ankam und nicht verschwand, bevor die App es
  lesen konnte. Ist der Chat gerade offen, gibt es meist keine Benachrichtigung.
- Nur Text. Bilder, Sprachnachrichten, Videos und Dokumente werden nicht gesichert.
- Nachrichten, die vor der Installation gelöscht wurden, gibt es nicht.
- Die Daten liegen nur in der App-Datenbank auf dem Gerät (`allowBackup=false`, kein Cloud-Backup).
  Wird die App deinstalliert, sind sie weg.
- WhatsApp kann das Benachrichtigungsformat ändern; dann muss `WaListenerService.kt` angepasst werden.
- Nicht getestet auf einem echten Gerät: Das Projekt wurde hier nicht kompiliert.

## Datenschutz

Nur für den eigenen Gebrauch auf deinem eigenen Handy gedacht. Die gespeicherten Inhalte stammen
von anderen Personen; leite sie nicht weiter und veröffentliche sie nicht.
