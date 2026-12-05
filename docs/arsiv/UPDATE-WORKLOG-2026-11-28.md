# Rotam — 28 Kasım devam ve güvenlik kaydı

Branch `feature/rotam-3-redesign`; önceki geniş çalışma ağacı korundu. 27 Kasım Bugün/Hedefler değişiklikleri yeniden yazılmadan tamamlanıyor. Eski 9 gerçek kullanıcı çakışması için otomatik taraf seçilmedi.

## Doğrulanan canlı yollar

- Android Credential Manager → Google ID → Firebase Auth; Mac GoogleSignIn → Firebase Auth.
- Her ikisi Firestore `users/{uid}/sync/snapshot` ve ayrı tercihler snapshot'ını SDK/transaction ile kullanıyor. İç paket gzip; sunucu kuralları sahiplik, dış alan/tür/boyut ve revision CAS'ı doğrular; gzip içeriği sunucuda açılmaz, istemcilerde doğrulanır.
- Canlı Firestore Standard / europe-west3. 28 Kasım başlangıcındaki kurallar kaynakla aynıydı.
- AI iki istemcide doğrudan Firebase AI Logic. Eski `backend/rotamAi` callable ve 200/gün kotası bu yolu kapsamıyor.
- Canlı AI `firebaseAuthRequired=false` bulundu (eski doğrulama JSON'u gerçeği yansıtmıyordu). Yalnız bu alan true yapıldı; telemetry NONE kaldı. Geçerli App Check ile oturumsuz ve geçersiz Auth istekleri canlıda 401 UNAUTHENTICATED aldı. Hiçbir taslak kaydedilmedi.
- AI üretim kotası varsayılan 100/dakika/kullanıcı/bölgeydi; 30'a indirildi ve bütün ilgili kota kovalarında 30 olarak yeniden okundu.

## Düzeltmeler

- Bağlı cihaz veri kümesi farklı hesapta veya oturum kapalıyken gösterilmez; yeni hesaba taşınmaz. İlk Google oturumu yerel sahipliği belirler, bulut aktarımı izni ayrıca kalır. Bildirim/widget ve AI yolları da aynı sınırı kullanır.
- Plan/Rutin AI konuşmaları, düzenlenmiş öneri kimlikleri ve onay durumları özel yerel taslakta korunur, hesap ve giriş türüyle ayrılır. Eski metin taslakları okunmaya devam eder.
- Wire tür/alan allowlist'leri ve JSON derinlik sınırı; yedek restore metodu da işlem başlamadan doğrular. Karşı hesaba ait hafıza içe alınmaz.
- Aynı katkı kimliği tekrarında toplama yapılmaz; geri alınmış kaydın gecikmiş tekrarı kaydı canlandırmaz. Aynı olayın iki cihazdaki createdAt farkı bir kez birleşir. Farklı kimlikler ayrı katkıdır.
- Yeni rutin önerileri iki platformda aynı deterministik seri kimliğini kullanır; var olan seri kimlikleri korunur. Mac'te yeniden onaylama tamamlanmış rutin örneğini sıfırlamaz.
- Sorun bildir: mesaj/sürüm dışında alan kabul edilmez; özel rapor, atomik server timestamp makbuzu ve bir dakikalık sunucu sınırı. Raporlar istemcilerce okunamaz; e-posta alıcısı istemciden belirlenmez. Mac'e eksik çalışan form eklendi.
- Sürüklemede direnç, dönüş sırasında yeniden yakalamada süreklilik, mikrofonun gerçek seviye geçmişi ve yıldızdan açılan kısa AI geçişi.

## İmzalama sızıntısı — kritik, henüz iptal edilmiş değildir

Git geçmişindeki eski Android workflow'unda base64 imzalama deposu ve eski Gradle parolaları birlikte var. Geçmişteki depo bytes'ları mevcut `rotam-stable.jks` ile aynı. GitHub deposunun public olduğu anonim metadata isteğiyle doğrulandı. Değerler rapora/loga basılmadı.

Geçmişten anahtarı otomatik çıkaran CI yardımcısı kaldırıldı; yeni yardımcı yalnız güvenilir CI secret'ı kabul eder ve PR üzerinde üretim sırrını reddeder. Bu değişiklik yayımlanmış geçmişi veya eski imza anahtarını iptal etmez. Keystore parolasını değiştirmek de dışarıdaki özel anahtarı geçersiz kılamaz.

Anahtar yenilemede mevcut kurulum/veriyi korumak için Android imza geçmişi (v3 lineage) ve/veya Play App Signing anahtar yükseltmesi planlanmalı; yeni SHA'lar Google giriş/App Check kaydına eklenmeli, yükseltme gerçek kurulum üzerinde doğrulanmalı, sonra eski anahtarın bulut yetkisi kapatılmalı ve Git geçmişi koordineli temizlenmeli. Yeni sertifikaya sessizce geçmek eski APK'ların üzerine kurulumu bozabilir; bu oturumda bu kimlik değişimi yapılmadı. Mevcut Mac imzası ayrı kimliktir.

## Testler (devam ediyor)

- Telefon yeni Bugün akışında üç cihaz testi: geçti (7 sayfa/geri alma/%100, dar/büyük yazı kart ve silme onayı, AI yazı→büyütme).
- Sentetik Auth/Firestore emülatöründe 22 test: geçti; oturumsuz/diğer hesap, alan/tür/boyut, eski revision, özel rapor ve rapor kotası dahil.
- Backend npm audit: 0 bulgu, eski backend testleri geçti; bu backend'in istemci yolunu koruduğu iddia edilmez.
- OSV: 221 Android release koordinatı + 16 Swift revision. Guava 32.1.3-android için GHSA-xxph-c9ww-hj94 bulundu; 33.7.2-android kısıtı eklendi, gerçek release çözümlemesi ve son OSV taraması geçti. Swift commit sorguları tüm ekosistem açıklarını garanti etmez.

Bu dosya işin devam kaydıdır; son teslim sonuçları tamamlanınca güncellenecek.

## Son teslim — 3.6.0 (69)

- Mac `/Applications/Rotam.app` ve Samsung mevcut kurulumun üzerine güncellendi; veri temizleme/kaldırma yapılmadı. APK Mac İndirilenler ve telefon Download klasörüne kopyalandı; hash'ler aynı.
- 140 Android birim testi, 62 Swift testi, 22 Firestore kural testi, 14 ayrı Samsung UI senaryosu ve ortak gerçek Mac/Android SDK emülatör kontratı geçti. Android lint ve release, optimize/imzalı Catalyst derlemesi geçti.
- SDK testinde geçersiz sentetik Google app ID, ad-hoc Keychain erişimi ve yerel emülatöre TLS denemesi ayıklandı; geçerli demo kimliği, mevcut geliştirme imzasının ayrı kopyası ve yalnız localhost'ta düz emülatör bağlantısı ile test tamamlandı. Canlı korumalar kapatılmadı.
- Mac'te 3.6.0 Hakkında ve Bugün ekranı görüldü; hesap/kayıtlar duruyor. Büyük yazıda tamamlanma metni tam genişliğe alındı, bölünme giderildi. Android gerçek izin reddi, başarısız yazıdan sonra kartın geri dönüşü ve miktar isteyen sağ sürükleme de geçti.
- Son paket sırrı taramasında bulgu yok. Bu, tarihsel Android imza anahtarını iptal etmez; kritik yenileme işi ve Mac profilinin 29 Kasım son kullanımı açıkça raporlandı.
- Sentetik test paketleri, yerel önizleme sunucuları ve geçici ADB yönlendirmeleri temizlendi. Gerçek 9 eşitleme çakışmasına taraf seçilmedi.

Ayrıntılı sonuç ve doğrulanmayanlar: [Güvenlik ve teslim raporu](SECURITY-REVIEW-2026-11-28.md).

### Son Mac OS izin kontrolü

Sistem Ayarları'nda Rotam Mikrofon izni başlangıçta açıktı. Geçici kapatılıp OS'nin Çık ve Yeniden Aç eylemi uygulandı. Hızlı AI barı izin reddi uyarısını gösterdi; Yaz ile yerel deneme metni düzenlenebildi. Hiçbir AI isteği/plan onayı yapılmadı; metin temizlendi. İzin önceki açık durumuna getirildi, yeniden başlatıldı ve Bugün ekranı görüldü.
