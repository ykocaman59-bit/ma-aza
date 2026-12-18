KURULUM
1) Android Studio ile "Magaza" klasorunu ac (Gradle sync'i bekle).
2) apps.json dosyasini bir yere yukle (ornegin GitHub reposu) ve Store.kt icindeki
   CATALOG_URL'yi o adresle degistir. Sadece sen bu dosyayi duzenledigin icin
   sadece sen uygulama ekleyebilirsin.
3) APK'larini HTTPS ile erisilebilir bir yere koy (GitHub Releases olur).
4) Her APK icin hash al:  sha256sum dosya.apk  (Windows: certutil -hashfile dosya.apk SHA256)
   ve apps.json'daki "sha256" alanina yaz.
5) Build > Build APK(s) ile magazanin kendi APK'sini uret.

NOT: apps.json'daki "packageName" APK'nin gercek paket adiyla ayni olmali,
"version" ise APK'nin versionName degeriyle ayni olmali (Yuklu/Guncelle kontrolu icin).
