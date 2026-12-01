# Rotam Mac geliştirme

Rotam, SwiftUI uygulamasını Mac Catalyst ile çalıştırır. Android ile aynı plan,
rutin, hedef ve eşitleme biçimini kullanır. Masaüstü widget ayrı macOS hedefidir.

## Bu Mac’te çalıştırma

Xcode’da Apple hesabı ve geliştirme takımı seçildikten sonra proje kökünde:

```sh
bash scripts/mac/build-development.sh
bash scripts/mac/install-development.sh
```

Çıktı: `dist/mac/Rotam-Development.app`; kurulu uygulama: `/Applications/Rotam.app`.
İlk geliştirme kurulumu için `python3 scripts/mac/run-local.py`, bu Mac’in
Git tarafından yok sayılan yerel App Check kaydını uygulamanın kendi
anahtarlığına aktarır ve uygulamayı Launch Services üzerinden açar. Sonraki
açılışlarda uygulamaya çift tıklamak yeterlidir.
Kayıt paket içine veya kaynak koduna gömülmez. Yeni Mac’te ayrı geliştirme
kaydı gerekir; paketin kopyalanması tek başına bu kurulumu taşımaz.

Derleme açık Rotam uygulamasının üzerine yazmaz. Önce uygulamadan çıkın.
Paket sürümleri Xcode’un `Package.resolved` dosyasında sabittir.
`scripts/mac/sign-development.sh` aynı provizyonlu derlemeye yönlendirir;
yalnız sertifikayla yeniden imzalamak SDK anahtarlık yetkisi için yeterli değildir.

## İmzalama ve uygulama kimliği

Personal Team ile `com.nihadmehdiyev.rotam.mac.development` kimliğinde ayrı,
provizyonlu geliştirme sürümü oluşturulur. Proje üretim ayarlarından üretilen
geçici Xcode projesi `.toolchain/MacProfileCheck` altında tutulur. Bu sürümde
App Sandbox, ağ, mikrofon ve kullanıcının seçtiği dosyalara erişim yetkileri
vardır. Widget paylaşım grubu ve App Attest üretim yetkileri eklenmez.

Bu Mac’te oluşturulan ücretsiz geliştirme profili 29 Kasım 2026’da sona erer;
yeniden derleme Xcode’un profili yenilemesini ister. Bu paket App Store veya
notarize edilmiş genel dağıtım sürümü değildir.

Üretimdeki `com.rota.app` ve `group.com.rota.app` kimlikleri korunmuştur.
Mevcut Personal Team, `com.rota.app` kimliğini kaydedemedi. Üretim/widget
imzası için bu kimliklerin sahibi olan takım gerekir. Üretim yetkileri
[MacSigning](../ios/MacSigning/) altında tutulur. Yerel geliştirme sürümü
widget’ı pakete gömmez ve ortak widget klasörüne yazmaz.

## Google, AI ve eşitleme

Geliştirme sürümü aynı `rotam-nihad64` Firebase projesinde ayrı Apple uygulaması
kullanır. Genel SDK yapılandırması
[GoogleService-MacDevelopment.plist](../ios/Rotam/GoogleService-MacDevelopment.plist)
dosyasındadır; yalnız eşleşen Debug uygulama kimliğinde seçilir.

22 Kasım 2026’da gerçek Google girişi ve App Check korumalı canlı AI isteği
başarılı oldu. “Yarın 14:00’te kitap okuma” isteği 23 Kasım 14:00 başlangıçlı,
bitiş saati olmayan taslak döndürdü. Taslak onaylanmadı ve plan kaydedilmedi.
AI önerileri kullanıcı onaylamadan kaydedilmez.

Uygulama ortamdan geliştirme belirteci verilmeden yeniden açıldı; Google
oturumu korundu ve gerçek SDK tanısı `appCheckVerified: true` döndürdü.

Google girişi plan eşitlemesini kendiliğinden açmaz. Kullanıcı Telefonla eşitle
akışında plan/rutin/hedef/not aktarımını ayrıca onaylar. Tercih eşitlemesi de
ayrı onay ister. Kullanıcı telefonla eşitlemeyi açtı; kurulu Mac uygulamasında planlar görünüyor
ve eşitleme durumu “Planların güncel” olarak doğrulandı.

Yerel App Check kaydı `.toolchain/mac-development-appcheck-registration.json`
dosyasında (0600) ve uygulamanın kendi anahtarlığında saklanır. Release
uygulaması bu Debug sağlayıcısını kullanmaz. Geliştirme tanısı:

```sh
python3 scripts/mac/run-local.py -connection-check
```

Standart çıktıda kimlik doğrulama belirteci içermeyen JSON döner.
`appCheckVerified` yalnız gerçek SDK değişimi başarılıysa true olur.

## Tasarım ve doğrulama

Açık/koyu palet Android’in güncel renkleriyle aynıdır; rota çizimi Android
vektöründen SwiftUI Canvas’a aktarılır. Manrope yazı tipi, geniş ekranda yarın
sütunu, Pazartesi başlangıçlı gün/hafta/ay/yıl takvimi, hedef ilerlemesi,
aralıklı rutinler, alt adımlar ve yerel Google düğmesi uygulanmıştır.

- Xcode 27.2 / Apple Silicon: provizyonlu Mac Catalyst uygulaması derlendi.
- Üretim Mac uygulaması ve macOS widget hedefi, ayrıca ortak iOS Simulator
  ekranları derlendi.
- Ortak alan modeli: 26 test, sıfır hata. Android ile aynı hedef gündem kimliği,
  günlük dönemler, çift kayıt önleme ve tamamlanmış geçmişin korunması dahil.
- Ayrı test verisiyle manuel plan kalıcılığı, takvim, açık/koyu tema, hedef
  oluşturma/ilerleme ve iki günde bir rutin gerçek Mac arayüzünde doğrulandı.
- XCUITest hedefleri derleniyor; önceki ad-hoc test çalıştırıcısını macOS
  reddetti. Otomatik Mac arayüz testinin geçtiği iddia edilmez.
- Mikrofon ve konuşma tanıma, gerçek sesin metne dönüşmesi, kayıt bitirme,
  iptal ve yeniden başlatma kurulu Mac uygulamasında sınandı. Bildirim teslimi
  ve masaüstüne widget ekleme henüz doğrulanmadı.

## İzole arayüz testleri

Debug uygulamasını `-ui-testing` ile başlatmak gerçek Firebase yerine demo
emülatör yapılandırmasını kullanır. `ROTAM_UI_TEST_RUN` bir UUID olduğunda
kayıtlar Application Support/RotamUITests/UUID altında, model tercihleri ayrı
UserDefaults alanında tutulur. Aynı UUID ile yeniden başlatma kalıcılığı sınar.
Bu akış widget verisi yayımlamaz; canlı Google girişi için kullanılmaz.

## Ses düzeltmeleri — 22 Kasım 2026

Swift 6 altında konuşma tanıma izin yanıtı ana aktör dışında çalıştığında oluşan
`_dispatch_assert_queue_fail` çökmesi giderildi. İzin, ses ve tanıma callback’leri
Sendable sınırlarından geçer; iptal edilmiş kayıtların geç yanıtları atılır.
Mac Catalyst ses oturumu kayıt öncesinde etkinleştirilir. Mikrofonun donanım
biçimi doğrulanır; izin veya aygıt sorunu kullanıcıya açıklanır.

Kayıt sırasında seviye, süre, Bitir ve Vazgeç kontrolleri vardır. Bitir, son
kelimelerin dönmesini bekler; yeni kayıt mevcut yazıyı silmez. Gönder, kayıt
sırasında kapalıdır. Konuşma kendiliğinden AI’ya gönderilmez veya plan kaydetmez.

Gemini TTS aynı Firebase projesinde App Check ile çalışır. Kore, Puck ve Aoede
seçenekleri hem AI ekranında hem Ayarlar > Rotam AI ve ses bölümündedir.
23 Kasım düzeltmesinde sistem sesi ve otomatik sistem sesi geçişi kaldırıldı;
hizmet hatasında yeniden deneme açıklaması gösterilir. Okuma ve mikrofon aynı anda çalışmaz. Sesler yalnız sınırlı bellek
önbelleğinde tutulur ve hesap değişince temizlenir.

Canlı Kore ve Puck ses üretimi/oynatımı, sesli isteğin AI’ya
ulaşması ve yanıtın okunması gerçek Mac arayüzünde doğrulandı. Ortam sesiyle
karışabilen konuşma metni kullanıcı tarafından gönderilmeden önce düzenlenebilir.
PCM/WAV dönüştürme, boş/bozuk/uygunsuz ses reddi için iki alan testi eklendi.
iOS Simulator uygulaması ve yerel Xcode test hedefleri de derlendi.

`install-development.sh`, imzayı doğrulayıp Uygulamalar klasörüne kurar. Aynı
kimlikteki eski kurulum varsa `.toolchain/mac-install-backups` altında korunur;
kullanıcı veri klasörlerine dokunulmaz. Farklı kimlikli mevcut uygulama otomatik
olarak değiştirilmez. Normal Mac ses denemeleri kurulu uygulamadan yapılmalıdır;
Terminal’den doğrudan ikili çalıştırmak TCC isteğini editöre bağlayabilir.

Son kurulu sürümde saatsiz kitap okuma isteği, ek saat/yer sorusu sormadan seçili
gün için “Saat yok” taslağı döndürdü. Taslak onaylanmadı. Ses hazırlanırken
mikrofon başlatıldığında okuma durdu ve kayıt açıldı; iptal sonrası metin alanı
tekrar kullanılabilir kaldı. Ses oturumu sahipliği ayarlar ve AI ekranları
arasında da paylaşılır; geç biten bir oynatım yeni mikrofon oturumunu kapatamaz.

## Otomatik eşitleme, etkileşim ve performans — 23 Kasım 2026

Önceden izin verilmiş hesap bağlantısı kalıcıdır. Uygulama açıkken sunucunun
sürüm değişiklikleri canlı dinlenir; yerel değişiklikler 350 ms içinde topluca
aktarılır. Bağlantı geri geldiğinde ve uygulama öne alındığında otomatik kontrol
yapılır. Geçici hatalar 2–60 saniyelik artan aralıklarla yeniden denenir.
Hesap değişiminde eski dinleyici ve bekleyen görevlerin sonuçları reddedilir.
Gerçek veri çakışmaları kullanıcı incelemesi gerektirir; körlemesine üzerine yazılmaz.
Uygulama kapalıyken anlık aktarım iddia edilmez; yeniden açılışta yakalanır.

Normal bağlı ekranında “Şimdi eşitle” yerine otomatik durum ve son eşitleme
zamanı gösterilir. Yalnız hata durumunda elle yeniden deneme seçeneği vardır.
Google profil fotoğrafı Firebase hesabındaki fotoğraf adresinden yüklenir;
fotoğraf yoksa isim baş harfleri gösterilir.

Tüm ortak düğme stillerinde en az 44 pt etkileşim alanı ve açık içerik şekli
vardır. Kenar çubuğunun dolgusu düğmenin içine taşındı; yalnız yazının üstüne
basma zorunluluğu giderildi. Kurulu uygulamada boş sağ kenardan Takvim ve sol
dolgudan Plan ekle tıklanarak doğrulandı. Tam ekran ayrıntı sayfalarının beyaz
kenarları ortak arka planla kaplanır.

Plan JSON’u ve notları yalnız kayıt değişiminde çözülür; sıralı görünüm modeli
arka planda hazırlanır. Takvim hücreleri yeniden veri çözmez. Manrope fontları
önbelleğe alınır. Bulut kod çözme/doğrulama/birleştirme işlemleri ana aktörden
alındı. Aynı bulut sürümü ve aynı kayıtlar yeniden dosyaya yazılmaz; saat/dönem
geçişleri ayrı görünüm saatiyle yenilenir. Yerel Mac uygulaması DEBUG App Check
koşullarını koruyarak Swift optimizasyonuyla derlenir.

1.000 sentetik plan / 35 takvim verisi erişimi ölçümü: eski yolda 609,22 ms,
önbellekli yolda 1,28 ms ve aynı sonuç. Bu bir veri işleme ölçümüdür; arayüz FPS
ölçümü değildir. Saat değişiminde gündemin güncellenmesi ve değişmeyen eşitlemenin
diske/geri dönüş yedeğine dokunmaması için iki regresyon testi eklendi.

Referanslar: [Apple düğmeler](https://developer.apple.com/design/human-interface-guidelines/buttons),
[Apple yerleşim](https://developer.apple.com/design/human-interface-guidelines/layout),
[Firestore canlı güncellemeler](https://firebase.google.com/docs/firestore/query-data/listen).

Gerçek Firebase SDK bağlantısının kesilip açıldığı Debug tanısı da geçti:
`offlineFailureObserved`, `recoveredAutomatically`, `recordsUnchanged` ve
`cloudRevisionUnchanged` alanlarının tamamı true. Yeniden bağlanmadan sonra
elle sync/requestSync çağrılmadan otomatik tekrar denemeyle toparlandı. Tanı
hesap veya plan içeriğini yazdırmaz; sonunda SDK ağını yeniden açar.


## 24 Kasım: planlama ve gün dökümü

AI konuşmasının üstündeki paylaşım metni ve ses/bağlam açılır alanları kaldırıldı;
aynı tercihler Gizlilik ve ses ayarlarında erişilebilir. Ürün akışında sesin adı
Rotam AI; hizmet sağlayıcısı bilgisi Ayarlar içinde açıkça korunur.

Yeni konuşmadaki iki örnek, yerel geçmişteki başlıklardan üretilir ve her konuşmada
sırası değişir. Gelecekteki planlar geçmiş örneği sayılmaz. Elle oluşturulan planın
kategorisi başlıktan yerelde çıkarılır; Google hesabı ve plan paylaşım izni açıksa
900 ms beklemeden sonra AI ile güncellenir. Eski başlığa veya eski hesaba gelen
gecikmiş cevap uygulanmaz. Hizmet kapalıysa yerel kategoriyle kaydedilebilir.

Geçmiş anlatımındaki yeni işler, mevcut onay akışında COMPLETED durumlu taslak
olarak gelebilir. Yeni düğme veya ayrı bir özellik ekranı eklenmez. Taslak kartı
tamamlandığını gösterir. Gelecekteki ve tekrar eden tamamlanmış taslaklar reddedilir;
onaydan önce hiçbir plan eklenmez. Kayıt anı ve durum geçmişi ortak veri biçiminde
korunur. AI çıktısında durum alanı yanıt şemasıyla zorunludur, ayrıca yerelde doğrulanır.

İlerlemem adı Gün dökümü oldu. Yapılan, açıkça yapılmayan, kısmi ve yanıtsız sonuçlar
ayrıdır. Erteleme olayları, plan başka döneme taşınsa bile önceki plan gününe göre
sayılır; olay sayısı tamamlanma oranıyla karıştırılmaz.

Bugün ekranı, mevcut plan paylaşımı açıkken saatsiz işler için AI başlangıç/mola
önerisi hazırlar. Yalnız güncel ve saatsiz iş kimlikleri kabul edilir; saatli veya
son teslimli işler sıralamada kendi yerlerini ve saatlerini korur. Öneri hiçbir
planın tarihini, saatini veya tamamlanma durumunu yazmaz. Hesap, izin, plan veya
zaman dilimi değişince eski istek geçersizleşir. Aynı hesap ve planlarla sekmeye
yeniden dönülmesi, 30 dakikalık dönem içinde yeni bir AI çağrısı başlatmaz. Android'de görünümden ayrılınca
AI akışı durur. Geçici hizmet yoğunluğu bir kez yeniden denenir; metin korunur.

Kısa, ortak geçiş eğrileri düğmelerde, takvim dönemlerinde, sekmelerde ve ayrıntı
açılışlarında kullanılır; işletim sisteminin hareketi azaltma ve uygulamadaki
Animasyonlar tercihi gözetilir. Pencere boyutuna ve tüm kayıt modeline genel bir
animasyon bağlanmaz.

Android widget bağlantısı tüketilir; yeni bağlantı çalışan Activity'ye de iletilir.
Alt sekmeler köke dönerken eski iç gezinme yığınını Ana sayfa üstüne geri yüklemez.
Calendar-widget → Bugün ve çalışan uygulamaya ikinci widget bağlantısı için
plan/veri değiştirmeyen cihaz regresyon testi eklendi.

Doğrulama: Swift paketinde 29 test; Android'de 106 birim testi. Mac ve iOS simülatör
uygulama/test hedefleri ile Android uygulama/cihaz testi APK'ları derlenir. Cihaz
testi derlemesi, fiziksel cihazda çalıştırıldığı anlamına gelmez. Canlı AI tanısı
`-planning-check` yalnız sentetik girişler gönderir; taslak onaylamaz veya kişisel
plan oluşturmaz. Sonuçta tamamlanmış taslak, kategori ve sabit saat korumasını
ayrı ayrı raporlar.

## 24 Kasım: kısa hareketler ve üç saniyelik bildirim

Mac ve Samsung'da bildirim paneli üç saniyede otomatik kapanır. Çember geçen
süreyle dolar; hareket kapalıysa rakamla geri sayım sürer. Aynı metinle yeni bir
işlem de kendi süresini başlatır. Eski panel yenisiyle değiştirilir; tıklanmış
Geri al işlemi panelin zamanlayıcısına bağlı değildir. Mac panelinin genişliği
560 puanla sınırlıdır ve masaüstünde alt kenara yakın durur.

Ortak hareket süresi kısaltıldı: küçük geri bildirimler 80–120 ms, gezinme yaklaşık
170–180 ms. Samsung ayar anahtarında aynı yuvarlak hat ve hızlı, sönümlü yay
kullanılır. Takvim boyut değişimi varsayılan uzun yay yerine kısa süreyi izler.

Samsung SM-S938B'ye aynı imza korunarak 3.3.1 / 64 yerinde güncellemesi yüklendi;
uygulama verisi temizlenmedi. Fiziksel cihazda WidgetNavigationTest ve
TimedNoticeTest'in iki testi geçti: üç saniyelik kapanma, yeni bildirimin süreyi
sıfırlaması ve başlamış geri almanın kesilmemesi. Testler yalnız sentetik bildirim
kullanır, plan oluşturmaz/silmez. Test yardımcı paketi testten sonra kaldırıldı.
Mac'te ayarlardaki geçici bildirim gerçek arayüzde gösterilip otomatik kapanması
kontrol edildi. Android'de 106 ve Swift paketinde 29 birim testi; Mac ve iOS
simülatör derlemeleri başarılıdır.

## 24 Kasım: bildirimsiz karşılama ve serbest AI kategorileri (3.3.2 / 65)

Yanıt bekleyen planlar normal açılışta ve uygulamaya geri dönünce de sunulur.
Kartı kapatmak yalnız o ön plan ziyaretini kapatır; sonraki ziyareti engellemez.
Bilinen bitiş zamanı geçince, yalnız başlangıcı olanlarda başlangıç geçince,
saatsiz planlarda ise gün geçince durum sorulur. Tamamlandı/yapılmadı/kısmi ve
silinmiş kayıtlar yeniden sorulmaz; uygulama kendiliğinden başarısızlık yazmaz.
Bitiş saati gelecekte olan bir plan, başlangıcı geçmiş diye sorulmaz.

Mac'te ayrı, kısa yay geçişli kart destesi vardır: Yaptım, Yapmadım, Kısmen yaptım,
Ertele ve silme menüsü. Kaydırmaya alternatif görünür düğmeler bulunur. Geri al
paneli kartın içinde de kullanılabilir. Android destesi tema yüzeylerini kullanır;
alt eylemler gerçekten tıklanabilir ve kaydırma hareketi yaklaşık 170 ms sürer.
İlk Mac sunumu, pencerenin yerleşmesi için bir kısa geçiş kadar ertelenir.

Manuel plan başlığı 250 ms duraklamadan sonra ayrı, küçük bir sınıflandırma
isteğiyle değerlendirilir. AI tek, doğru yazılmış Türkçe kategori sözcüğü üretir;
eski dokuz anahtarla sınırlanmaz. Eski kayıtların etiketleri desteklenir, yeni
kategoriler JSON/yedek/bulut turunda korunur ve takvim filtresinde görünür.
Önce hızlı yerel tahmin gösterilir; kayıt düğmesi ağ isteğini beklemez. İstek
iptali, hesap/başlık değişikliği ve dört saniyelik süre sınırı eski yanıtın yeni
başlığa yazılmasını engeller. Hesaba göre önbellek tekrar isteğini kaldırır.
AI paylaşımı kapalıysa başlık sınıflandırma için gönderilmez.

AI günlük sıralamayı doğrulanmış, güncel saatsiz plan kimlikleri üzerinden
belirlemeyi sürdürür; saatli planları taşımaz. Görünen öneri artık en fazla yaklaşık
100 karakterlik, düzgün Türkçe tek cümledir. Modelin uzun veya hatalı yazılmış
paragrafı doğrudan gösterilmez.

Doğrulama: 108 Android ve 32 Swift birim testi başarılı. Apple simülatör UI testi
bildirimsiz açılış, kapatma ve yeniden açılışta kartların geri gelmesini doğruladı.
Samsung'da 8 fiziksel test geçti: gerçek AI sınıflandırma/önbellek, ön plana dönüş,
üç kaydırma yönü, widget gezinmesi ve iki bildirim zamanlama testi. Kişisel geçmişte
o anda yanıt bekleyen plan olmadığı için mevcut kayıtla açılış testi atlandı;
ön plana dönüş testi sentetik arayüz durumu kullanır, kişisel plan değiştirmez.
Mac kartları ayrı `-ui-testing -review-seed` deposunda gerçek arayüzle incelendi;
kapatma/geri dönüş ve yanıtı geri alma kontrol edildi. Normal kullanıcı hesabına
sonrasında dönüldü. Canlı kategori denemesi Mac'te yaklaşık 1,0 saniye, Samsung'da
2,3 saniye sürdü; önbellekli tekrar 100 ms'nin altındaydı. Ağ gecikmesi değişebilir.

3.3.2 / 65 aynı kimlik ve imzalarla Mac'e ve bağlı Samsung'a yerinde kuruldu.
Telefon verisi temizlenmedi; test yardımcı paketi kaldırıldı. Mac uygulaması
Launch Services üzerinden normal hesapla açıldı. Arşiv App Check özel kaydını
içermez. Sınıflandırma için minimal düşünme kullanılır; SDK ayrıntısı:
[Firebase düşünme yapılandırması](https://firebase.google.com/docs/ai-logic/thinking).

## 25 Kasım: plan durumu, kart hareketi ve gereksiz geri alma panelleri (3.3.3 / 66)

Ana sayfada tek bir durum kontrolü bulunur: tamamlanan planda yeşil tik,
yapılmayanda dolu eksi ve “Yapılmadı”, kısmi durumda yarım daire. Planın kategori
simgesi sonuç ne olursa olsun korunur; tamamlanınca ikinci tike dönüşmez.
Yanıtlanan plan geçmişini korur ve ayrıntısından yeniden değiştirilebilir.

Mac kartında sürükleme parmağı/fareyi doğrudan izler. Eşik aşılmadan bırakılırsa
kısa yayla döner; aşılırsa görünen kayıt ve sayaç yazma boyunca sabit kalır.
Başarılı yazmadan sonra aynı kart yaklaşık 140 ms'de çıkar; yeni kart eski
sürükleme konumunu devralmadan yaklaşık 120 ms'de görünür. Sola yapılmadı, sağa
yapıldı, aşağı silme uygulanır. Menü ve görünür düğmeler de aynı işlem yolunu
kullanır; yazma başarısızsa kart kullanılabilir kalır. Kısmi sonuç ve erteleme
sayfaları kapanmadan ana kart destesi kendini kapatmaz.

Normal tamamlandı/yapılmadı/kısmi sonuç, erteleme, plan oluşturma/düzenleme ve
hedef sayacı işlemleri altta panel çıkarmaz. Silme ve rutin silmede üç saniyelik
Geri al korunur. Sessiz bir durum değişikliği daha önceki silmenin geri alma
kaydını ezmez. Mac'te silmenin süre sayımı, asıl kayıt işlemi geri alınabilir
olduktan sonra başlar. Geri alma başarılı olunca ikinci başarı paneli üretilmez.
Android'de de normal plan durumları/erteleme/odak tamamlama bildirimleri kaldırıldı;
karttaki görünür yanıt düğmeleri kaydırmayla aynı çıkış hareketini kullanır.

Doğrulama: 108 Android ve 32 Swift birim testi geçti; Android uygulama ve arayüz
testi paketleri derlendi. Apple simülatöründe bildirimsiz açılış/yeniden açılış ve
iki sonucun ana sayfada korunması/kategori simgesi/normal işlemde panel olmaması/
silmenin geri alınması akışları test edildi. Mac'te ayrıca yalıtılmış test deposu
üzerinde gerçek sola kaydırma, tamamla düğmesi, iki sonucun görünümü, sessiz durum
değişimi ve aşağı kaydırarak silme incelendi. Kişisel planların sonucu test için
değiştirilmedi. Telefon bu turda USB listesinde görünmediğinden fiziksel Android
çalıştırması önceki sürümün sonucu gibi gösterilmez; güncel APK ayrıca hazırlanır.

Mac kurulum betikleri yalnız `Contents/MacOS/Rotam` çalıştırılabilir dosyasını
kontrol eder; aynı adlı iOS simülatör süreci Mac kurulumu sanılmaz.

Son paket doğrulamasında iki Apple arayüz testi de başarılıdır. Mac 3.3.3 / 66
kuruldu ve normal Google hesabıyla Launch Services üzerinden açıldı; kurulu
çalıştırılabilir dosya son imzalı derlemeyle birebir eşleşti. Güncel Android
paketi `dist/Rotam-3.3.3.apk`, Mac arşivi `dist/mac/Rotam-Mac-development.zip`
olarak yenilendi. Mac arşivinde yerel App Check özel kaydı bulunmadığı doğrulandı.


## 3.5.0 / 68 — 26 Kasım 2026

Hedefler iki sütunlu liste/ayrıntı ekranıyla yeniden kuruldu. Başlıkla manuel giriş,
adımlar, gerçek miktar ve dönemsel takip; alt hedefler, çoklu plan/rutin bağlantısı,
bağımlılıklar, odak/öncelik, ara verme/arşiv ve gerçek kayıt geçmişi birlikte çalışır.
AI düzenlenebilir taslak üretir; yalnız onaylanan rutin ve yakın adımlar takvime girer.
Nötr açık/koyu palet ve sistem teması vardır. Mac simgesindeki R büyütüldü.

Ortak kayıt sözleşmesi 5, Android Room geçişi 4 → 5. Eski sayaçlardan miktar
çıkarılmaz. Eski istemciler yeni sözleşmeyi kayıplı yüklemek yerine reddeder.
51 Swift alan testi ve 129 Android birim testi; Samsung'da altı yalıtılmış cihaz testi
geçti. Canlı Mac kitap/proje AI ve haftalık yorum doğrulandı. Aynı iki cihazda gerçek
katkı gidip dönüşü, eski kullanıcı kayıtlarındaki inceleme bekleyen çakışmalar
nedeniyle henüz doğrulanmadı. Ayrıntılar [devam günlüğünde](UPDATE-WORKLOG-2026-11-26.md).
