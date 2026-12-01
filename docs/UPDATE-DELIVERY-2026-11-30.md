# Rotam 3.7.0 (70) — teslim ve doğrulama

> 1 Aralık güncellemesi: 3.7.1/71 kuruldu. Aşağıda bekleyen olarak geçen10 eski kayıt artık kullanıcının seçtiği telefon sürümleriyle uzlaştırıldı; canlı bulutta10/10 eşleşti. Yeni kart, Hedefler sekmesi ve ortak ses girişi için [güncel kayıt](UPDATE-2026-12-01.md).

30 Kasım 2026. Mevcut çalışma ağacı korundu; eski GitHub sürümüne dönülmedi. Commit veya push yapılmadı.

## Kurulum

- Android release 3.7.0/70 bağlı Samsung telefona mevcut `com.rota.app` üstüne kuruldu. Uygulama kaldırılmadı, kişisel veriler temizlenmedi.
- APK: `dist/Rotam-3.7.0.apk`, Mac İndirilenler ve telefon Download klasörü.
- Mac 3.7.0/70 `/Applications/Rotam.app` içine kuruldu. Mevcut kimlik, Keychain ve kayıtlar korundu.
- Xcode yeni geliştirme profilini aldı. Geçerlilik: 7 Aralık 2026 22:17:49 UTC. Bu Personal Team geliştirme dağıtımıdır; kalıcı/noter onaylı dağıtım değildir. Süre sonunda yeniden sağlama/derleme gerekir.
- Son uygulamalar normal hesapla açıldı; özel test verisi kullanıcı hesabına aktarılmadı.

## Tamamlanan akışlar

- Bugün hedef kartı: büyük miktar çemberi, içeride oran ve birim, daha büyük kıvrımlı yol, gerçek ilerleme noktasında marka rengine uyan konum iğnesi, katmanlı gündüz şeftali geçişi. Çember/yol aynı değerden beslenir; geri alma ters yönde işler. Gece görünümü korunur.
- Mac ikonundaki R büyütüldü. Kaynak ve derlenmiş ikon incelendi.
- Hızlı Rotam AI: yıldızın solunda aynı yükseklikte ses/yazı alanı, üstte büyütme, gönderince alanın üzerinde taslak ve onay. Başarılı onaydan önce kayıt yok; gönderme tam sayfayı kendiliğinden açmaz. Uzun basış yazıyı açar. Büyütmede metin/taslak korunur. Yeni tam Plan Ekle girişi temiz başlar.
- Mikrofon seviyesi gerçek ölçümden gelir. Sistem konuşma oturumunu bitirdiğinde açık kullanıcı oturumu yeniden dinlemeye geçer; erken sessizlik hatası kaldırıldı. Kapatma, arka plan ve hesap değişimi dinlemeyi sonlandırır. İzin yoksa yazı kullanılabilir.
- Kitap hedefi: toplam miktar, şu anki konum, günlük miktar. Örneğin 1040/780/20 tek bağlı günlük rutin üretir. Tekrar kaydetme ikinci rutin üretmez. Bugün 40 sayfa isteği var olan bugünkü örneği değiştirir, gelecekteki 20 korunur. Hedefi tekrar düzenlemek bugüne özel 40 değişikliğini ezmez.
- İlk konum `startingAmount`, günlük kural `dailyTarget`, bugüne özel değişiklik `goalDailyOverride` ile saklanır. Geçmiş katkılar yeniden yorumlanmaz. Gerçek ilerleme kayıtları kimlikle tek kez sayılır. Hedef bitince gelecek otomatik tekrarlar görünüm ve hatırlatmalarda dinlenir; ham geçmiş silinmez. Geri alma tekrarları geri getirir.
- Hedef AI girişi; sade manuel miktar alanları; düzenlenebilir, sabit listeyle sınırlanmayan kategori. Gecikmiş öneri kullanıcının yeni başlığını/seçimini ezmez. Yaygın özel kategoriler anlamlı simgeye sahiptir; kaydedilen kategoriler arama filtrelerinde görünür.
- Hatırlatma kartında eksene bağlı, sınırlı ve dirençli sürükleme; sağ yeşil, sol kırmızı, aşağı amber ve çöp kutusu. Android renkleri güçlendirildi, yön etiketi kart hareketinde kaybolmaz. Dar ekran/büyük yazıda düğmeler alt alta; Yapmadım bölünmez. Aşağı hareket onay ister; miktar hedefinde sağ hareket gerçek miktarı sorar. Başarısız kayıt aynı karta döner.
- Kompakt erteleme ve kaydırmalı saat/dakika seçimi şu anki saatle açılır. Mac'te saatsiz plana açıkça seçilen saatin kaydedilmemesi ayrıca düzeltildi. Kimlik, hedef bağlantısı ve mevcut süre korunur.
- Verilerim uzun çakışma dökümü yerine kısa durum ve isteğe bağlı inceleme gösterir. Mac zorunlu inceleme penceresi kaldırıldı. Ayarlar simgeleri tek çizgi dilindedir.
- Sorun bildir gerçek geliştirici gelen kutusuna bağlıdır. Geliştirici hesabında Ayarlar üzerinden raporlar okunur. E-posta gönderildiği iddia edilmez.

## Otomatik eşitleme ve kalan eski veriler

Bağımsız alanlar üç yönlü birleştirilir. Aynı rutin örneğinin yalnız oluşturulma zamanı farklıysa güvenli biçimde uzlaştırılır. Aynı yanıtın yalnız kayıt zamanı farklıysa her iki denetim olayı korunarak aynı sonuç birleştirilir. Farklı miktarlar, farklı tamamlanma yanıtları veya farklı odak geçmişleri bu yolla birleştirilmez.

Gerçek çakışmalar başka kayıtların kuyruğunu durdurmaz: bulutta çakışmalı kaydın bulut sürümü, cihazda cihaz sürümü korunurken ilgisiz geçerli kayıtlar eşitlenir. Bu kayıtların eski ortak tabanı ayrıca tutulur. Revision karşılaştırması ve yerel atomik karşılaştırma korunmuştur. İnceleme kayıt bazındadır; eski ekrandaki seçim güncel kayıtların üzerine uygulanamaz.

**Gerçek cihaz doğrulaması:** Mac'te yalnız deneme amacıyla bir plan oluşturuldu. Telefona ayarlardaki eşitlemeye basılmadan geldi. Telefonda tamamlandı; Mac'te aynı kimlik tamamlandı oldu. Deneme planı Mac'ten geri alınabilir silmeyle kaldırıldı; canlı bulut kopyası ve son Mac ana ekranında kaybolduğu doğrulandı. Kullanıcının başka planlarına sonuç verilmedi.

Telefonun eski çakışmaları 13'ten 10'a düştü. Yedek ve canlı bulutun yalnız yerel karşılaştırmasında kalan 10 fark doğrulandı:

- 2 kayıtta odak süresi/oturum ve yanıt geçmişi farklı.
- 1 kayıtta yanıt geçmişi farklı.
- 2 kayıtta tamamlanma, yapılmama veya silinme kararı farklı.
- 5 kayıtta silinmiş/gizlenmiş durum ile mevcut örnek farklı.

Bu kararlar rastgele değiştirilmedi. Kullanıcıdan eski kayıtlar için telefon veya Mac sürümünü seçmesi istendi; yanıt bekleniyor. Bu 10 kayıt tamamen uzlaştırıldı denemez. Yeni kayıtların iki yönlü otomatik eşitlemesi buna rağmen canlı cihazda geçti. Uzlaştırma öncesi telefon yedeği telefon Download klasörüne alındı; özel karşılaştırma dosyaları yalnız Git dışındaki yerel çalışma alanında tutuldu.

## Güvenlik ve canlı rapor kutusu

- Geliştirici raporlarını okuma yetkisi doğrulanmış tek geliştirici UID'sine Firestore kurallarında sınırlandı. Bu yetki planlara veya hafızaya erişim vermez. İstemci rol, alıcı veya sahip alanı gönderemez. Rapor güncelleme/silme kapalı; boyut ve bir dakikalık gönderme kuralı korunur.
- Rapor collection-group indeksi canlıya taşındı ve READY olduğu okundu. Normal Mac hesabıyla canlı gelen kutusunda geçmiş raporların açıldığı doğrulandı. Kişisel hesaplardan yeni sahte rapor gönderilmedi; gönderme/okuma/diğer hesaba ret sentetik emülatör testlerinde doğrulandı.
- Rapor taslağı hesap değişiminde temizlenir; eski dinleyici yeni hesabın ekranına yazamaz. Android başarısız istekte kimlik korunur, başarılı gönderimden sonraki gerçek yeni rapor yeni kimlik alır.
- APK ve Mac paketi son güvenlik taramasında bilinen parola, özel imza dosyası, PEM anahtarı veya App Check test belirteci içermedi. APK üretim kimliğinde ve debuggable değil; Mac codesign doğrulaması geçti.
- **Devam eden yayın riski:** Önceki incelemede tespit edilen Android imza anahtarının eski herkese açık Git geçmişindeki sızıntısı bu turda döndürülmedi. Güncelleme uyumluluğu için mevcut sertifika korundu. Güvenli anahtar geçişi/imza soyu, ilgili Firebase SHA kayıtları ve eski Git geçmişi temizliği hâlâ ayrıca gerekir. Ayrıntı: [önceki güvenlik raporu](SECURITY-REVIEW-2026-11-28.md). Paket taramasının geçmesi tarihsel sızıntının giderildiği anlamına gelmez.
- Firebase AI Auth/App Check korumaları test için gevşetilmedi. Bu turda yeni bir web/ödeme/çerez akışı eklenmedi; bu akışlara özgü CSRF/CORS/ödeme maddeleri uygulanabilir değil.

## Doğrulama sonuçları

| Katman | Sonuç |
|---|---|
| Android birim | 145 test, 0 hata/başarısızlık |
| Android lint ve release | Başarılı |
| Swift veri/iş kuralı | 67 test, 0 hata/başarısızlık |
| Mac Catalyst son derleme | Başarılı, imzalı ve kurulu |
| Bağlı Samsung arayüz | 14 akış + 3 yön testi = 17 test, başarılı |
| Firestore kuralları, demo ortam | 23 test, başarılı |
| Gerçek Android ve Mac Firebase SDK, demo ortam | İki istemci de başarılı |
| Canlı kişisel hesap, iki cihaz | Yeni plan ve tamamlanma iki yönde otomatik geçti |
| Canlı geliştirici kutusu | Önceden gönderilmiş raporlar açıldı |
| Son APK/Mac paket taraması | Paketlenmiş gizli değer bulgusu yok; imza doğrulandı |

Fiziksel Android testleri: 87/240 üzerine 7, geri alma, tamamlanma; büyük yazı ve dar form; kitap hedefi; hızlı AI yazı/büyütme/taslak onayı/bugünkü40; mikrofon reddinde yazı; miktarlı kart; kayıt hatasında yeniden deneme; üç yön/iptal/silme onayı; kompakt kaydırmalı erteleme. Testler ayrı `.uitest` paketinde ve sentetik kayıtlarda çalıştırıldı. İlk başlatmada yanlış test sınıfı adı yüzünden keşif hatası oldu; doğru sınıflarla tam 14 test ve ayrı 3 yön testi tekrar çalıştırılıp geçti.

Android gündüz büyük yazı 94/240 ve gece 240/240 gerçek test görüntüleri incelendi. Mac normal hesapta gündüz/gece hedef yolu incelendi; tema önceki gündüz seçimine döndürüldü. Önceki özel Mac test oturumunda 780/1040, bugün40/yarın20, hızlı bar onayı, büyütmede metin koruma, yeni girişin boş olması ve7 sayfa sonucu native uygulamada görüldü.

Gerçek Android/Mac SDK testi yalnız demo Auth/Firestore kullandı: Mac yayınladı, Android aynı7 kaydını iki kez işledi ve7 kaldı, Mac ayrı13 ekledi ve20 oldu, Android geri aldı ve7 oldu. Oturum kapalı/başka hesap/eski revision reddi geçti. İki bağımsız geçerli kayıt yanlışlıkla birleştirilmedi.

## Gerçekten doğrulanmayanlar

- Uzun gerçek konuşmada mikrofonun saatlerce dinlemesi ve farklı gürültü koşulları. Oturum yeniden başlatma kodu ve izin reddi test edildi; insan sesiyle uzun oturum ölçülmedi.
- Bu turda her AI modeli/ses için canlı üretim isteği yapılmadı; taslak ve yerel hedef ayarlama UI/iş kuralı test edildi. Canlı AI gecikmesinin her koşulda aynı olduğu söylenemez.
- Dar Mac penceresini gerçek işletim sistemi üzerinde yeniden boyutlandırma denemesi boyutu değiştirmedi; dar Mac görsel kontrolü tamamlandı sayılmadı. Büyük yazı/dar Android kontrolü gerçek telefonda geçti.
- Redmi Note 10S bu tur bağlı değildi; o cihazın üreticiye özgü arka plan/bildirim davranışı doğrulanmadı.
- Eski10 çakışmalı kişisel kaydın son sürümü kullanıcı seçimi bekliyor. Mevcut kitap hedefindeki eski kayıtlar tahminle780'e çevrilmedi; sade düzenleyici gerçek konumu açıkça girmeyi destekliyor.

Çalışma günlüğü: [29 Kasım kayıtları](UPDATE-WORKLOG-2026-11-29.md). Son yerel kanıtlar `.toolchain/nov30-*` altında; özel değerler ve ham kullanıcı kayıtları rapora eklenmedi.
