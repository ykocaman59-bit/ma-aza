UYGULAMA EKLEMEK (kod degistirmeden)
GitHub'da apps.json dosyasini ac, "apps" listesine yeni bir blok ekle:

{
  "name": "Uygulama adi",
  "packageName": "APK'nin gercek paket adi",
  "version": "APK'nin versionName degeri",
  "size": "12 MB",
  "category": "Oyun / Araclar / ...",
  "description": "Kisa aciklama",
  "changelog": "Yenilikler (istege bagli)",
  "iconUrl": "https://.../ikon.png   (istege bagli)",
  "screenshots": ["https://.../1.png", "https://.../2.png"],   (istege bagli)
  "apkUrl": "https://github.com/KULLANICI/REPO/releases/download/etiket/dosya.apk",
  "sha256": "APK dosyasinin SHA-256 degeri"
}

Bloklarin arasina virgul koy, son blokta virgul olmasin.
Zorunlu alanlar: name, packageName, version, apkUrl, sha256. Digerleri bos birakilabilir.
