# Mobile Phone Proxy · Mobilfunk-Proxy
[Mobile-Phone-Proxy-1.5.1.apk](https://github.com/starbase64/direkt-speichern/releases/download/proxy-v1.5.1/Mobile-Phone-Proxy-1.5.1.apk)

Android 12+. HTTP/CONNECT auf Port 8888, ausgehende Verbindungen und DNS ausschließlich über Mobilfunk. Logexport nach Downloads. Ab Version 1.4 prüft die App beim Öffnen über Mobilfunk auf neue Versionen. Nach erfolgreicher Prüfung frühestens sechs Stunden später erneut. Download und Installation werden vom Benutzer bestätigt.

Android 12+. Cellular-only HTTP/CONNECT proxy, port 8888, with Downloads log export. On launch the app checks update.json over cellular. An available update opens the signed APK download in your browser when you confirm. Android verifies the installed app signature.

Based on [stepanic/mobile-phone-proxy](https://github.com/stepanic/mobile-phone-proxy) (MIT). This branch contains the cellular patches, tests, update checker and compressed signed release. The activity calls GitHubUpdate.check(this) after super.onCreate(). The signing key is held privately. Certificate SHA-256: fcaef59cc2c1680a5d44525d0cd54d574a8e1f0a1b0fe58d834c530bc11b79a8.

Future releases: sign with the same key and increment the Android versionCode. Publish the release tag proxy-vVERSION with the asset Mobile-Phone-Proxy-VERSION.apk before updating update.json.

Ab 1.5 merkt sich der Proxy Start, Port und expliziten Stopp. Nach dem Wechsel von 1.4 einmal starten. From 1.5 onward an enabled proxy resumes after an in-place update.
