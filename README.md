# TTN Drucken / TTN Print

[Mobile-Phone-Proxy-1.20.apk](https://github.com/starbase64/direkt-speichern/releases/download/proxy-v1.20/Mobile-Phone-Proxy-1.20.apk) · [Direkt-speichern-1.6.apk](https://github.com/starbase64/direkt-speichern/releases/download/v1.6/Direkt-speichern-1.6.apk) · [TTN-Drucken-1.13.apk](https://github.com/starbase64/direkt-speichern/releases/download/drucken-v1.13/TTN-Drucken-1.13.apk) · [TTN-Autobatterie-Monitor-3.8.4.apk](https://github.com/starbase64/direkt-speichern/releases/download/autobatterie-v3.8.4/TTN-Autobatterie-Monitor-3.8.4.apk) · [Änderungsprotokoll](CHANGELOG.md)
Android print service for the HP OfficeJet Pro 9120e on Wi-Fi Direct (192.168.223.1), plus a print handler for PDF, pictures, KML and text. Open the app to enable the service, see the installed version and check for updates.

Deutscher Druckdienst für den HP OfficeJet Pro 9120e im Drucker-WLAN. In den Druckeinstellungen TTN Drucken einschalten und im Druckdialog den Eintrag mit „TTN WLAN“ wählen. Bei EPERM die VPN-Routing-Einstellungen für TTN Drucken prüfen.

[APK 1.4](https://github.com/starbase64/direkt-speichern/releases/download/drucken-v1.4/TTN-Drucken-1.4.apk)
### Releases
Build with Gradle 8.9, JDK 17 and Android SDK 35. Keep applicationId de.ttn.drucken, increment versionCode, sign the aligned release APK with the private TTN Drucken key, verify the pinned certificate and publish the versioned release before updating update.json. Keys are kept outside the repository.
