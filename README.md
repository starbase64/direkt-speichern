# Direkt speichern

[English instructions](#english-instructions)

Android-App ab Android 10. Bei deutscher Systemsprache heißt die App „Direkt speichern“, sonst „Save to Downloads“. Über **Teilen → Direkt speichern** eine Datei oder einen direkten Download-Link auswählen. Die App speichert die Datei in Downloads und bestätigt den Dateinamen. Mit **Öffnen** kannst du die gespeicherte Kopie direkt ansehen. In Apps mit einer „Öffnen mit“-Auswahl lässt sich Direkt speichern auch dort auswählen.

[Signierte APK herunterladen](https://github.com/starbase64/direkt-speichern/releases/download/v1.2/Direkt-speichern-1.2.apk)

## Selbst bauen

Mit JDK 17, Android SDK 35 und Gradle 8.9 im Projektordner `gradle assembleDebug` ausführen.

## English instructions

[Download the signed APK](https://github.com/starbase64/direkt-speichern/releases/download/v1.2/Direkt-speichern-1.2.apk) and open it on a device running Android 10 or later to install the app. The interface uses German on German-language devices and English by default.

To save a file or a direct download link, tap **Share** in the app you’re using and select **Save to Downloads**. If Android shows an **Open with** menu when you tap a link, you can select **Save to Downloads** there too.

When the download finishes, the app displays the saved filename. Tap **Open** to view the saved copy. You’ll find the file in **Downloads**.

### Build from source

With JDK 17, Android SDK 35 and Gradle 8.9 installed, run `gradle assembleDebug` from the project directory.
