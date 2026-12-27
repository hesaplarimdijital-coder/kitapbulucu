# Backlog

Başlık biçimi: `kimlik ad · puan · model · durum`. Puan: 1, 2, 3, 5, 8. Model: [F] Fable (düşünme isteyen), [O] Opus (tanımı net). Durum: bekliyor, sürüyor, bitti, onay bekliyor.

Bir sprint bitince hikâyeleri `docs/DONE.md` dosyasına taşınır; burada sprint tablosundaki satırı kalır.

## Sprint planı

| Sprint | Hedef | Hikâyeler | Puan | Model |
| --- | --- | --- | --- | --- |
| 0 | Kod yazmaya hazır olmak | S-01 … S-05 | 15 | F, sonda O |
| 1 | Dosya okunuyor, yazılıyor; arama motorunun temeli | S-06 … S-09 | 16 | F |
| 2 | İlk kullanılabilir sürüm: dosyalara bağlan ve ara (salt okunur) | S-10 … S-14 | 21 | F, sonra O |
| 3 | Değişiklikler güvenle yazılıyor; kitap ekleme | S-15, S-16, S-17, K-01 | 19 | F, sonra O |
| 4 | Sil, düzelt, kütüphane, raflar | S-18 … S-22 | 19 | O |
| 5 | Dışarıdan gelen Excel; ayarlar | S-23 … S-26 | 18 | F, sonra O |
| 6 | Cilalama ve 1.0.0 | S-27 … S-29 | 10 | F, sonra O |
| 7 | Tablet ve telefon geri bildirimi: raflar, yazı boyu, klavye | K-02, S-31 … S-35 | 20 | F, sonra O |

İlk önerilen plandan farkı: 4 yerine 6 kısa sprint (ilk planda 1. ve 3. sprint 27'şer puandı, bir oturuma sığmaz) ve arama öne alındı; böylece 2. sprintin sonunda tablette denenebilen bir sürüm olur. Her sprintin başında onay alınır.

## Sprint 0: Hazırlık

### S-01 Excel'i temizleme · 3 · [F] · bitti
- [x] Rapor verildi: 3 sayfa (biri dolu), 7.325 satır, 2 sütun, başlık satırı listenin içinde, birleştirilmiş hücre yok.
- [x] Temizleme planı onaylandı.
- [x] `Babam.xlsx` (6.775 satır, 7.324 adet), `Benim.xlsx` (boş) ve `Temizleme raporu.xlsx` üretildi; bağımsız denetim hiçbir satırın kaybolmadığını doğruladı.
- [x] Kullanıcı dosyaları genel olarak onayladı; isteği üzerine `Adet` ve `İmzalı` ayrı sütun oldu (dosyalar yeniden gönderildi).
- Not: biçim kesin değil; kullanıcı sonradan değişiklik isteyebilir. Betik `tools/temizleme/` içinde, yeniden çalıştırılabilir.

### S-02 Mimari, CLAUDE.md, STATE.md · 3 · [F] · bitti
- [x] `desktop-kit` README'si okundu; kitin sınırları not edildi.
- [x] `docs/ARCHITECTURE.md`, `CLAUDE.md` (60 satırın altında), `docs/STATE.md` yazıldı.

### S-03 Backlog · 3 · [F] · bitti
- [x] Bütün özellikler hikâye olarak yazıldı; kabul kriteri, puan ve model etiketi var.
- [x] Sprint planı gözden geçirildi.

### S-04 Ana ekran için 2 tasarım taslağı · 3 · [F] · bitti
- [x] İki farklı taslak (`docs/design/`): A "Fiş" ve B "İki bölme"; her biri açık ("Kâğıt") ve koyu ("Gece okuması") temada, DeX genişliğinde.
- [x] Taslaklardaki her metin/arka plan çifti en az 4.5:1 (`docs/design/PALETTE.md`, 8 vurgu × 2 tema × 2 taslak); raf yazısı en az 32 sp.
- [x] Telefon (yalnızca dikey) taslakları: `taslak-a-telefon.png`, `taslak-b-telefon.png`.
- [x] Kullanıcı Taslak A "Fiş"i seçti.

### S-05 Depo iskeleti, CI, örnek test Excel'i · 3 · [O] · bitti
- [x] `app` modülü, kit bağımlılığı; boş kabuk açılıyor (Ara, Kütüphane, Raflar, Ayarlar); Ayarlar kitin bölümleriyle çalışıyor.
- [x] Telefonda (en dar kenar 600 dp'den küçük) ekran dikeye kilitli; tablette ve DeX'te serbest.
- [x] `.gitignore` içinde `*.xlsx` (yalnızca test dosyaları klasörü hariç); uydurma kitaplı iki örnek test Excel'i var (`tools/fixtures/make_fixtures.py`).
- [x] CI: derleme, birim testleri, ekran görüntüleri `ci/screenshots` dalında, APK `kitapbulucu-apk` olarak indirilebilir.
- [x] CI, APK'da INTERNET izni görürse kırılır; manifest izni ayrıca siler.
- [x] APK her seferinde aynı anahtarla imzalanır: anahtar GitHub gizli değerlerinde (`KB_KEYSTORE_BASE64`, `KB_KEYSTORE_PASSWORD`).
- [ ] Kullanıcı iki gizli değeri GitHub'a ekledi (oturum ekleyemiyor, proxy izin vermiyor).
- [x] Robolectric `sdk=34`; ekran görüntüsü klasörü test çıktısı olarak tanımlı; telefon ve DeX görüntüleri `app/src/test/screenshots` içinde referans.

## Sprint 1: Dosya okunuyor, yazılıyor; arama motorunun temeli

### S-06 Spike: Drive ve SAF denemesi · 3 · [F] · sürüyor (kullanıcının deneme sonuçları bekleniyor)
Gerçek listelere dokunmadan, uygulamanın kendi `Kitap Bulucu deneme.xlsx` dosyasıyla yapılır. Geçici "Deneme" ekranı (`trial/`), kurulum ekranı gelince kaldırılır.
- [x] Deneme ekranı: dosya oluştur ya da seç, oku, içine saat yazıp geri yaz, kalıcı izni göster, klasör seç ve listele, sonuçları kopyala.
- [x] Kullanıcıya adım adım deneme listesi verildi (tablet ve babanın telefonu). APK: `ci/apk` dalında `kitapbulucu.apk`.
- [ ] Ölçüldü: Drive'da okuma ve geri yazma (✓ telefonda: okuma ~150 ms, yazma 71 ms); klasör seçimi (✓ izin alındı, listede 0 öğe – boş muydu?); son değişme zamanının doğruluğu (✗ yazmadan sonra eski kaldı → içerik özetiyle karşılaştırılacak). Bekleyen: yeniden başlatma sonrası izin; paylaşılan dosyanın babanın telefonunda görünmesi; değişikliğin öteki cihaza ulaşma süresi; tablet sonuçları.
- [ ] Çalışmayan yol için alternatif seçildi; sonuçlar `STATE.md` ve ARCHITECTURE 8'e yazıldı (ilk ölçüm işlendi, kalanlar yarın).

### S-07 Excel okuyucu · 5 · [F] · bitti
- [x] `.xlsx`: paylaşılan metin, satır içi metin, sayı, boş hücre, zengin metin; seyrek satır ve sütunlar doğru yerde.
- [x] Tam sayılar `.0` olmadan, uzun sayılar (ISBN) olduğu gibi okunur.
- [x] Tarih biçimli hücre metne çevrilir (`NİSAN 1953`, `15 MART 1998`).
- [x] Birden çok dolu sayfa varsa sayfa listesi döner.
- [x] `.csv`: `;` ve `,`; UTF-8 (BOM'lu, BOM'suz) ve Windows-1254.
- [x] `.xls` ve bozuk dosya anlaşılır hata verir; uygulama çökmez.
- [x] Test dosyaları uydurma kitaplarla: openpyxl ve LibreOffice çıktısı, elle yazılmış uç durumlar. 10.000 satır 1 saniyenin altında okunur.

### S-08 Excel yazıcı · 3 · [F] · bitti (tablet denemesi bekleniyor)
- [x] Tek sayfalı kişi dosyası ve iki sayfalı (`Babam`, `Benim`) ortak dosya üretir.
- [x] Başlık kalın ve dondurulmuş; sütun genişlikleri ayarlı; bütün hücreler metin biçiminde.
- [x] Tanınmayan sütunlar aynı başlıkla geri yazılır.
- [x] Yaz → oku testi: içerik birebir aynı (Türkçe harfler, `&`, `<`, tırnak, baştaki `=` dahil).
- [x] CI örnek çıktıları saklar; bu dosyalar LibreOffice ve openpyxl ile hatasız açıldı.
- [ ] Kullanıcı örnek dosyayı tablette Excel, Office NX ve Google E-Tablolar'da açtı. (Dosyalar: `ci/apk` dalında `ornek/Babam.xlsx`, `ornek/Benim.xlsx`, `ornek/Ortak.xlsx`.)

### S-09 Arama motoru 1: katlama, dizin, sıralama · 5 · [F] · bitti
- [x] "islik" → "Islık", "sefiller" → "Sefiller", "hala" → "hâlâ" bulunur.
- [x] Sözcük sırası önemsiz: "madonna kürk" → "Kürk Mantolu Madonna".
- [x] Arama ad ve yazarda yapılır; "orhan pamuk kar" gibi karışık sorgu çalışır.
- [x] Sıralama: tam eşleşme > başlangıç eşleşmesi > içerme; katman içi kurallar ARCHITECTURE 9'daki gibi.
- [x] Kesme işaretli adlar hem ayrık hem bitişik bulunur ("istanbulun", "istanbul'un").
- [x] İki kütüphanede birden arar; "Hepsi / Babam / Benim" süzgeci.
- [x] Türkçe harfsiz sorgu da bulur ("kurk"), ama Türkçe harfli eşleşmenin altında sıralanır.

## Sprint 2: İlk kullanılabilir sürüm

### S-10 Arama motoru 2: yazım hatası, öneri, hız · 5 · [F] · bitti
- [x] "kurk mantlu" → "Kürk Mantolu Madonna" bulunur; bir iki harf hatası tolere edilir, yer değiştirme tek hata sayılır.
- [x] Yakın eşleşmeler her zaman tam, başlangıç ve içerme eşleşmelerinin altında.
- [x] Sonuç yoksa en yakın 3 öneri döner.
- [x] Üretilmiş 10.000 kitapta tuş başına 50 ms'nin altında; test süreyi ölçer ve yazar.
- [x] Kapsamlı test: Türkçe harfler, tek harfli sorgu, rakam, boş sorgu, çok uzun sorgu.

### S-11 Tema temeli · 3 · [F] · bitti
- [x] Taslak A'ya göre "Kâğıt" ve "Gece okuması" renkleri `colors = { it.copy(...) }` ile tanımlı; OLED siyah da okunur.
- [x] Vurgular: bordo, mürekkep laciverti, zeytin yeşili, eskitilmiş altın; kitin dört hazır rengi de seçilebilir.
- [x] Kontrast testi bütün tema × vurgu çiftlerinde her metin/arka plan çifti için en az 4.5:1 ister; geçmeyen renk kullanılmaz.

### S-12 Açılışta ve öne gelişte yeniden okuma · 3 · [F] · bitti
- [x] Açılışta önbellekten anında liste gelir; ardından iki dosya okunur, fark varsa ekran sessizce güncellenir.
- [x] Uygulama her öne gelişinde ve F5'te iki dosya yeniden okunur.
- [x] "Babam'ın listesi 3 dk önce güncellendi" bilgisi üretilir.
- [x] Klasör izni varsa `~$` ile başlayan ve "çakışan kopya" dosyaları yok sayılır; görülürse bir kez uyarılır. (Uyarı `LibraryStore.warning` olarak hazır; pencere S-13'te bağlanır.)
- [x] Dosya okunamazsa (silinmiş, izin gitmiş) anlaşılır mesaj ve "Başka dosya seç" yolu. (Mesajlar `LibraryTexts`; düğme S-13 kurulum ekranında.)

### S-13 Kurulum ekranı · 5 · [O] · bitti (tablet denemesi bekleniyor)
- [x] İlk açılışta "Ben kimim? Babam / Ben" seçilir; Ayarlar'dan değiştirilebilir.
- [x] İki dosya seçilir (klasör isteğe bağlı, Ayarlar'da); kalıcı izin alınır; yeniden başlatmada sorulmaz. (Yeniden başlatma tablette denenecek.)
- [x] Dosyalardan biri yoksa "Oluştur" boş, başlıklı dosya oluşturur.
- [x] Sütun başlıkları farklıysa ("Ad", "Eser", "Konum") ya da başlık yoksa bir kerelik eşleme ekranı çıkar; ilk satırlar önizlenir; eşleme saklanır.
- [x] Birden çok dolu sayfa varsa sayfa seçtirir.
- [x] `.xls` seçilirse "Excel'de .xlsx olarak kaydedip tekrar deneyin" der.
- [x] Klavye ve fareyle tamamlanabilir; açık ve koyu ekran görüntüsü.

### S-14 Ara ekranı ve sonuç görünümü · 5 · [O] · bitti (kullanıcı geri bildirimi → S-30)
- [x] Yazdıkça sonuç gelir; üstte "Hepsi / Babam / Benim" süzgeci.
- [x] Kitap varsa kimde ve hangi rafta olduğu büyük ve net: "Babam · Raf B3"; raf yazısı en az 32 sp (36 sp), raf kodu mono. Başlıklar şimdilik sistemin serif yazısıyla; Literata K-01 (kit 0.1.1) ile gelir.
- [x] Raf boşsa "Raf yazılmamış" görünür (şu an bütün raflar boş).
- [x] İki kütüphanede de varsa ikisi de gösterilir; birden çok kopya ve imzalı kopya belirtilir.
- [x] Yoksa "Bu kitap iki kütüphanede de yok", en yakın 3 öneri ve "Ekle" düğmesi (form S-17'de bağlanır).
- [x] DeX genişliğinde ve telefon genişliğinde (dikey), açık ve koyu ekran görüntüsü.

## Sprint 3: Güvenli yazma ve kitap ekleme

### S-15 Güvenli yazma, yedek, bekleyen değişiklikler · 8 · [F] · bitti
- [x] Değişiklikler işlem olarak tutulur (ekle, düzenle, sil); taşıma önce hedefe ekler, sonra kaynaktan siler. (Taşımayı ekran iki işlem olarak gönderir; S-19/S-20'de bağlanır.)
- [x] Her yazmadan önce dosya yeniden okunur; dışarıda yapılan değişiklik kaybolmaz (testte araya girilerek dosya değiştirilir).
- [x] Çakışma kuralları ARCHITECTURE 7'deki gibi çalışır ve testlidir.
- [x] Yazmadan önce yedek alınır; dosya başına son 10 yedek kalır.
- [x] İçerik önce üretilip (bellekte) kendi okuyucumuzla geri okunarak doğrulanır; yazdıktan sonra belge geri okunup karşılaştırılır.
- [x] Yazma başarısız olursa hata açıkça görünür; değişiklik bekleyenlerde kalır; uygulama kapanıp açılsa da öne gelişte ve F5'te yeniden denenir.
- [x] İlk yazmadan önce bir kez "Excel'deki renk ve biçimler korunmaz" bilgisi gösterilir.
- [x] Dosyada başka dolu sayfa varsa uyarır; sayfalar düz metin olarak aynen taşınır (veri kaybı yok), ilk yazışta bir kez bildirilir.

### S-16 Ara ekranında klavye · 3 · [O] · bitti
- [x] Uygulama açılınca imleç arama kutusunda; satırlar ve süzgeç imleci almaz, yazılan her harf aramaya gider.
- [x] Ctrl+K her ekrandan aramaya götürür ve odaklar.
- [x] Ok tuşları sonuçlarda gezer, Enter kitabın detayını yerinde açar, Esc önce açık satırı kapatır sonra aramayı temizler. (S-30 ile birlikte yapıldı.)
- [x] Dokunmatikte de rahat: hedefler parmak için yeterli.

### S-17 Kitap ekleme · 5 · [O] · bitti (tablette deneme bekleniyor)
- [x] Alanlar: Kitap adı, Yazar, Kimin (varsayılan: kullanıcının kendisi), Raf; "Diğer bilgiler" altında Adet (varsayılan 1), İmzalı, Yayınevi, Yıl, ISBN, Not.
- [x] Kayıt doğru dosyaya güvenli yazmayla (S-15) eklenir. (Gerçek Drive dosyasında tablette denenecek; önce Benim.xlsx ile.)
- [x] Aynı ad ve yazar o kütüphanede varsa uyarır: "Bu kitap zaten Babam'ın kütüphanesinde, Raf A2". "Bir kopya daha" adedi artırır, "Vazgeç" eklemez.
- [x] Ctrl+N formu açar; Tab alanlar arasında gezer; Enter kaydeder; form açık kalır, imleç kitap adına döner.
- [x] Ara ekranındaki "Ekle" formu aranan adla açar.
- [x] Öteki kişinin listesine eklerken onay sorar.

### K-01 Kit 0.1.1: başlık yazı tipi ve tablo sütun stili · 3 · [O] · bitti
- [x] `DeskFonts` başlıklar için ayrı bir aile alır (varsayılanı `sans`); `display`, `headline`, `title` onu kullanır.
- [x] `TableColumn` hücre yazı stilini seçebilir (kitap adı serif olabilsin).
- [x] Kitin testleri ve ekran görüntüleri güncel; CHANGELOG yazıldı.
- [x] Kullanıcı GitHub'da 0.1.1 Release'ini oluşturdu; uygulama 0.1.1'e geçti; sayfa başlıkları ve kütüphane tablosundaki kitap adları Literata.
- [x] Literata (OFL) uygulamaya eklendi; kitap adları şimdiden Literata ile.

## Sprint 4: Sil, düzelt, kütüphane, raflar

### S-18 Silme ve geri alma · 3 · [O] · bitti (tablet denemesi bekleniyor)
- [x] Silmeden önce onay sorulur.
- [x] Sildikten sonra birkaç saniye "Geri al" görünür; Ctrl+Z de geri alır; kitap bütün alanlarıyla geri gelir.
- [x] Adet'i 1'den büyük kitapta "bir kopyayı sil" (Adet bir azalır) ile "hepsini sil" ayrı.
- [x] Öteki kişinin kitabı için: "Bu Babam'ın listesi, yine de değiştirilsin mi?"

### S-19 Düzenleme ve taşıma · 3 · [O] · bitti (tablet denemesi bekleniyor)
- [x] Her alan değiştirilebilir.
- [x] "Kimin" değişirse kitap öteki dosyaya taşınır; kitap hiçbir anda iki dosyadan birden eksik kalmaz.
- [x] Öteki kişinin kitabı için onay sorulur; yazmadan hemen önce o dosya yeniden okunur.
- [x] Ctrl+Z son düzenlemeyi geri alır.

### S-20 Kütüphane görünümü · 5 · [O] · bitti (tablet denemesi bekleniyor)
- [x] Babam ve Benim sekmeleri; bütün kitaplar `DenseTable` içinde; 10.000 satırda akıcı.
- [x] Sütuna tıklayınca Türkçe sıraya göre sıralanır.
- [x] Sağ tık menüsü: Düzenle, Sil, Öteki kütüphaneye taşı, Raftaki diğer kitaplar, Kopyala.
- [x] Üstte son eşitleme zamanı; F5 iki dosyayı hemen yeniden okur.
- [x] F2 düzenler, Del siler (yalnızca tablo odaktayken).

### S-21 Raflar görünümü · 3 · [O] · bitti (tablet denemesi bekleniyor)
- [x] Raf raf gruplanmış liste; her rafta kaç kitap olduğu.
- [x] "Rafı yazılmamış" grubu ayrı görünür.
- [x] Rafa tıklayınca o raftaki kitaplar listelenir.

### S-22 Raf doldurma · 5 · [O] · bitti (tablet denemesi bekleniyor)
- [x] "Aktif raf" seçilir (örnek: B3); kitap aranıp Enter'a basılınca o rafa atanır, kutu temizlenir, sıradaki kitap yazılır.
- [x] Arama sonuçlarının tamamına tek adımda raf atanabilir; onay sorar.
- [x] Rafı yazılmamış kitap sayısı görünür ve azaldıkça güncellenir.
- [x] Her atama Ctrl+Z ile geri alınır.

## Sprint 5: Dışarıdan gelen Excel ve ayarlar

### S-23 Excel birleştirme · 8 · [F] · bitti (tablet denemesi bekleniyor; Fable yerine Opus ile yapıldı)
- [x] Ayarlar'da ve "Dosya" menüsünde "Excel birleştir…" (Ctrl+Shift+O); dosya seçilir, hangi listeye (Babam / Benim) birleştirileceği sorulur.
- [x] Sütunlar farklıysa ya da başlık yoksa eşleme ekranı çıkar.
- [x] İlk temizlikteki kurallar gelen dosyaya aynen uygulanır (ARCHITECTURE 10); eski 2 sütunlu dosya birleştirildiğinde sahte "yeni" ya da "değişen" çıkmaz.
- [x] Karşılaştırma Türkçe duyarlı ve hataya toleranslı; aynı kitap küçük yazım farkıyla iki kez sayılmaz.
- [x] Özet ekranı: yeni kitaplar (varsayılan: eklenir); değişenler eski ve yeni değer yan yana (varsayılan: yeni değer); gelen dosyada olmayanlar (varsayılan: silinmez, tek tek işaretlenirse silinir); belirsiz eşleşmeler ("Suç ve Ceza" ile "Suç ve Ceza 1. Cilt") kullanıcıya sorulur.
- [x] Gelen dosyadaki boş alan dolu alanı silmez (özellikle Raf). Adet ve İmzalı farkları da "değişen" olarak gösterilir.
- [x] Her satır işaretlenip kaldırılabilir; "Uygula" denmeden dosyaya hiçbir şey yazılmaz; uygulamadan önce yedek alınır.
- [x] Belirsiz eşleşmelerde verilen kararlar hatırlanır; sonraki birleştirmede yeniden sorulmaz.
- [x] Sonuç tek satır: "47 kitap eklendi, 3 kitabın rafı güncellendi, 0 kitap silindi."

### S-24 Ayarlar ve yedekten geri yükleme · 5 · [O] · bitti (tablet denemesi bekleniyor)
- [x] Kitin `AppearanceSection`, `InputSection`, `ShortcutListSection` bölümleri.
- [x] "Ben kimim", bağlı dosyalar (ya da klasör), "Başka dosya seç".
- [x] "Yedekten geri yükle": son 10 yedek tarih ve kitap sayısıyla listelenir; geri yüklemeden önce şimdiki dosyanın da yedeği alınır; onay sorulur.
- [x] Bekleyen yazma varsa burada görünür; "Şimdi dene" düğmesi vardır.

### S-25 Tek Excel olarak dışa aktar · 2 · [O] · bitti (Excel, Office NX ve Google E-Tablolar denemesi bekleniyor)
- [x] Düğme `Babam` ve `Benim` sayfalı tek dosya üretir; nereye kaydedileceğini kullanıcı seçer.
- [ ] Uygulama bu dosyadan okumaz; dosya Excel, Office NX ve Google E-Tablolar'da açılır.

### S-26 Kısayollar ve menü çubuğu · 3 · [O] · bitti
- [x] Ctrl+K ara, Ctrl+N kitap ekle, Ctrl+O dosya seç, Ctrl+Shift+O Excel birleştir, Ctrl+Z geri al, F5 yenile, Ctrl+, ayarlar, Ctrl+/ kısayol listesi.
- [x] Hepsi tek `ShortcutRegistry` içinde; menü çubuğu, ipuçları ve Ayarlar'daki liste oradan üretilir; çakışma testi geçer.
- [x] Tek tuşlu kısayollar (F2, Del) metin kutusuna yazmayı bozmaz.

## Sprint 6: Cilalama ve 1.0.0

### S-27 Tema son hâli · 3 · [F] · bitti (Fable yerine Opus ile yapıldı)
- [x] Başlıklar ve kitap adları serif (Literata ya da Source Serif 4; OFL lisans dosyası depoda); arayüz IBM Plex Sans; raf kodları mono.
- [x] Kitap, raf ve içe aktar simgeleri `DeskIcons.build` ile kitin çizgi stilinde.
- [x] Gerçek ekranlarda açık ve koyu temada son kontrast denetimi; bütün ekranların DeX genişliğinde ekran görüntüsü.

### S-28 Türkçe ve İngilizce metinler · 2 · [O] · bitti
- [x] Bütün metinler `strings.xml` içinde; Türkçe ve İngilizce tam.
- [x] Mesajlar kısa ve sade; hata mesajları ne yapılacağını söyler.

### S-29 Cilalama ve 1.0.0 · 5 · [O] · bitti (tablet ve babanın telefonunda deneme bekleniyor)
- [x] README (kurulum, Drive klasörü, babanın telefonu), CHANGELOG, sürüm 1.0.0.
- [ ] 1.0.0 APK'sı önceki sürümlerin üstüne kurulur; ayarlar ve yedekler kalır.
- [ ] Tablette ve babanın telefonunda baştan sona deneme listesi geçti.

## Tablet ve telefon geri bildirimi (14–15.10.2026)

Kaynak: kullanıcının 1.0.0 denemesi.

### K-02 Kit 0.1.2: yazı boyu ayarı, klavye açıkken alt çubuk, çoklu satır seçimi · 3 · [F] · bitti
- [x] Uygulama klavye-fare modundaki yazı boyunu kitten ayarlayabilir (kiti uygulamada yamamadan).
- [x] Telefonda ekran klavyesi açıkken alt gezinme çubuğu gizlenir.
- [x] `DenseTable` Ctrl ve Shift ile birden çok satır seçebilir.
- [x] Kit testleri, ekran görüntüleri, CHANGELOG; kullanıcı 0.1.2 Release'ini oluşturdu.

### S-31 Telefonda klavye alt menüyü yukarı itmez · 2 · [O] · bitti
- [x] Ara ekranında (ve her metin kutusunda) klavye açılınca alt menü klavyenin üstüne çıkmaz, gizlenir; klavye kapanınca geri gelir.
- [x] Kitin testi ve ekran görüntüsü (klavye açık, alt çubuk gizli); telefonda denenecek.

### S-32 Klavye-fare modunda yazılar bir punto büyük · 2 · [F] · bitti
- [x] Klavye-fare modunda bütün yazılar 1 sp büyür; dokunmatik mod aynen kalır.
- [x] Tablolar, menüler ve düğmeler taşmaz; DeX açık ve koyu ekran görüntüleri.
- [x] Kontrast testi geçer.

### S-33 Raf oluşturma · 5 · [F] · bitti
- [x] Raflar ekranında "Yeni raf" ile raf kodu (örnek: B3) ve isteğe bağlı açıklama girilir; kitabı olmayan raf da listede görünür.
- [x] Raf listesi yalnızca cihazda, kişi başına saklanır (kullanıcı kararı 15.10.2026; Drive'a gitmez). Kitabın rafı Excel'deki `Raf` sütununda kalır.
- [x] Raf adı değiştirilebilir (içindeki kitapların Raf alanı da değişir, tek adımda geri alınır); boş raf silinebilir.
- [x] Testler: kaydet → oku, ad değiştirme, yalnızca boş raf silinir; raf listesi yokken kitaplardaki raflar listede görünür, doğal sıra.

### S-34 Rafa kitap ekleme (Raflar ekranından) · 3 · [O] · bitti
- [x] Açık rafta "Kitap ekle": arama kutusu; sonuca basınca ya da Enter'da kitap o rafa konur, kutu temizlenir. Birden çok sonuç tek adımda konabilir (önce sorulur).
- [x] Başka rafta duran kitap için "B2 rafından B3 rafına taşınsın mı?" sorulur.
- [x] Rafı yazılmamış kitap sayısı görünür; her atama Ctrl+Z ile geri alınır. Eski "Raf doldur" bu akışın içine katıldı.

### S-35 Kütüphaneden rafa koyma · 3 · [O] · bitti
- [x] Kütüphane tablosunda seçilen satır için "Rafa koy…" raf listesinden seçtirir (süzme, ↑↓, Enter), "Yeni raf" da sunar.
- [x] Birden çok satır seçimi: Ctrl/Shift ile tıklama, Ctrl+A; dokunmatikte "Seç" düğmesiyle dokunarak işaretleme. Seçim çubuğu "N kitap seçili · Rafa koy… · Seçimi kaldır".
- [x] Sağ tık menüsünde ("Rafa koy…") ve düzenleme formunda raf, raf listesinden seçilir (elle yazmak da serbest).
- [x] Ctrl+Z geri alır; DeX ve telefon ekran görüntüsü.

### K-03 Kit 0.1.3: ekran geçişleri ve telefon üst çubuğu · 3 · [F] · bitti
- [x] Telefonda sekme geçişleri solma + hafif büyüme, DeX'te kısa geçiş; gezinme seçimi renk geçişli.
- [x] `CompactTopBar`: ekranlar telefonda üst çubuğa geri/kapat, başlık ve eylem simgeleri koyabilir; sistem geri hareketi çalışır; DeX'te etkisiz.
- [x] Release 0.1.3 oluşturuldu; JitPack etiketi derleyemedi (Maven indirme hatası), uygulama aynı kodu commit sürümüyle (`ce87c9ae8e`) kullanıyor.

### S-36 Telefonda Kütüphane ve Raflar · 5 · [O] · bitti (telefonda denenecek)
- [x] Kütüphane: iki satırlı tam genişlik liste, "Kitap ekle" yüzen düğme, satıra dokununca alttan açılan ayrıntı ve eylem sayfası, uzun basınca çoklu seçim (üst çubuk "N seçili"), sıralama üst çubukta.
- [x] Raflar: tam genişlik satırlar, "Yeni raf" yüzen düğme; açık rafta üst çubukta geri, ad değiştir, sil; "Kitap ekle" tam boy panel.
- [x] Raf penceresi ve raf seçici telefonda alttan açılan sayfa; telefon ekran görüntüsü artık çiziliyor.
- [x] DeX ekran görüntüleri değişmedi.

### S-37 Telefonda öteki ekranlar ve animasyonlar · 5 · [O] · bitti (telefonda denenecek)
- [x] Ara: tam genişlik satırlar, yerinde animasyonla açılma, düğmeler tek satır; sonuç yok ekranı düzenli.
- [x] Ekle/Düzenle ve Excel birleştirme: üstte kapat ve başlık, altta sabit ana düğme; alanlar alt alta.
- [x] Ayarlar, kurulum, eşleme: düğmeler yazının altında; ana düğme altta.
- [x] Onay pencereleri, geri al çubuğu ve uyarılar animasyonlu; açılır panellerde ve listelerde geçişler.
- [x] DeX ekran görüntüleri değişmedi.

### S-38 Telefon geri bildirimi: alt sayfalar, klavye, Ara'da yerinde açılma · 3 · [O] · bitti (telefonda denenecek)
- [x] Alt sayfalar (kitap, sıralama, raf penceresi, raf seçici) uygulamanın kendi penceresinde çiziliyor: alt gezinme çubuğunun üstünde biter, "Sil" dahil her eylem görünür; sayfa uzunsa kayar.
- [x] "Yeni raf" ve "Ad değiştir" sayfası klavyenin üstünde açılır, imleç kod alanında.
- [x] Ekle/Düzenle, kurulum, eşleme ve birleştirmede alt düğme çubuğu klavye kapalıyken altta sabit; klavye açıkken klavyeye yapışmaz, formun sonunda kalır (aşağı kaydırınca görünür). Yüzen düğme klavye açıkken gizlenir.
- [x] Tablet/DeX Ara: tıklanan satır olduğu yerde açılır, liste zıplamaz; ↑↓, Enter ve Esc aynı.

### S-39 Son sürüm 1.1.0 (22.10.2026) · 3 · [O] · bitti
- [x] Arayüzde listelerin adı MKE (babanın) ve Barış (kullanıcının); dosya adları, sayfa adları ve ayarlar değişmedi; dışa aktarılan Excel'in sayfaları MKE ve Barış.
- [x] Dosyalar açılışta, öne gelişte, pencere odağında (en az 10 sn arayla) ve uygulama öndeyken dakikada bir yeniden okunur; dışarıdan değişen liste için kısa not.
- [x] Sürüm 1.1.0, CHANGELOG; telefon testleri kullanıcıda tamam.

### S-40 Sürüm 1.2.0 (29.10.2026) · 5 · [O] · bitti (tablette ve telefonda denenecek)
- [x] Kit 0.2.0'a geçildi; DeX görünümü aynı, telefonda kitin yeni hareketleri ve küçük çubukları.
- [x] Alttan açılan sayfalar parmakla aşağı çekilip kapanır; uzun içerikte önce içerik kayar.
- [x] Kitap formunda Yazar ve Yayınevi için iki listeden öneriler ("iş" → "Türkiye İş Bankası Yayınları"); seçilince imleç sona gider.
- [x] Ayarlar → "Ad ve yazarları düzelt": iki listede tamamı büyük harfli ad ve yazarlar "Fyodor Dostoyevski" biçimine; önce sayılar ve örnekler, yedek, tek adımda geri alma.
- [x] Gizli değer olmadan her APK aynı anahtarla imzalanır (Actions önbelleği); ilk kurulumda bir kez kaldırıp kurmak gerekir.

### K-04 Kit 0.2.1: fareyle gezinirken iz kalmaması · 1 · [O] · bitti (DeX'te denenecek)
- [x] Fareyle üzerine gelme ve basma renkleri anında değişir (0.1.x gibi); dokunmatikte geçişler kalır; saydama geçişte gri ara renk yok.
- [x] `release/0.2.x` dalında 0.2.1 (commit 3c9d77a698) ve kit main'de (1.0.0 çalışması) aynı düzeltme; testler yeşil.
- [x] Kullanıcı 0.2.1 Release'ini `release/0.2.x` dalına açtı; uygulama sürüm numarasına geçti.

### K-05 Kit 0.2.2: sağ tık menüsü başka yere tıklayınca yanıp sönmesin · 1 · [O] · bitti (DeX'te denenecek)
- [x] Menü kapanırken kendi yerinde solar (önceden satırın köşesine sıçrıyordu); kapanırken tık yakalamaz.
- [x] Dışarıya sol tık yalnızca menüyü kapatır (alttaki satır seçilmez); sağ tık eskisini kapatıp yenisini tıklanan yerde açar; Esc kapatır.
- [x] `release/0.2.x` dalında 0.2.2 (commit 1b7e656ba0) ve kit main'de (1.0.0) aynı düzeltme; testler yeşil.
- [x] Gerek kalmadı: uygulama doğrudan kit 2.3.0'a geçti (K-06).

### K-06 Kit 2.3.0'a geçiş · 5 · [O] · bitti (telefonda ve DeX'te denenecek)
- [x] `desktopKit = "2.3.0"` (JitPack etiketi derledi); derleme ortamı kitin istediği gibi: AGP 9.4.1, Gradle 9.8.2, Kotlin 2.4.20, Compose BOM 2026.09.00, compileSdk 37, minSdk 34, targetSdk 36, activity-compose 1.13.0, Robolectric 4.17. CLAUDE.md "Sürümler" güncel.
- [x] Uygulamanın kendi bileşenleri kitinkilerle değişti: alt sayfa (`AppSheet` artık kitin `GlassBottomSheet`'i üstünde ince bir sarmalayıcı; `SheetHost` ve sayfa hareketi silindi), sıralama sayfası `MoreSheet`, kitap sayfasının eylemleri `DeskListRow`, `ConfirmDialog` ve raf pencereleri `DeskDialog`, açılır listeler `MenuButton`, birleştirmedeki onay satırları `CheckboxRow`, seçim işareti `DeskCheckbox`, geri al ve "güncellendi" çubukları kitin bildirimleri, `isPhone()`/`isCompactLayout()` kitin genişlik sınıfı.
- [x] Kitte karşılığı olmayanlar kaldı: FAB, tam genişlikte segment seçimi (kitin `SegmentedChoice`'u seçenekleri yaymıyor), öneri açılır listesi (kitin menüsü klavye odağını alıyor), telefon formunun alt düğme çubuğu, kabuk dışındaki ekranların başlığı, kitap satırlarının "Fiş" görünümü.
- [x] Telefonda listeler cam alt çubuğun altından akar (`rememberShellContentPadding`), FAB çubuğun üstünde; satırlar sırayla gelir (`listAppear`); uygulamanın metin kutuları klavyeyi açık tutar (`keepsKeyboardOpen`).
- [x] Bütün özellikler yerinde (arama, kütüphane, raflar, ekleme/düzenleme ve öneriler, birleştirme, yedekler, dışa aktarma, ad düzeltme, güncellendi notu, geri al, kısayollar, F2/Del, çoklu seçim, sağ tık menüleri); testler yeşil, değişen ekran görüntülerine bakıldı ve başvurular yenilendi.
- [ ] Telefonda: alt sayfaların klavyenin ve gezinme çubuğunun üstünde açılması, aşağı çekip kapatma, listelerin camın altından akması, geri al bildirimi.
- [ ] DeX'te: geri al bildirimi, pencerelerin Esc/× düğmesi, açılır listeler.

### K-07 Kit 2.4.0: ayrıntı geçişinde iki sayfa üst üste binmesin · 1 · [O] · bitti (telefonda denenecek)
- [x] Telefonda açılan sayfa saydam değil, sağdan listenin üstüne kayar; liste yalnızca kararır. Kapanış ve geri hareketi aynı ilkeyle.
- [x] Tablet/DeX'te solmalar sırayla (önce eski söner, sonra yeni belirir).
- [x] Kit testleri her karede iki sayfanın karışmadığını denetliyor; uygulamada değişiklik gerekmedi.
- [x] Kullanıcı 2.4.0 Release'ini açtı (11.11.2026; sekmeler arası Geri düzeltmesiyle birlikte); uygulama sürüm numarasına geçti.

### K-08 Kit 2.8.0'a geçiş · 3 · [O] · bitti (telefonda ve DeX'te denenecek)
- [x] `desktopKit = "2.8.0"` (JitPack etiketi); derleme ortamı değişmedi (AGP 9.4.1, Gradle 9.8.2, Kotlin 2.4.20, BOM 2026.09.00, compileSdk 37, minSdk 34, targetSdk 36).
- [x] Renkler: metin kutularının kenarı (`controlBorder`) Kâğıt, Gece okuması ve OLED temalarında her yüzeye en az 3:1; `overlayScrim`/`onOverlay` sıcak tonlarda; `AppPaletteTest` denetliyor.
- [x] Kitin karşılığı olanlar kitinkiyle değişti: uyarı kartları (`NoticeCard`) → `StatusBanner`; telefonun yüzen düğmesi (`AppFab`) → `ShellPrimaryAction`; DeX tablosunun seçim çubuğu → kitin `SelectionBar`'ı.
- [x] Kalanlar ve nedeni: `FormField` (kitin metin kutusu klavyeye büyük harf başlatmayı söyleyemiyor: raf kodları büyük harfle, adlar büyük harfle başlar), tam genişlikte segment seçimi, öneri listesi, telefon formunun alt düğme çubuğu, kabuk dışı ekranların başlığı, kitap satırlarının Fiş görünümü. `FormField` ve arama kutusu kitin 2.8.0 metin kutusu gibi çizilir.
- [x] Telefonda Ara, Kütüphane, Raflar ve açık raf listesi parmakla aşağı çekilince iki dosya yeniden okunur (F5 ve otomatik okumalar duruyor); DeX'te uzun listelerde fareyle kaydırma çubuğu.
- [x] Geri al bildirimi 8 sn, "güncellendi" notu 5 sn (kit sürümünden önceki süreler); imleç üstündeyken süre durur.
- [x] Satırlar yalnızca öteki listeye geçince sırayla gelir; ekran ya da raf açılınca hemen görünür (kitin yeni kuralı).
- [x] Klavye: tablo tek Tab durağı, içinde oklar; F2, Del, Enter, Ctrl+A, çoklu seçim ve Ara'nın ↑↓/Enter/Esc'i kodda aynı yolla çalışıyor (denemesi DeX'te). Testler yeşil (567c75b ilk seferde); 58 değişen ekran görüntüsüne açık ve koyu, telefon ve DeX bakıldı, başvurular yenilendi.
- [ ] Telefonda: aşağı çekip yenileme, yüzen düğmenin kaydırınca küçülmesi ve klavye açılınca gizlenmesi.
- [ ] DeX'te: kaydırma çubuğu, simge düğmelerinin ipuçları, tablonun seçim çubuğu, fare üstündeyken bildirimin beklemesi.

### S-41 Telefonda form kaydırınca başa atlıyor · 2 · [O] · bitti (telefonda denenecek)
- [x] Neden: S24 kaydı kare kare incelendi (dokunma noktası ve içeriğin kayması, 108 kare/sn). Form kendiliğinden başa dönmüyor: her dönüşte parmak hızla aşağı kayıyor (ekranda ~930'dan ~1670 piksele); form ekranın yalnızca ~1,4 katı uzunluğunda, hızlı her kaydırma bir uçtan öbürüne gidiyor. Asıl kusur: kabuğun alt gezinme çubuğu formun "Vazgeç / Kaydet" çubuğunun altında duruyor, kaydırınca kayıp gidip geliyor, gidince altında çubuk boyu boş şerit kalıyordu; form zıplıyormuş gibi görünüyordu. Odaktaki alanın görünüme çekilmesi (klavye kapalıyken) olmuyor.
- [x] Telefonda Ekle, Düzenle ve Excel birleştirme açıkken alt gezinme çubuğu görünmez (kit 2.9.0 `HideBottomNavigation()`, `AppShell.OverlayPage`); form sistem çubuğuna kadar uzar, kaydırırken yüksekliği değişmez, kapanınca çubuk geri gelir. Kurulum ve sütun eşleme zaten kabuğun dışında. Tablet ve DeX değişmedi.
- [x] Form parmağın bıraktığı yerde kalır; imleç Kitap adı'nda ve klavye kapalıyken de (`PhoneFormScrollTest.theFormStaysWhereTheFingerLeftIt`; düzeltmeden önce de geçti).
- [x] `PhoneFormScrollTest.theBottomNavigationIsNotShownUnderThePhoneForm` düzeltmeden önce CI'da kırıldı (`repro/s-41` dalı), düzeltmeyle geçiyor.
- [x] Klavye açıkken Vazgeç/Kaydet formun sonunda; Yazar/Yayınevi önerileri yerinde (testler); değişen ekran görüntülerine (telefonda Ekle, Düzenle, birleştirme) bakıldı, DeX görüntüleri aynı.
- [ ] Telefonda: form kaydırınca yerinde kalıyor, alttaki çubuk görünmüyor, form kapanınca çubuk geri geliyor.
- [x] Kullanıcı kit 2.9.0 Release'ini açtı (13.11.2026, etiket `2a6c41a7e7`; PR #14 ve #16 içinde); `desktopKit = "2.9.0"`.

### S-42 Telefonda alt çubuğun altından liste görünüyor · 1 · [O] · bitti (telefonda denenecek)
- [x] Neden: S24 ekran görüntüsünde yalnızca en alt piksel satırı (2339) camsızdı. Kitin camı (Haze) bulanıklığı küçültülmüş kopyada yapıp büyütür; yuvarlama kopyayı pencerenin kenarında 0,52 piksel kısa bıraktı (alt cam 339 px, yoğunluk 3). Uygulamada kabuğu kaydıran ya da dolgulayan bir şey yok.
- [x] Kit 2.9.0 (PR #16, commit `2a6c41a7e7`): cam altına saydamsız renk; sistemin alt payları tutmazsa da kabuk kenara kadar kaplar. Tablet ve DeX görünüşü aynı.
- [x] Kitin `WindowEdgeTest`'i düzeltmeden önce CI'da kırıldı, sonra geçti (üç düğme, hareketle gezinme, çubuklar gizliyken, gizli alt gezinme, 1440 px, tutmayan paylar). Uygulamada `PhoneWindowEdgeTest`.
- [x] Durum çubuğunun altı (üst kenar) ve Ekle/Düzenle formunda sistem çubuğunun altı da denetlendi.
- [ ] Telefonda: Kütüphane'de liste kaydırılırken ve dururken ekranın en altında, düğmelerin altında yazı çizgisi görünmüyor.
- [ ] Telefonda: Ekle/Düzenle açıkken ve alt sayfa (kitap sayfası) açıkken de en alt satırda liste görünmüyor.

## Sürüm 1.5.0 (27.12.2026): taşıma, Alınacaklar, baştan aşağı inceleme

Kaynak: kullanıcının 27.12.2026 isteği (bir adet taşıma; Alınacaklar sayfası; arayüzün ve işlevlerin baştan aşağı incelenip sorunların çözülmesi). İşler alt ajanlarla yapıldı (Opus ve Sonnet; orkestratör Fable). Beş inceleme (saklama/Excel, mantık, tablet/DeX, telefon, metinler) 108 bulgu çıkardı; çoğu başarısız olan bir testle doğrulandı ve o testler düzeltmeyle birlikte depoya girdi. Derleme ve testler bu oturumda yerelde çalıştı (`tools/dev/setup_local_build.sh`).

### S-43 Taşıma: birden fazla adet varsa biri taşınır · 3 · [O] · bitti (tablette ve telefonda denenecek)
- [x] "Taşı": Adet 1'den büyükse soru "Birini taşı (N kalır)" / "Hepsini taşı (N)" / "Vazgeç"; tek geri alma adımı.
- [x] Eski listedeki adet, kopya yeni dosyaya yazılmadan düşmez (`Change.waitFor` artık `Edit`'te de var); geri alma ters sırayla bekler; yedekten geri yükleme bekleyen öteki yarıyı da düşürür (önceden kitap iki dosyadan da çıkabiliyordu).
- [x] Taşınan kitap yeni listeye rafsız gelir (iki kütüphanenin rafları ayrı; eski kod öteki listede olmayan bir raf oluşturuyordu). Hedefte aynı kitap varsa adedi artar, rafı değişmez. (Orkestratör kararı; kullanıcıya bildirildi.)
- [x] Düzenleme formunda "Kimin" değişince: adet aynı kaldıysa aynı soru; adet düşürüldüyse o kadarı taşınır, kalanı eski satırda durur.
- [x] Dosyalardan birinde uygulamanın tanımadığı bir sütun varken taşıma hiç yazılamıyor, o listenin sonraki değişikliklerini de tıkıyordu: hücreler başlık adına göre taşınır; taşınamayan dolu hücre soruda söylenir.
- [ ] Tablette: 3 adetli bir kitabı "Birini taşı" ile taşı; MKE'de 2, Barış'ta 1 (rafsız) olmalı; "Geri al" eski hâline döndürmeli.

### S-44 Alınacaklar sayfası · 8 · [O] · bitti (tablette ve telefonda denenecek)
- [x] Liste kişinin kendi Excel dosyasında `Alınacaklar` adlı ikinci sayfada durur (Kitap Adı, Yazar, Yayınevi, Not; kullanıcının eklediği sütunlar korunur). Liste boşsa sayfa yazılmaz. Kitap listesinin sayfası değişmez. (Orkestratör kararı; kullanıcıya bildirildi: telefonda ve tablette aynı liste görünsün, yedeği alınsın diye.)
- [x] Sayfa: DeX ve tablette tablo (sıralama, sağ tık menüsü, Enter/F2/Del), telefonda liste ve alttan açılan sayfa; MKE | Barış seçimi; boş liste ve "değiştirilemiyor" durumları (.csv dosya, okunamayan sayfa).
- [x] Kitap bir kütüphanede zaten varsa satırda "MKE'de var · C2" yazar; formda bilgi olarak, aynı kitap listedeyse engel olarak gösterilir.
- [x] "Aldım": dolu gelen Kitap ekle formu (raf yazılabilir); kaydedince kitap kütüphaneye eklenir ve listeden çıkar, tek geri alma adımı, tek yazma.
- [x] Ara'da "iki kütüphanede de yok" durumunda "Alınacaklara ekle"; Alınacaklar'da Ctrl+N, her yerde Ctrl+Shift+N.
- [x] Gezinme: kenar çubuğunda Raflar'dan sonra; telefonda alt çubuk Ara, Kütüphane, Raflar, Alınacaklar ve kitin "Daha fazla" sekmesi (Ayarlar orada; kit en çok 4 sekme alıyor).
- [x] Eski sürüm (1.4.2) bu sayfayı düz metin olarak taşır, yeni sürüm yine okur. CI örnek `Benim.xlsx`'i iki sayfayla üretip openpyxl ve LibreOffice ile açar.
- [ ] Telefonda: bir kitap ekle, tablette göründüğünü gör; "Aldım" ile kütüphaneye geçir; Excel'de dosyayı açıp iki sayfaya bak.

### S-45 İnceleme: saklama, Excel, arama ve birleştirme · 8 · [O] · bitti (gerçek dosyalarla denenecek)
Veri kaybı ya da yazılamayan liste (hepsi testle doğrulandı, düzeltildi):
- [x] Başlıksız bir sütuna (son başlığın sağına) yazılan metin ilk yazmada siliniyordu; artık okunur ve korunur. Boşalan başlıksız sütun listeyi yazılamaz bırakmaz.
- [x] Yarıda kesilen bir yazma belgeyi 0 bayt bıraktıysa sonraki deneme yalnızca bekleyen kitabı yazıp listeyi siliyordu: boş belge, daha önce kitap okunmuş bir liste için "yeni liste" sayılmaz.
- [x] Dosyaya ulaşmış ama doğrulanamamış bir yazma ikinci kez uygulanıyordu (adet ikiye katlanır, ikinci satır silinir): her yazma önce cihaza not edilir (`WriteJournal`), sonraki denemede dosyanın özetine bakılır; yazmadan hemen önce dosya bir kez daha okunur.
- [x] Geri alma ya da silme, öteki kişinin o sırada eklediği adetleri de götürüyordu: yalnızca kullanıcının adedi düşer, "farklı işlendi" notu çıkar.
- [x] Aynı dosya iki liste için seçilebiliyor, taşınan kitap kayboluyordu: reddedilir.
- [x] Tarih biçimli hücreye yazılmış ISBN, dolu depolama ya da sağlayıcı hatası uygulamayı her açılışta kapatıyordu.
- [x] Sonunda boşluk olan sayfa adı, yapıştırılan denetim karakteri, "Kitap/Yazar" adlı bir kitap listeyi kalıcı olarak yazılamaz yapıyordu.
- [x] Aynı kitabın başka raftaki satırı ekleme, birleştirme ve geri almada tek satıra eziliyordu: eklenen kitap yalnızca rafı, yayınevi, yılı ve ISBN'i uyuşan satıra katılır, yoksa ayrı satır olur; katılırken boş alanlar dolar, not eklenir; geri alma satırı aynen geri koyar (ARCHITECTURE 7).
- [x] İmzalı sütununa yazılmış serbest metin siliniyordu: imzalı sayılır, metin Not'a gider.
- [x] Yedekten geri yüklemeden sonra eski "Geri al" listeyi bozuyordu; yazma sırasında geri yüklenen yedek üstüne yazılıyordu.
- [x] Seçili sayfa Excel'de yeniden adlandırılınca uygulama sessizce başka sayfayı kullanıyordu: sorar.
Arama ve birleştirme:
- [x] Türkçe harfli sorgu, Türkçe harfsiz yazılmış kitabı bulur (alt sırada); rakamlı sözcükte yazım toleransı yok ("1984" ≠ "1985"); 200 sonuç sınırı gruplamadan önce kesip sayıyı ve sahibi yanlış gösteriyordu; yabancı harfler (Žižek) katlanır.
- [x] Birleştirme: imza işareti ve adet dosyadan silinmez; satır sırası sonucu değiştirmez; "Birinci/İkinci Kitap", "A/B cildi" yazım hatası sayılmaz; yazım hatası eşleşmesi sorulur; yalnızca büyük/küçük harf ya da boşluk farkı değişiklik sayılmaz.
- [x] "Yazar Adı", "Raf Kodu", "Basım Tarihi" gibi başlıklar tanınır; başlığın üstünde kalan kitaplar kaybolmaz.
- [ ] Gerçek dosyalarla (kopya üzerinde): fix-store raporundaki beş adım (ekleyip hemen kapat; çevrimdışı ekle-sil; Excel'de aynı anda düzenle; binlerce kitapla yazma süresi; geri yüklemeden sonra "Geri al" yok).

### S-46 İnceleme: arayüz ve metinler (telefon, tablet, DeX) · 8 · [O][S] · bitti (cihazlarda denenecek)
- [x] Kütüphane tablosu (DeX): fare tıklamasından sonra F2/Del çalışmıyor, oklar ile işaretli satır ayrışıyordu; artık tuşlar işaretli satırlara uygulanır (oklar, Home/End, PgUp/PgDn, Shift, Ctrl+A, Esc, Enter, F2, Del, Menü tuşu). Birkaç satır seçiliyken silme hepsini tek soruyla siler.
- [x] Raf sütunu doğal sırada, boşlar sonda; sıralayınca liste baştan; sıralama ekran değişse de kalır; tablette dokununca kitabın sayfası; Enter ve çift tıklama düzenler.
- [x] Raflar: "Raftaki diğer kitaplar" yanlış rafı açıyordu; geniş ekranda Geri önce eklemeyi bitirir sonra rafı kapatır; raf listesi yerinde kalır; kitap ekleme paneli bütün sonuçları gösterir ve "hepsini koy" 50'de kesmez; "0 kitap" alt başlığı yok; uzun raf adı kısalmaz; raf satırında sağ tık menüsü.
- [x] Ara: uzun raf adı kitap adını ezmez; açılan sonuçta "Rafa koy…" ve "Kopyala", sağ tık menüsü; Tab düğmelere geçer, F2 düzenler; açık sonuç ekrandan çıkıp dönünce durur.
- [x] Formlar ve kabuk: düzenleme formunda yazılanlar tema/yazı boyu/pencere değişince geri dönüyordu; form açılıp kapanınca arama metni, liste, sıralama, açık raf kayboluyordu; yarım form sormadan kapanıyordu; Kitap ekle'nin tablet ve DeX'te çıkışı yoktu; kurulum ekranında Ctrl+K uygulamayı kapatıyordu; metin yazarken Ctrl+Z kitabı geri alıyordu; onay pencerelerinde Enter vazgeçiyordu.
- [x] Telefon: geri tuşu sütun seçmede ve yeniden açılan kurulumda uygulamadan çıkıyordu; Ayarlar'daki sonuç cümleleri görünmeyen yerde çıkıyordu; "Kaydet"ten sonraki soru ekran dışında kalıyordu; kısayol listesi telefonda gösterilmez; ISBN alanı harf alır.
- [x] Metinler: 16 bulgunun 13'ü (yanlış düğme adı, F5 diyen uyarı, çelişkili birleştirme cümlesi, "kopya/adet", "Kitaplık/Kütüphane", "Sütunları eşle" → "Sütunları seç", tırnaklar, tarih dili).
- [ ] DeX'te: tabloda tıkla, F2; iki satır seç, Del; Ara'da bul → Enter → Tab → Düzenle → Esc: arama yerinde.
- [ ] Telefonda: Ara → sonuç → Düzenle → geri: arama yerinde; yarım forma geri basınca soruyor.

### S-47 Bağımsız gözden geçirme (işi görmemiş ajanlar) · 5 · [O][S] · bitti (cihazlarda ve gerçek dosyalarla denenecek)
İş bitince üç ajan, yapılanı görmeden baştan inceledi: veri katmanı (15 bulgu, R-1…R-15), arayüz (2 bulgu R-U1, R-U2 ve 4 görsel not), veri katmanındaki son düzeltmeler (5 bulgu, D-1…D-5). Bulgular başarısız olan testlerle geldi; testler depoda (`store/ReviewStoreTest`, `ReviewFuzzTest`, `ReviewDeltaTest`, `ReviewActivityTest`, `ui/ReviewFlowsTest`, `ui/UndoToastsTest`).
- [x] Telefonda "Geri al" bildirimi formun "Kaydet" düğmesinin üstüne düşüyordu; oraya dokunmak önceki değişikliği geri alıyor, formu kaydetmiyordu. Telefonda form açıkken bildirim gösterilmez, form kapanınca gösterilir (R-U1).
- [x] DeX'te Ara'da taşıma ya da silmeden sonra ilk Ctrl+Z arama metnini siliyordu: bildirim ekrandayken ve o arada yazılmadıysa Ctrl+Z kitabı geri alır (R-U2).
- [x] İçinde kitap bilgisi olmayan satır (yalnızca raf yazılı ayraç) taşınınca öteki listeyi kalıcı olarak yazılamaz yapıyordu: taşınmaz, "Bu satır taşınamaz" (R-1).
- [x] Taşımanın geri alınması, o arada Excel'de sütun eklenmiş ya da çıkarılmışsa listeyi tıkıyor ya da başkasının yazdığı hücreyi siliyordu: yalnızca değişen hücreler geri konur (R-2).
- [x] Yazma notu: yeni not güvenle yazılmadan eskisi silinmez; eski bir not eski listeyi geri getiremez; kesilen yazmalar yedekleri doldurmaz; yarım yedek yedek sayılmaz; `pending.json` diske yazılmadan listeye yazılmaz; sonu bilinmeyen bir yazma varken liste iki kez sayılmaz (R-3, R-4, R-5 ve kesinti testinin uygulamanın kendi dosyalarında bulduğu üç hata).
- [x] Başarısız geri yükleme seçilen yedeği silmez (R-6); dışa aktarma ve "yeni liste" bir listenin kendi dosyasının üstüne yazamaz (R-7); aynı dosyayı iki kez birleştirmek adet eklemez (R-8); başka bir sayfanın en altındaki tek hücre yazmayı durdurmaz (R-11); çok büyük adet eksiye dönmez (R-13); sayfa ve sütun eşlemesi bir okuma ya da yazmanın başında bir kez alınır (R-15).
- [x] Listenin sayfası adıyla hatırlanır: Excel'de önüne konan sayfa liste sanılmaz (R-9), 1.4.2'den güncellenen cihazda da (D-1); liste yeni bir sayfaya taşınmışsa izlenir (D-4); "sayfayı seç" sorusunda sayfalar gösterilir (D-2); görülmeden ulaşmış bir yazmadan sonra liste okunmaya devam eder (D-3).
- [x] Adet'e yazılan "2 tane" 2 okunur; sayı olmayan söz Not'a gider (R-10'un adet kısmı). Yan etki: "3 cilt" 3 adet sayılır, söz Not'a yazılır.
- [ ] Açık, testleri `@Ignore` ile duruyor: başlık satırının üstündeki satır ilk yazmada düşer (R-10'un kalanı; yazıcının başlık üstünü koruması gerekir); taşınan hücre, o arada hedef dosyaya sütun girdiyse yanlış başlığın altına düşebilir (R-12); 1.4.2'de "2 tane" yazılı satırda bekleyen adet değişikliği güncellemede bir fazla yazılır (D-5: güncellemeden önce bekleyen değişiklik kalmasın). R-14 reddedildi (o duruma hiçbir ekrandan varılamıyor).
- [ ] Açık, küçük: "Temizle" ve aramayı silme Ctrl+Z için yazma sayılmaz (bildirim ekrandayken hemen ardından Ctrl+Z kitabı geri alır); telefonda donanım klavyesiyle form açıkken Ctrl+Z bildirimsiz geri alır; 1280x720 tablette rafa kitap eklerken 2,5 sonuç görünür; `phone-light.png`, `phone-dark.png`, `dex-light.png`, `dex-dark.png` artık ulaşılamayan bir yer tutucuyu gösterir; `phone-light-setup-bottom.png` kaydırmadan çekiliyor; birkaç kitabın silinmesi geri alınınca kitaplar listenin sonuna gelir; birleştirmede "N kitap eklendi" sayısı, dosyanın iki satırı tek satıra katlanınca fazla çıkabilir; dolu cihazda bekleyenler kaydedilemeyince de "Yedek alınamadı" yazar.
- [ ] Telefonda: kitap ekle, hemen ikincisini yazıp "Kaydet"e dokun: ikisi de listede olmalı; formu kapatınca "Geri al" bildirimi çıkmalı.

### K-09 Kit için notlar · [F] · bekliyor (kit deposunda düzeltilir, Release gerekir)
- `components/Sheets.kt` `GlassBottomSheet` (2.9.0): `MoreStyle.Sheet` ile kapalı sayfa hep bileşimde; ilk `LaunchedEffect` 0'dan 0'a "animasyon" yapar, bir an `showing` doğru olur, sayfanın yüzeyi odağı alır: uygulama açılınca arama kutusunda imleç olmaz. Düzeltme: `progress.value == 0f` iken çıkış animasyonunu atla. O zamana kadar uygulama `MoreStyle.Screen` kullanır ("Daha fazla" bir sayfa açar).
- `DenseTable`: satır fare tıklamasıyla odak almıyor, okların vardığı satır uygulamaya bildirilmiyor; uygulama Kütüphane ve Alınacaklar tablolarında kendi seçimini ve odak hedefini tutuyor (yaklaşık 60'ar satır). Odaklanan satır geri çağrısı ve tıklamada odak bunu gereksiz kılar.
- Alt çubuk en çok 4 sekme alıyor; beşinci ekran "Daha fazla"ya düşüyor.
- Bildirimin yeri (`shell/DesktopShell.kt`, `toastBottom`): alt gezinme gizliyken bildirim pencerenin en altına, formun düğme çubuğunun üstüne düşüyor. Uygulama telefonda form açıkken bildirim göstermiyor (S-47). Geniş pencerede en uzun bildirimin (560 dp) yazısı form düğmelerini kısmen örtebiliyor, dokunma boşa gidiyor ("Geri al" hiçbir düğmenin üstüne gelmiyor): fareyle 900x700 ve 700x600'de Kaydet, 1280x720 ve 1000x600'de Temizle/Vazgeç; dokunmatikte 1280x800 ve 740x924'te Kaydet, 1480x924'te Temizle/Vazgeç; 1920x1080 ve 1280x800 (fare) ile 924x1480'de örtüşme yok. Kit, bildirimi içeriğin kendi alt çubuğunun üstüne koyabilmeli (alt boşluk verilebilmeli).

### 1.5.0'da bilerek yapılmayanlar
- İki dosyanın ayrı işlerde okunması (bir dosya yanıt vermezse öteki de bekler; S-24), kesmeden yazan sağlayıcı ve `*/*` dosya seçimi (kuşku, cihazda denenmeli).
- İngilizce arayüzde sütun adlarının Türkçe kalması ve İngilizce çoğullar ("1 books"); sayılarda binlik ayraç tutarlılığı.
- Ara'da "Raftaki diğer kitaplar" ve Hepsi/MKE/Barış süzgecine klavyeyle erişim.
- Denetçilerin fikirleri: Kütüphane'de süzme alanı; seçili liste ve sıralamanın oturumlar arasında hatırlanması; Ctrl+1/2/3; toplu "öteki listeye taşı"; "rafı yazılmamış" hızlı süzgeci; son 10 yedeğe ek günlük yedek; bekleyen değişikliklerin tek tek vazgeçilebilir listesi; arka arkaya düzenlemelerin tek yazmada toplanması; Alınacaklar'ın Ara sonuçlarında görünmesi.

## Sıraya konmayı bekleyenler

### W-01 Windows sürümü (babanın bilgisayarı için) · [F] · bekliyor (kullanıcı desktop-kit 1.0.0'ı bitirince)
Kararlar (29.10.2026):
- Dil: Kotlin + Compose Multiplatform. Android uygulamasının mantığı (Excel okuyucu/yazıcı, arama, birleştirme, güvenli yazma, raflar) ortak modüle taşınır; Windows arayüzü DeX düzeninin birebir aynısı.
- Görünüm: desktop-kit Android + Windows (masaüstü) çalışacak hâle getirilir; kullanıcı 1.0.0'ı bitirene kadar kite dokunulmaz, sonra kullanıcı kitte değişiklik yapmaz.
- Dosyalar: bilgisayardaki Google Drive programının klasöründen Babam.xlsx ve Benim.xlsx seçilir; telefon ve tabletle aynı dosyalar, aynı güvenli yazma kuralları (Android ve Windows aynı anda kullanılabilir).
- Kurulum: GitHub Actions'ta üretilen .msi (imzasız; ilk kurulumda Windows uyarısı).


Bir sonraki sprint planlanırken sıraya konur.

### S-30 Ara ekranı: daha sade ve kullanışlı sonuçlar · 3 · [O] · bitti
Kaynak: kullanıcının 12.10.2026'da telefondan gönderdiği "dostoyevski" araması (`docs/design/geri-bildirim-2026-10-12-ara.jpg`). Bu hikâyeye kadar ekranda değişiklik yapılmaz.
- [x] Yazılar küçülür (raf kodu 20 sp, kitap adı 17 sp; CLAUDE.md güncellendi): kartta "Babam · Raf …" satırı ve "Raf yazılmamış" gereğinden büyük (şu an 36 sp; "Raf yazılmamış" iki satıra taşıyor). Raf kodu yine öne çıkar ama ölçü küçülür. CLAUDE.md'deki "raf yazısı en az 32 sp" kuralı kullanıcıyla yeni ölçü kararlaştırılınca güncellenir.
- [x] Listede bir sonuca basınca bilgi en üstteki karta taşınmaz: basılan satır olduğu yerde açılır, ayrıntı (kimde, hangi raf, adet, imza, not) orada görünür. Üstteki büyük kart kaldırıldı.
- [x] Satırda kütüphane adı ("Babam") ve raf ("Raf yazılmamış" / "Raf C2") yan yana değil üst üste durur; kitap adı ve yazara yer kalır, "DOSTO…" gibi kesilmez.
- [x] Arama sonuçlarında "2 adet" gösterilmez; adet yalnızca Kütüphane ekranında (S-20) ve açılan ayrıntıda görünür. ("İmzalı" küçük etiket olarak kaldı; öneri kullanıcıya iletildi.)
- [x] Klavyeyle: ↑↓ satır seçer, Enter seçili satırı açar ve kapatır.
- [x] Telefon (dikey) ve DeX, açık ve koyu ekran görüntüsü. (Kullanıcının telefonda yeniden bakması bekleniyor.)

## Sonraki sürüm (şimdi yapılmayacak)

- ISBN barkod okutma (çevrimdışı ZXing; ML Kit yok).
- "Ödünç verdim" işareti.
- İkiden fazla kütüphane.
