# Rotam 3.5 — devam günlüğü

26 Kasım tarihli yeni notlar önceki renk paletinin ve ilk sürüm kapsamının yerine geçer. Mevcut çalışma ağacındaki diğer değişiklikler korunuyor. Android üretim kimliği `com.rota.app`, Mac `com.nihadmehdiyev.rotam.mac.development` olarak kalır. Veriler silinmez.

## Önceden tamamlanan ve korunacak temel

- Room 4 → 5: hedef ayrıntıları ve taşınabilir adım/katkı defteri. Eski sayaçlardan miktar çıkarılmaz.
- Gerçek miktar, kısmi plan, kayıt düzeltme/geri alma, adım → Bugün, dönem geçmişi, çevrimdışı birleşme.
- Aynı rutin içinde birden fazla saat; her saate bağımsız alarm ve işaretleme.
- AI takip mesajında taslak bağlamı, son teslim tarihi ayrımı ve sınırlı bekleme.
- Önceki kontrol: Swift 40 test; Android birim testleri; Samsung'da 4 yalıtılmış UI/arka plan alarm testi. Yeni değişiklikler sonrası yeniden doğrulanacak.

## Yeni çalışma sırası

1. Kimlik/imza ve mevcut kurulumları doğrula; yalnız bu oturumun yalıtılmış test kurulumlarını kaldır; veri içeren eski uygulamayı kaldırma.
2. Nötr gündüz/gece tokenları, sistem teması, mobil yerleşim; Mac'in çalışan yerleşimini koru.
3. Hiyerarşik hedefler, bağımlılıklar, çoklu hedef bağlantıları; başlıkla ve onaylı AI taslağıyla oluşturma.
4. Odak/durum, kapasiteye uygun sıradaki adım, engel ve başarı ölçütleri; açıklanabilir ilerleme; isteğe bağlı haftalık değerlendirme.
5. Geçiş, eşitleme, offline ve gerçek cihaz doğrulaması; aynı kimliğin üzerine kurulum, APK teslimi.

## Dikkat

Telefondaki ikinci kurulum `com.rota.app.uitest` ve test çalıştırıcısıdır; kişisel hesap/veriye erişmeyen önceki doğrulama ortamıdır. Yeni test adı açıkça “Rotam Test” yapılır, teslimden önce kaldırılır. Mac'te çalışan test paketi de üretimle aynı bundle kimliğinin derleme klasöründeki kopyasıdır; yalnız `/Applications/Rotam.app` dağıtılır.

Gerçek Redmi Note 10S bildirim teslimi henüz doğrulanmadı. İki fiziksel cihazdaki son canlı deneme, önceden kalan kullanıcı kaydı çakışmalarında durdu; tamamlanmış gibi raporlanmaz.

## 26 Kasım — yeni kapsamın uygulanması

- Yeni nötr tokenlar: beyaz/açık gri ve doğal koyu gri; turuncu eylem/seçim vurgusu. Küçük metinde kontrast için koyu turuncu kullanılır. Android ve Mac sistem teması seçeneği eklendi.
- Başlıkla hızlı manuel giriş; Android alttan panel. Ayrıntılar isteğe bağlıdır.
- Hiyerarşik hedefler, adım ve hedef bağımlılıklarında döngü/derinlik doğrulaması, odak/öncelik, fikir/tamamlanan/ara verilen/arşiv durumları.
- Adımın tahmini süresi, engeli ve başarı ölçütü. Kapasite ve bir sonraki sabit plana göre alternatif sıradaki adım; saatli planlar taşınmaz.
- Çoklu hedef bağlantısı; kaynak katkılarından türetilen diğer hedef kayıtları, kaynak üzerinden düzeltme/geri alma. Bağlantıyı kaldırma planı ve geçmişi silmez.
- Karma hedef: yol haritası adımını tamamlamak sayfa/para toplamını artırmaz. Proje rutini gerçek dakika/oturum geçmişi tutar; proje yüzdesi uydurulmaz.
- AI hedef taslağı: sağlayıcı şeması + yerel doğrulama, düzenlenebilir hedef/alt hedef/adım/tarih, seçmeli rutin ve yakın takvim kaydı, atomik ve tekrar güvenli onay. Mevcut hedefe onaylı yol haritası ekleme mevcut geçmişi korur.
- Son yedi günün gerçek kayıtları ve isteğe bağlı kısa AI değerlendirmesi.
- Room sürümü 5 olarak kaldı; graf ilişkileri mevcut ayrıntı alanında taşınır. Eşitleme/yedek sözleşmesi 5 oldu; eski okuyucular kayıplı yükleme yapmak yerine sürümü reddeder. Her iki istemcinin güncellenmesi gerekir.

## Gerçek doğrulama sonuçları (kurulum tamamlandı; canlı eşitlemede kullanıcı seçimi bekleniyor)

- Samsung: 3.3.3/66 → 3.5.0/68 `install -r` başarılı, ana paket `com.rota.app` korundu.
- Gerçek Samsung'da 6 yalıtılmış test geçti: 320 dp/büyük yazı başlık→adım→Bugün, karanlık temada 7+13+geri alma, hatırlatma formu, düzenlenebilir AI önizlemesi, aynı planda ayrı sayfa/dakika kaydı ve uygulama arka plandayken dört ayrı alarm ve eylemi.
- Canlı Android AI: dört saatli tek rutin 3,849 sn; kitap hedefi 5,568 sn; birleşik proje hedefi 3,142 sn. İki test geçti, hiçbir taslak onaylanmadı/kaydedilmedi. İlk testte bulunan kitap-rutin doğrulama kısıtı düzeltildi.
- Swift 51 test ve Android 129 birim testi geçti. İki uygulama da derlendi. Ayrı birimlerle çoklu hedef bağlantısı, çapraz hedef adım bağımlılığı, kaynak üzerinden geri alma dahil.
- Gerçek Mac arayüzü: nötr gündüz/gece, başlıkla hedef ve Return ile kayıt, alt hedef oluşturma ve görünmesi doğrulandı. Pencere döşemede küçültüldü; en dar 760 pt sınırı henüz ayrı doğrulanmadı.
- Mac 3.5.0/68 aynı kimlikle kuruldu; Google hesabı, mevcut hedef ve otomatik eşitleme açık. Canlı kitap AI 4,02 sn, alt hedefli proje AI 4,97 sn, kısa haftalık yorum geçerli. Gerçek Mac arayüzünde taslak başlığı değiştirilip kaydedildi; seçilmeyen yol haritası takvime eklenmedi. Sistem teması seçeneği görüldü. APK bilgisayarın İndirilenler ve telefonun Download klasöründe, SHA-256 eşleşiyor. Test paketleri, son salt okunur inceleme tanısından sonra yeniden kaldırıldı; telefonda yalnız ana Rotam kaldı. Eski 3.1 Mac paketi veri klasörlerine dokunmadan gizli derleme arşivine taşındı; Launch Services yalnız kurulu kopyayla yeniden kaydedildi.
- Redmi fiziksel cihazı ve iki farklı fiziksel cihazda yeni graf katkısının canlı buluttan gidip dönüşü doğrulanmadı. Alan testleri, ortak örnek ve çevrimdışı birleşme testleri bunların yerine canlı doğrulama diye raporlanmaz.


## Canlı iki cihaz kontrolü — son durum

- Mac → Samsung → Mac kısmi katkı/geri alma için açıkça başlatılan Debug tanısı eklendi. Normal test çalıştırmasında kişisel hesaba yazmaz; Android için ayrıca `rotamCrossDevice=true` gerekir. Yalnız sabit `verification-goal-20261126-3f725` test ailesine yazabilir.
- İlk tanı örneğinde eksik bırakılan kategori/tamamlanma varsayılanları düzeltildi. Bu test ailesi bulutta geçmişi korunarak silinmiş/geri alınmış duruma getirildi; `cleanupSynced=true`. Kullanıcı kayıtları değiştirilmedi.
- Asıl canlı engel: Android eşitlemesi 9 mevcut kullanıcı kaydı için inceleme bekliyor. Salt okunur tanı bunu doğruladı; hiçbir taraf seçilmedi. Bir Okul kaydı telefonda tamamlanmış, buluttaki Mac kopyasında yapılmamış; başka bir Okul kaydı telefonda yapılmamış, Mac kopyasında silinmiş. Diğerleri hedef dönem tarihi, odak/sonuç geçmişi ve otomatik plan oluşturma zamanı farkları. Yeni test hedefi telefona henüz aktarılmadı. İki cihazın canlı katkı gidiş dönüşü **geçmiş sayılmaz**.
- Kullanıcıya yalnız bu çakışmalarda hangi tarafı esas alacağı soruldu. Cevap gelene kadar otomatik toplu seçim yapılmaz; yeni veya çakışmayan kayıtlar korunur.
- Redmi Note 10S fiziksel bildirim testi ve Mac'in tam 760 pt minimum pencere sınırı ayrıca doğrulanmadı.
- Mac otomatik provizyon güncellemesiyle yeniden derlendi. Personal Team profili halen 29 Kasım 2026 21:43 UTC tarihinde sona eriyor; bu kurulum kalıcı App Store/notarize dağıtım değildir.
- Son APK SHA-256: `c429ebde42be3098361d197cf5b9c1ee92302efbe6bda6e483c56a51062f02b3` (27.569.634 bayt). Bilgisayar ve telefondaki kopyalar eşleşti.

### Devam için

Kullanıcı taraf seçerse yalnız mevcut incelemedeki çakışmaları `SyncCoordinator.resolve(useLocal:)` ile uygula; tüm veri kümesini sıfırlama veya eski yedeği yükleme. Ardından canlı tanıyı tekrar çalıştır. Android komutu `am instrument -w -r -e rotamCrossDevice true -e class com.nihad64.rotam.GoalSyncDeviceTest#actualMacAndAndroidShareGraphPartialRecordsAndUndoAutomatically com.rota.app.test/androidx.test.runner.AndroidJUnitRunner`; Mac `run-local.py -goal-sync-check`. İkisi başarıyla bitince test çalıştırıcısını kaldır ve normal uygulamaları aç. Hiçbir zaman `com.rota.app` verisini temizleme/kaldırma.
