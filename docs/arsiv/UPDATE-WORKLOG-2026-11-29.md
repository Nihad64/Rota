# Rotam 3.7 — 2026-11-29 çalışma kaydı

> 30 Kasım devamı: final APK/Mac3.7.0/70 kuruldu;145 Android,67 Swift,17 fiziksel AndroidUI,23 kural testi ve iki SDK demo turu geçti. Canlı Mac→telefon yeni plan/telefon→Mac tamamlanma otomatik doğrulandı. Eski çakışma13→10; kişisel sürüm seçimi bekliyor. İmza7Aralık'a yenilendi; canlı geliştirici kutusu açıldı. Güncel teslim/sınırlar: [30 Kasım raporu](UPDATE-DELIVERY-2026-11-30.md). Aşağıdaki eski bekleyenler tarihsel kayıttır.

Devam eden kapsam: kullanıcının 29 Kasım mesajı, İndirilenler’deki 9 JPEG incelendi. Mevcut tüm yerel değişiklikler korunuyor; commit/push yok.

## Uygulananlar
- İki platformda bağımsız alanların üç yönlü birleşimi, aynı rutin oluşturma zamanı farkı için güvenli eşitlik, gerçek çakışmalar sürerken diğer kayıtların eşitlenmesi. İnceleme artık bütün kuyruğu durdurmuyor; Android beklemesi 350 ms. Kayıt bazında sürüm seçimi, eski seçimlerin uygulanmasına karşı kontrol.
- Yol kartı büyük çember, çember içinde gerçek miktar, büyük dikey yol, konum iğnesi ve katmanlı şeftali geçişi. Mac geniş pencerede yol esnemesi görsel incelemede bulunup düzeltildi.
- Mac ikonundaki R ölçeği 1.32 → 1.52; derlenmiş icns görseli incelendi.
- Hızlı AI: aynı kalınlıkta solda ses/yazı barı, üstte büyütme, bar üzerinde onaylı taslak. Gönder tam ekrana geçmiyor. Android gerçek yerel kitap akışında onay, tek mevcut rutin değişikliği ve yeni girişin boş olması cihaz UI testinde geçti.
- Ses: açık oturumda OS sonlandırmasını yeniden başlatma; sessizlikte erken no-speech hatası kaldırıldı; kapatma/arka plan iptal ve final metni bekleyen gönderme. Swift büyütmede çift sıfırlama native UI denemesinde bulundu ve düzeltildi (yeniden denenecek).
- Kitap hedefi: toplam, mevcut konum ve günlük miktar. startingAmount/dailyTarget ayrıntıları geçmişi değiştirmeden ekleniyor. Günlük tek bağlı rutin atomik ve sabit kimlikli. Bugün 40 sayfa isteği yalnız bugünkü bağlı rutini değiştirir; sonraki günler 20. Bitince gelecekteki otomatik tekrarlar görünüm/hatırlatmalarda dinlenir; kayıtlar silinmez, geri alınca geri görünür.
- Hedef AI başlangıcı, current/dailyTarget/category sözleşmesi ve ses girişi; kategori önerisi ve serbest kategorilerin anlamlı simgeleri/arama filtreleri.
- Kaydırmalı saat seçiciler, şimdiyle açılan kompakt erteleme. Aşağı silme rengi amber; Android yön renkleri güçlendi.
- Raporlar geliştirici UID’sine özel gerçek gelen kutusuna bağlandı; istemci rapora yetki/alıcı yazamıyor. Firestore kuralları ve collection-group createdAt indeksi canlıya başarıyla taşındı; indeks READY. İlk native kutu denemesi hata verdi, indeks hazır olduktan sonra yeniden doğrulanacak.
- Verilerim uzun çakışma listesi varsayılan kapalı, küçük inceleme eylemi; Mac otomatik zorunlu inceleme penceresi kaldırıldı.

## Kontroller
- Android ilk emülatör turu: 15 UI testi geçti. Bugün 40 sayfa taslağı/onay/gelecek20/kopya yok dahil.
- Swift 65 test geçti (son ekler yeniden çalıştırılacak). Android anlamlı yeni birim testleri geçti; son toplam yeniden okunacak.
- Firestore 23 emülatör kural testi geçti; geliştirici okur, diğer hesap/oturum kapalı okuyamaz.
- Mac geliştirme derlemeleri başarılı; ilk ara paket kuruldu ve native UI incelendi. Son sürüm henüz teslim edilmedi.

## Bekleyenler / doğruluk sınırları
- Telefon USB’de görünmüyor. Asenkron bağlama sorusu açık; henüz yanıt yok. Test emülatörü emulator-5554, AVD .toolchain/avd/RotamQA20261129.avd. Resmi SDK emulator ve API35 arm64 imajı kuruldu.
- Son UI turu .toolchain/nov29-ui-emulator-second.log; gece hero ekranı eski GPU karesini yakaladığı için Compose captureToImage ile yeniden çekiliyor; renk/yol ve erteleme görseli incelenecek.
- Son Mac paketinde büyütme/metin koruma, gelen kutusu, kitap hedefi private -ui-testing -book-flow-seed ile native doğrulanacak. Ana gerçek veri klasörü macOS TCC nedeniyle terminalden okunamıyor; bunun yerine normal uygulama UI kullanılıyor.
- İki gerçek telefon-Mac güncel roundtrip yapılmadı. Sentetik iki SDK testi tests/security/run_two_client_contract.py tekrar çalıştırılacak.
- Sürüm kaynakta 3.7.0/70. Final release APK, lint, secret paket kontrolü, Downloads kopyası ve Mac son kurulum henüz yok.
- Önceki bilinen sızmış Android imza anahtarı rotasyonu bu turda yapılmadı; mevcut sertifika güncelleme uyumu için korunuyor. Mac geliştirme profili 29 Kasım 21:43 UTC’de biter; yenileme kontrolü gerekli.
- CUA aktivitesi şu an kapalı. Native Mac en son kapatıldı; kod-build sırasında açık bırakma.

## 17:30 ek doğrulama
- Android toplam 16 farklı UI senaryosu geçti; yeni 8 testlik Today turu ve 3 hedefli renk/erteleme kontrolü de başarılı. Gece hero Compose görüntüsünde 240/240, tam dolu çember/yol ve iğne görüldü. OS ekran görüntüsü eski GPU karesini yakalayabiliyordu; Compose capture ile giderildi.
- Görsel kontrolde Android aşağı yön etiketinin kart altında kesildiği bulundu; hareket mesafesi dirençle küçültüldü ve sabit renkli yön etiketi eklendi. Yeni görseller yeniden incelenecek.
- İki gerçek SDK (Mac Catalyst + Android emülatörü), yalnız demo Auth/Firestore üzerinde: aynı 7 sayfa bir kez, ayrı13 ile20, geri alma7, eski revision/başka hesap/oturum kapalı reddi geçti. .toolchain/security-contract-result.json üç true.
- Native Mac -ui-testing -book-flow-seed özel veri klasöründe: 780/1040, bugünkü20 rutini, hızlı panelde40 önizleme ve onay, bugünkü40/yarın20 tek kayıt, tekrar boş giriş, büyütmede metin koruma, tam Plan Ekle yeniden boş, basit1040/780/20 düzenleme formu ve7 sayfa ekleyince787/1040 +7/40 görüldü. Kişisel veri/cloud değişmedi. Mac test uygulaması kapatıldı.
- Native kontrolde sıradaki adım başlığının20 kalması, planlar sayacının rutinleri sayması bulundu; düzeltildi. Swift yol önce dönüştürülüp sonra uzunluğuna göre kesilecek şekilde düzeltildi (Android ile aynı geometri yüzdesi).
- Bugüne özel40 değişikliğinin sonraki hedef düzenlemesinde20’ye dönmemesi için goalDailyOverride işareti ve gelecek örneklerde temizleme eklendi; test genişletildi.
- Android birim mevcut toplam144/0/0. Yeni son release/lint/birim süreci .toolchain/nov29-release-checks.log. Swift65 test başarılı; son kaynak tekrar doğrulanacak.
- Mac profilinin bugün21:43UTC’de bittiği teyit edildi. Yerel tek ilgili profile cache geri alınabilir biçimde .toolchain/mac-profile-renewal-backup.provisionprofile konumuna taşındı ve Xcode otomatik yeniden sağlama ile son derleme başladı: .toolchain/nov29-mac-final-build.log. Taze profil alınıp alınmadığı kontrol edilecek; gerekirse eski cache geri konmalı. Aynı DerivedData’da eşzamanlı derlemeyi önleyen kilit eklendi.

## İmza yenileme engeli
Yerel profile cache eksikken Xcode otomatik yeniden sağlama `No Accounts: Add a new account in Accounts settings` ve `No profiles ... found` verdi. Apple hesabı Xcode’da yok. Özgün profil cache geri kondu; mevcut kimlik/anahtar/uygulama verisi değişmedi. Kullanıcıya asenkron Apple hesabı bağlama sorusu açıldı. Güncel kaynakla son Mac derlemesi mevcut geçerli profille yeniden başladı. Bugün21:43UTC sonrası için yeni profil alındığı iddia edilmemeli. Telefon USB sorusu da hâlâ yanıtsız.
