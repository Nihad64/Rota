# Rotam — çalışma notları

- Proje sahibi kod yazmıyor; açıklamalar sade Türkçe olmalı.
- Android ve Mac davranışı aynı olmalı: bir platformda yapılan her UI/ses/hareket/hatırlatma değişikliği diğerine de uygulanır.
- Derleme: `bash scripts/with-android.sh ./gradlew testDebugUnitTest lintDebug assembleRelease` (`--offline` kullanma). Swift: `cd ios && swift test`.
- Telefon: `.toolchain/android-sdk/platform-tools/adb`, paketler `--user 0`. Teslim: son APK telefonda `/sdcard/Download` ve Mac `~/Downloads`.
- Gizli dosyalar (`rotam-stable.jks`, `local.properties`) asla depoya, rapora veya log'a girmez.
