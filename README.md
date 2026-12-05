# Rotam

Kişisel plan, rutin ve hedef uygulaması. Android ve Mac/iPhone aynı Firebase hesabıyla eşitlenir.

| Klasör | İçerik |
| --- | --- |
| `app/` | Android uygulaması (Kotlin, Jetpack Compose) |
| `ios/` | Mac ve iPhone uygulaması (SwiftUI, Mac Catalyst) |
| `firestore.rules` | Bulut verisinin erişim kuralları (her kullanıcı yalnız kendi verisini görür) |
| `scripts/` | Derleme ve kurulum betikleri |
| `docs/` | Hatırlatma, eşitleme ve Mac notları; eski raporlar `docs/arsiv/` içinde |

## Derleme

```bash
# Android: testler + imzalı APK (app/build/outputs/apk/release/)
bash scripts/with-android.sh ./gradlew testDebugUnitTest lintDebug assembleRelease

# Mac: geliştirme paketi + /Applications kurulumu
bash scripts/mac/build-development.sh && bash scripts/mac/install-development.sh

# Ortak çekirdek testleri (Swift)
cd ios && swift test
```

İmza anahtarı (`rotam-stable.jks`) ve şifreleri (`local.properties`) depoda tutulmaz. Örnek: `local.properties.example`.

## Tasarım kuralları

- Mac sürümü referanstır; Android aynı yazı tipi (Manrope), sesler (`rotam_*.wav`) ve hareket dilini kullanır.
- Hareket: `app/.../ui/components/Motion.kt` ve `ios/Rotam/App/Motion.swift` birebir eşleşir.
- Saatsiz planlar her biri için alarm kurmaz; günde en fazla üç sakin özet (09:00, 14:00, 20:30). Ayrıntı: `docs/REMINDER-POLICY.md`.
