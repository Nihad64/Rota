# Rotam 3.6 — güvenlik ve teslim doğrulaması

28 Kasım 2026. Çalışma `feature/rotam-3-redesign` dalındaki mevcut dosyalardan sürdürüldü. Kullanıcı değişiklikleri geri alınmadı; commit, push veya Git geçmişi yeniden yazımı yapılmadı. Bu belge bir sızma testi sertifikası değildir.

## Tamamlanan ürün akışları

- Bugün: kalıcı öne çıkan hedef, gerçek birimli ilerleme, hedef ayrıntısına erişim ve sıradaki eylem. Planlanmamış yol haritası günün planlarına eklenmez. Planlar, rutinler ve yarın ayrı bölümlerdedir.
- Yol kartı: Android gündüz `#F5D5B7`, Mac `#E9C9AC`. Koyu tema korunur. Çember, yol ve işaret aynı ilerleme değerini ve kısa geçişi kullanır; geri alma geriye işler. Sayfa açılışı sıfırdan dolum başlatmaz. Hareket azaltma tercihi uygulanır.
- Hatırlatma: sağ Yaptım, sol Yapmadım, aşağı onay isteyen Sil; baskın eksen, sınırlı direnç ve dönüş. Miktar gereken hedefte tamamlandı hareketi miktar girişini açar. Düğme alternatifleri ve büyük yazıda dikey yerleşim vardır.
- Hızlı AI: yıldızdan açılan bar, mikrofon seviyesine bağlı çizgiler, uzun basıp Yaz, klavye alternatifi, metni koruyarak büyütme. Taslak onaylanmadan plan yazılmaz. Plan/Rutin konuşmaları ve öneri kimlikleri hesaba ve giriş türüne göre ayrı saklanır. Ses başlangıcı taslak yüklemesini bekler; kapatma/arka plan geçişi dinlemeyi durdurur.
- Serbest, düzenlenebilir Türkçe kategori; çevrimdışı Okuma/Almanca gibi anlamlı öneriler; gecikmiş yanıt elle seçilen kategoriyi değiştiremez. Rutinlerde gerçekten bağlı hedef satırı, Ayarlar'da tutarlı çizgi simgeleri.

## Gerçek hizmet yolları

Android Credential Manager ve Mac GoogleSignIn, Firebase Auth oturumu oluşturur. İki uygulama Firestore `users/{uid}/sync/snapshot` ile ayrı `preferences/snapshot` belgelerini SDK transaction'larıyla kullanır. Canlı veritabanı Standard/europe-west3'tür.

AI çağrıları doğrudan Firebase AI Logic'e gider. Depodaki eski callable backend ve onun günlük kotası bu yolu kapsamamaktadır. Backend testinin geçmesi, doğrudan istemci AI yolunun sınırlandığı anlamına gelmez.

Sorun bildirimi kullanıcı onayıyla özel Firestore `bugReports` belgesine gider; istemci e-posta alıcısı belirleyemez. Bu incelemede gerçek sorun bildirimi gönderilmedi.

## Veri geçişi

Önceki Hedefler çalışmasının Room 4→5 geçişi, `GOAL_STEP`/`GOAL_LOG` kayıtları, plan–hedef kimlikleri ve v5 yedek biçimi kullanıldı; bu turda yeni bir Room sürümüne geçilmedi. Mac aynı taşınabilir kayıt sözleşmesini okur. Bulut belgesinin dış `schema=1` ve revision sözleşmesi korundu. Eski hedef başlığındaki sayı otomatik sayfa miktarına çevrilmedi; geçmiş ve plan bağlantıları yerinde kaldı.

Bu turdaki yerel geçiş, özel taslakların hesap ve Plan/Rutin türüne göre ayrılmasıdır. Android eski manuel taslak/şablon tercihlerini ilk açılışta o anki sahip için bir kez kopyalar ve eski değerleri silmez. Eski yalnız metin AI taslakları okunur; yeni konuşma biçimi öneri kimliklerini ve onay durumunu da saklar. Bozuk veya daha yeni bir kayıt sessizce atılıp kısmi bir eşitleme/yedek uygulanmaz; mevcut veri korunup işlem reddedilir.

## Güvenlik düzeltmeleri ve kanıt

| Alan | Yapılan iş | Doğrulama / sınır |
|---|---|---|
| Hesap izolasyonu | İlk Google hesabı yerel veri kümesini sahiplenir. Oturum kapalı/farklı hesapta özel ekran, widget, bildirim ve veri eylemleri kilitlenir. AI taslakları, manuel taslaklar ve ses önbelleği hesapla ayrılır. | İki dilde hesap sınırı testleri. Bu sürüm tek korunan yerel veri kümesini kullanır; hesap değişince eski veri yeni hesaba aktarılmaz. Gerçek hesaptan çıkış yapılarak kişisel oturum bozulmadı. |
| Sunucu yetkisi | Sahip dışındaki okuma/yazma reddedilir. Sabit dış alanlar, türler, boyutlar, server timestamp ve revision +1 uygulanır. | 22 sentetik Firestore emülatör testi. Yayımlanan kurallar yeniden okunarak yerel kaynakla aynı bulundu. |
| Paket içeriği | İçe almadan önce alan/tür, JSON derinliği, boyut, kimlik, tarih, sahiplik ve kayıt bağlantıları doğrulanır. | Android/Swift olumsuz testleri. Gzip paketinin içi Firestore Rules tarafından açılamaz; içerik doğrulaması istemcidedir. Sahip kendi hesabına bozuk paket yazabilir; istemci bunu yerel kaydın üstüne uygulamaz. Sunucuda içerik doğrulaması için doğrulayan bir sunucuya veri sözleşmesi geçişi gerekir. |
| Tekrar / eşzamanlılık | Sabit katkı kimliği bir kez sayılır. Geri alınan kaydın gecikmiş tekrarı canlandırılmaz. Ayrı kimlikler ayrı katkıdır. Seri onayı mevcut örnekleri sıfırlamaz. | İki dilde tekrar, 7+13/geri alma, dönem ve eski kayıt testleri; revision CAS emülatör testleri. Gerçek kullanıcıya ait eski 9 eşitleme çakışmasında otomatik taraf seçilmedi. |
| AI erişimi | Canlı `firebaseAuthRequired=false` bulundu ve true yapıldı. Mevcut App Check ENFORCED korundu. Üretim sınırı 100'den 30 istek/kullanıcı/bölge/dakikaya indirildi ve yeniden okundu. Yerel kategori/burst sınırı, yanıt/girdi boyutu ve yapılandırılmış taslak doğrulaması eklendi. | Canlı geçerli App Check + oturumsuz ve geçersiz Auth çağrıları 401. Oturumsuz + App Check'siz çağrı da 401; bu son test tek başına App Check'i bağımsız ispatlamaz. Kişisel oturumla olumlu AI üretimi bu incelemede yapılmadı. |
| Gizlilik / log | Paylaşım tercihi bağlamı ve kategori isteğini sınırlar; geç yanıt hesap sınırını aşamaz. Ürün yolları plan/ses/not/token içeriği loglamaz. | Kaynak ve paket taraması. Firebase SDK'nın geliştirme günlükleri üretim kanıtı sayılmaz. Telemetry NONE korundu. |
| Sorun bildir | 1–4000 karakter mesaj, sürüm ve server zamanı; başka alan yok. Atomik makbuz, sabit tekrar kimliği ve sunucuda 60 saniye sınırı. İstemciden rapor okuma/değiştirme/silme kapalı. | Geçerli, fazla alanlı, yetkisiz, zaman sahteciliği ve kota emülatör testleri. Eski raporlama istemcilerinin yeni kurala uyması için uygulama güncellemesi gerekir. |
| Yedek | Biçim/boyut/derinlik/bağlantı kontrolü işlemden önce; yabancı hesap hafızası reddedilir. Veritabanı transaction'ı ve geri dönüş kopyası korunur. | Hatalı yedeğin mevcut Android verisini silmediği test edildi. Swift kayıt deposu ve yedek sözleşmesi testleri geçti. |
| Bağımlılık | Geçişli Guava 32.1.3-android açığı için 33.7.2-android kısıtı eklendi. | Gerçek release çözümlemesinde 33.7.2 doğrulandı. OSV: 222 Maven koordinatı + 16 Swift commit sorgusunda bulgu yok. npm üretim audit: 0. Bu taramalar bilinmeyen açık bulunmadığı garantisi değildir. |

Firebase istemci API anahtarları bir servis hesabı özel anahtarı değildir. İki anahtarda Firebase API allowlist'i var ve doğrudan `generativelanguage` hedefi yok. Android/iOS uygulama kısıtlama nesneleri boş bulundu; sertifika/bundle bazlı güçlü anahtar kısıtlaması doğrulanmış gibi raporlanmaz. Hizmet erişim sınırı Auth, App Check ve Firestore kurallarıdır.

## Açık kritik bulgu: Android imza kimliği

Sızıntının konumu: `aea9c4ec9d8fcfe217cf6ab5acd0e117193f998d` commit’indeki `.github/workflows/build-apk.yml` ve tarihsel `app/build.gradle` sürümleri. Eski public Git geçmişindeki workflow, base64 imzalama deposunu içeriyor; eski Gradle sürümlerinde onu açan parolalar var. Tarihsel depo bytes'ları mevcut imzalama deposuyla aynı bulundu. Değerler bu rapora veya araç çıktısına yazılmadı.

Geçmişten anahtarı geri çıkaran CI davranışı kaldırıldı. PR'lara üretim sırrı verilmez; yalnız güvenilir manuel CI secret'ı kullanılabilir. Emülatör CI'ı artık geçmişteki imzalı APK'ya bağımlı değildir. Güncel paketlerde özel anahtar/parola bulunmaması, geçmişte sızmış imza kimliğini güvenli yapmaz.

Yapılması gerekenler:

1. Play App Signing kullanımı ve mevcut dağıtım kanalı belirlenmeli; yeni özel anahtar güvenli ortamda üretilmeli.
2. Mevcut kurulum ve veriyi koruyan Play anahtar yükseltmesi veya Android v3 imza geçmişi oluşturulmalı. Doğrudan imza değiştirmek mevcut APK üzerine kurulumu bozabilir.
3. Yeni sertifikanın SHA değerleri Google giriş ve App Check/Play Integrity yapılandırmalarına eklenmeli; gerçek mevcut kurulum üstüne yükseltme ve AI/giriş denenmeli.
4. Sonra eski anahtarın bulut yetkisi kapatılmalı, Git geçmişi koordineli temizlenmeli ve ilgili CI secret'ları yenilenmeli. Keystore parolasını değiştirmek dışarıdaki özel anahtarı iptal etmez.

Bu oturumda imza kimliği sessizce değiştirilmedi. Bu anahtarla imzalanan sahte bir güncelleme, kullanıcı tarafından kurulursa mevcut uygulama verisine ve oturumuna erişebilir. Bu nedenle Android paketi geniş dağıtım için güvenlik onayı almış sayılmaz.

## Uygulanmayan / ayrı tutulan kontroller

- Native aktif akışlarda çerez oturumu, ödeme veya tarayıcı formu yok; CSRF, ödeme ve web güvenlik başlıkları bu yollara uygulanmaz. Eski backend'in kimlik/App Check kontrolleri ayrıca incelendi; istemci koruması olarak sayılmadı.
- iOS dağıtımı kapsam dışıdır; paylaşılan veri sözleşmesi ve eski okuyucu korumaları korunur. Var olan eski hedeflerden başlıktaki sayıyla otomatik miktar türetilmez.
- Gerçek kullanıcı hesapları arasındaki canlı veri/çatışma testi, kişisel kayıtlara sentetik test yazmak için kullanılmadı. Eski çakışmalar korunur.
- Mac yerel kurulum geliştirme imzasıdır; App Store/noter onaylı kalıcı dağıtım değildir. Mevcut geliştirme profilinin son kullanımı 29 Kasım 2026 21:43:31 UTC'dir; yenilenmesi gerekir.

## Kaynaklar

Auth gerekliliği ve istemci istek sınırı için [Firebase AI Logic Auth](https://firebase.google.com/docs/ai-logic/auth-mode) ve [kotalar](https://firebase.google.com/docs/ai-logic/quotas); bağımlılık düzeltmesi için [Guava güvenlik duyurusu](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94).

## Test düzeneğinde giderilen başlangıç hatası

SDK kontrat testindeki sentetik `GOOGLE_APP_ID` biçimi geçersizdi. LLDB Objective-C exception breakpoint'i, ilk hatanın `FIRApp.addAppToAppDictionary` içinde atıldığını gösterdi. SwiftUI görevinden geçen bu yakalanmamış Objective-C hatasının ardından görülen MainActor/EXC_BAD_ACCESS izleri asıl nedeni saklıyordu. Test kimliği geçerli sentetik biçime düzeltildi. Gerçek uygulamanın Firebase kimliği bu değer değildi; optimize derlemeyi veya üretim korumalarını kapatmak çözüm olarak kullanılmadı. Test, mevcut geliştirme imzasıyla doğrulanan ayrı bir kopya, yalnız demo Firebase uygulamaları ve geçici veri dizini kullanır. Kurulu uygulamanın hesap/veri kümesi kullanılmaz. Yerel Firestore emülatörü için SSL kapatma yalnız bu sabit localhost/demo test yolundadır; canlı bağlantının TLS koruması değiştirilmez.

Benzer izlerin yanıltıcı olabileceği Swift ekibinin [inceleme açıklamasında](https://github.com/swiftlang/swift/issues/86083) da belirtiliyor; buradaki neden dışarıdan tahmin edilmedi, debugger ile doğrudan görüldü.

## Son teslim ve test sonuçları

**3.6.0 / 69**, mevcut kimlik ve veriler korunarak `/Applications/Rotam.app` ve bağlı Samsung'a kuruldu. Mac'in Hakkında ekranında 3.6.0 görüldü; Bugün ekranına geri dönüldü. Android paket yöneticisi 69/3.6.0 ve çalışan ana etkinliği doğruladı. İzole UI test paketleri kaldırıldı; ana uygulama kaldırılmadı. Yerel önizleme sunucuları ve emülatörler durduruldu, test için açılan ADB yönlendirmeleri geri alındı.

APK [İndirilenler'de](../../../../Downloads/Rotam-3.6.0.apk), çalışma ağacında `dist/Rotam-3.6.0.apk` ve telefonun `Download/Rotam-3.6.0.apk` konumunda. Üç kopyanın SHA-256'sı aynı:

`8644439f1f01f21f6716fbbc983d503b31235cbd130cf4cff747d783a95b7f9f`

| Ortam | Sonuç |
|---|---|
| Android yerel | 140 birim testi geçti. `lintDebug` hatasız; mevcut uyarılar sıfırlanmış sayılmıyor. Release APK derlendi, debuggable değil, debug ağ yapılandırması içermiyor. |
| Swift yerel | 62 test geçti; hedef geçmişi, birimli ilerleme, tekrar/geri alma, dönemler, eski kayıtlar ve veri sınırları dahil. |
| Firestore emülatörü | 22 kural testi geçti: oturumsuz/diğer hesap erişimi, alan/tür/boyut, server zamanı, eski revision ve rapor kotası. |
| Samsung gerçek cihaz, izole uygulama | 14 ayrı UI senaryosu geçti (12'lik temel grup ve son 6'lık Bugün grubu; dört ortak senaryo tekrarlandı). 320 dp / %150–160 yazı, açık/koyu görünüm, 87→94, 7+13 ve geri alma, %100, başlıkla hedef→ilk adım→Bugün, ayrı birimler, sağ/sol/aşağı/çapraz/kısa hareket, silme onayı, miktar isteyen sağ hareket, başarısız kayıttan sonra tekrar, mikrofonun OS iznini reddedip yazma ve AI büyütme dahil. |
| Mac gerçek uygulama | Optimize Catalyst derlemesi ve imza doğrulaması geçti. CUA ile iki tema, gerçek 87→94 ve geri alma, AI yazı→büyütme, çevrimdışı kategori/elle seçim koruması, kısa/çapraz/aşağı iptal/sağ/sol kart hareketleri doğrulandı. Yeni kurulumda Google hesabı ve kayıtlar yerinde; Hakkında 3.6.0 ve Bugün ekranı görüldü. OS Mikrofon ayarında Rotam izni geçici kapatıldı, uygulama yeniden açıldı: uyarı ve düzenlenebilir yazı girişi çalıştı, çökmedi. Deneme metni silindi, önceki açık izin yeniden açılıp uygulama tekrar başlatıldı. |
| Gerçek Android + Mac SDK'ları, yalnız yerel demo | Ortak kontrat geçti. Native SDK revision 1'i yazdı; Android Room/SyncEngine aynı `same-seven` işlemini iki kez işleyip 7'de kaldı; Mac tekrarı yine 7'de tuttu, bağımsız 13 ekledi; Android 20'yi ve tamamlanmayı gördü, 13'ü geri aldı; Mac 7 ve PARTIAL sonucunu gördü. Android gerçek SDK'sında eski CAS, başka kullanıcı ve çıkış sonrası erişim reddedildi. Kişisel hesap/veri kullanılmadı. |
| Canlı Firebase | Auth zorunluluğu ve 30/dakika kotası okundu; App Check ENFORCED; olumsuz AI çağrıları 401. Yayımlanmış kural kaynağı yerelle birebir aynı. Canlı kişisel hesaba sentetik ilerleme yazılmadı; bu sonuç emülatör kontratından ayrı tutulur. |
| Paket / bağımlılık | Teslim edilen APK ve imzalı Mac paketi bilinen özel anahtar/parola ve kayıtlı App Check test sırrı için tarandı: paket bulgusu yok. 222 Android koordinatı + 16 Swift commit OSV sorgusunda bulgu yok; backend üretim npm audit 0. |

### Gerçekten doğrulanmayanlar

- Mac pencere daraltma görüldü; tam 760 pt sınırı ve bütün ekran okuyucu akışları otomasyonla ölçülmedi. Android dar ekran/büyük yazı gerçek Compose düzeninde doğrulandı.
- Gerçek iki kişisel cihazın eski 9 çatışmasının çözümü ve canlı hesaplar arası çıkış/giriş turu yapılmadı; veri tarafı seçilmedi. İki SDK sözleşmesi sentetik sahipler üzerinde geçti.
- Canlı AI'da geçerli Auth + eksik App Check durumunu bağımsız olarak çalıştırmadım; canlı enforcement ayarı okundu. Gerçek Google hesaplarını test için oluşturmadım ve üretim korumalarını gevşetmedim.
- Mac dağıtım profilinin yenilenmesi, App Store/noter dağıtımı ve sızmış Android imza anahtarının koordineli yenilenmesi bu teslimle tamamlanmış değildir. Yukarıdaki kritik bulgu açık kalır.

Tekrar çalıştırma başlangıçları: `bash scripts/with-android.sh ./gradlew testDebugUnitTest lintDebug assembleRelease`, `cd ios && swift test`, `bash scripts/mac/build-development.sh`, `tests/firestore/test_rules.py` (yalnız demo emülatör), `tests/security/run_two_client_contract.py` (Auth+Firestore demo emülatör ve önceden kurulu izole Android test paketi), `tests/security/verify_delivery.py`.
