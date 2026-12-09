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

## Bearbeitete Nachrichten

Aktualisiert WhatsApp die Benachrichtigung einer Nachricht, weil sie bearbeitet wurde
(gleicher Absender, gleicher Zeitstempel, neuer Text), zeigt WA-Archiv sie mit „✎ bearbeitet“,
dem aktuellen Text („Jetzt:“) und den früheren Fassungen („Vorher:“, „Davor:“). Die Suche
findet auch Text aus früheren Fassungen.

- Das klappt nur, solange die Benachrichtigung der Nachricht noch angezeigt wird und WhatsApp
  sie bei einer Bearbeitung neu aufbaut. Wurde sie schon weggewischt oder ist der Chat offen,
  merkt die App von der Bearbeitung nichts.
- Nicht auf einem echten Gerät getestet; ob WhatsApp bei Bearbeitungen die Benachrichtigung
  wirklich aktualisiert, hängt von der WhatsApp-Version ab.

## Bilder

Die App kopiert Bilder, die WhatsApp auf dein Handy lädt (Ordner „WhatsApp Images“, nicht „Sent“),
in ihren privaten Speicher. Zu sehen unter **Gespeicherte Bilder anzeigen** (antippen = groß,
lange drücken = aus dem Archiv löschen).

- Beim ersten Start fragt die App nach dem Bildzugriff. Wähle **Alle zulassen**
  (nicht „Ausgewählte Fotos“), sonst sieht die App die WhatsApp-Bilder nicht.
- Gesichert werden nur Bilder, die nach der Einrichtung neu hinzukommen und tatsächlich
  heruntergeladen wurden. Ist in WhatsApp der automatische Download für Fotos aus
  (*Einstellungen → Speicher und Daten → Automatischer Download*), gibt es erst eine Datei,
  wenn du das Bild öffnest.
- In WhatsApp muss **Medien-Sichtbarkeit** an sein (*Einstellungen → Chats → Medien-Sichtbarkeit*),
  sonst erscheinen die Bilder nicht in der Galerie und die App findet sie nicht.
- Einmal-Ansicht-Bilder, Videos, Sprachnachrichten und Dokumente werden nicht gesichert.
- Die Bilder sind nicht einem Chat zugeordnet, sondern nur nach Uhrzeit sortiert.

## Update einspielen

Die App wird mit einer festen Signatur gebaut (`app/debug.keystore`). Neue Versionen lassen sich
dadurch einfach über die installierte App drüberinstallieren, ohne dass gespeicherte Daten verloren gehen.
Hinweis: Eine Version, die noch mit einer zufälligen Signatur gebaut wurde, muss vor dem Umstieg
**einmalig deinstalliert** werden.

## Grenzen

- Gespeichert wird nur, was als Benachrichtigung ankam und nicht verschwand, bevor die App es
  lesen konnte. Ist der Chat gerade offen, gibt es meist keine Benachrichtigung.
- Nachrichten werden nur als Text gesichert (Bilder siehe oben); Sprachnachrichten, Videos
  und Dokumente nicht.
- Nachrichten, die vor der Installation gelöscht wurden, gibt es nicht.
- Die Daten liegen nur in der App-Datenbank auf dem Gerät (`allowBackup=false`, kein Cloud-Backup).
  Wird die App deinstalliert, sind sie weg.
- WhatsApp kann das Benachrichtigungsformat ändern; dann muss `WaListenerService.kt` angepasst werden.
- Nicht getestet auf einem echten Gerät: Das Projekt wurde hier nicht kompiliert.

## Datenschutz

Nur für den eigenen Gebrauch auf deinem eigenen Handy gedacht. Die gespeicherten Inhalte stammen
von anderen Personen; leite sie nicht weiter und veröffentliche sie nicht.
