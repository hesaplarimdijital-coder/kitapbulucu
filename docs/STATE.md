# Durum

Karar (22.10.2026): arayüzde listeler MKE ve Barış adıyla görünür; dosyalar (`Babam.xlsx`, `Benim.xlsx`), sayfa adı ve iç adlar Babam/Benim olarak kalır.

Son güncelleme: 27.12.2026, sürüm 1.5.0, kit 2.9.0 (Release açık; etiket `2a6c41a7e7`).

## Şu an

- Uygulama: Kitap Bulucu, paket `com.hesaplarimdijital.kitapbulucu`, sürüm 1.5.0. Depo: `hesaplarimdijital-coder/kitapbulucu` (herkese açık). Kit deposu `hesaplarimdijital-coder/desktop-kit` (push yetkisi var; etiket gönderilemez).
- **1.5.0 (27.12.2026)**, kullanıcının üç isteği tek oturumda (BACKLOG S-43…S-47, K-09):
  - Taşıma: Adet 1'den büyükse biri taşınır ("Birini taşı" / "Hepsini taşı"); taşınan kitap rafsız gelir; `Change.waitFor` her değişiklikte (`store/BookMove.kt`).
  - Alınacaklar sayfası: kişinin dosyasında `Alınacaklar` adlı ikinci sayfa (`model/Wishes.kt`, `Change.list`, `LibraryState.wishes`), ekran `ui/wishes/`; "Aldım" kitabı kütüphaneye geçirir; Ara'dan "Alınacaklara ekle".
  - Baştan aşağı inceleme: beş denetim (saklama/Excel, mantık, tablet/DeX, telefon, metinler) 108 bulgu çıkardı; düzeltilenler S-45 (veri güvenliği, arama, birleştirme) ve S-46'da (arayüz, metinler). Yapılmayanlar BACKLOG "1.5.0'da bilerek yapılmayanlar"da.
  - Bağımsız gözden geçirme (S-47): iş bitince, yapılanı görmemiş üç ajan baştan baktı (veri katmanı, arayüz, veri katmanına sonradan girenler); 22 bulgunun 17'si düzeltildi, 2'si kısmen (R-10, R-15); R-12 ve D-5 açık, R-14 reddedildi. En önemlileri: telefonda "Geri al" bildirimi formun "Kaydet"inin üstüne düşüyordu (dokununca önceki değişiklik geri alınıyor, form kaydedilmiyordu); kitap bilgisi olmayan satırın taşınması öteki listeyi kalıcı olarak tıkıyordu; taşımanın geri alınması Excel'de sütun değişmişse listeyi tıkıyordu; Excel'de öne konan sayfa liste sanılıyordu. Açık kalanlar ve küçük notlar S-47'nin sonunda.
  - Yeni parçalar: `store/WriteJournal.kt` (her yazma önce cihaza not edilir), `ui/FormHost.kt` (açık ve yarım formlar), `ui/library/TableMarks.kt` + `TableInput.kt` (tablonun tuşları), `tools/dev/setup_local_build.sh` (yerel derleme).
  - Testler 344'ten 865'e (4'ü açık bulguların testi, `@Ignore`), başvuru görüntüleri 85'ten 145'e çıktı; hepsi yerelde çalıştırıldı (ekran görüntüleri CI ile birebir), `assembleRelease` yerelde derlendi. Gerçek cihazda ve Drive'da hiçbir şey denenmedi.
- Sprint 0–6 bitti (kullanıcı "bitene kadar durma, ara mesaj verme" dedi; [F] işler S-23 ve S-27 de Opus ile yapıldı). Açık kalanlar yalnızca kullanıcı denemeleri.
- Uygulama: kurulum, arama, kitap ekleme (Kütüphane'de "+" ve Ctrl+N), silme/düzenleme/taşıma, geri alma, kütüphane tablosu, raflar ve raf doldurma, alınacaklar (Ctrl+Shift+N), Excel birleştirme (Ctrl+Shift+O, Ayarlar), yedekten geri yükleme, bekleyen değişiklikler, tek Excel olarak dışa aktarma, Ctrl+O.
- APK: `ci/apk` dalında `kitapbulucu.apk`; `ornek/` altında örnek dosyalar. Ekran görüntüleri `ci/screenshots`; başvuru görüntüleri `app/src/test/screenshots/` (145 görüntü).
- Kod haritası: `xlsx/`, `model/`, `text/` (TurkishText, Fold, Cleaning), `search/`, `importing/MergePlan`, `store/` (… LibraryStore: restore, exportTo, backupBookCount, mergeDecisions), `ui/` (AppShell, AppShortcuts, Controls + CheckRow, DataSection, BookActions, FilePicker, LibraryTexts, setup/, search/, add/, library/, shelves/, importing/, theme/), `App.kt`.
- K-01 bitti; K-02 bitti (kit 0.1.2: `type` kancası, klavye açıkken alt çubuk gizli, `DenseTable` çoklu seçim). Kit 0.2.0'dan beri tablet/DeX'te +1 sp'yi kabuk veriyor (`largeWindowTextStep`); kabuk dışındaki ekranlar `LargeWindowText` ile aynı boyutta. `AppFonts.type` kitin temel boyutlarıdır (testler kullanır).
- Raflar (S-33…S-35): `store/ShelfCatalog` (cihazda `files/library/shelves.json`, kişi başına), Raflar ekranında Yeni raf / Adını değiştir / Rafı sil / Kitap ekle; Kütüphane'de "Rafa koy…" bir ya da birçok kitap (Ctrl/Shift, dokunmatikte "Seç").
- Çalışma biçimi: sprint yok; Opus orkestratör, işler alt ajanlarla (CLAUDE.md). Aynı depoda paralel ajanlar ayrı klonlarda çalışır (`git clone /home/claude/kitapbulucu …`), yeni metinler ayrı `strings_*.xml` dosyalarına yazılır.
- 27.12.2026 oturumu (kullanıcı öyle istedi): orkestratör ve danışman Fable; işleri Opus (taşıma, saklama, mantık, tablo, kabuk, arama, Alınacaklar) ve Sonnet (telefon ve metin denetimi, raflar, metinler) ajanları yaptı, takıldıklarında orkestratöre sordular. Sıra: önce yalnızca okuyan denetimler (her bulgu başarısız bir testle), sonra dosya sahipliği ayrılmış düzeltme ajanları (denetçi kendi bulgusunu düzeltti), en sonda işi görmemiş bağımsız gözden geçirmeler (veri katmanı, arayüz; veri katmanına sonradan giren düzeltmeler için bir tane daha) ve bulduklarının düzeltilmesi. Derleme ve testler yerelde, aynı anda tek derleme.
- Kit 0.2.0 (kullanıcı 23.10.2026'da yayımladı): telefonda küçük çubuklar ve kaydırınca gizlenen alt çubuk, chip filtreler, `DetailTransition` (açık raf), öngörülü geri, Android hareketleri. JitPack 0.2.0 etiketini derledi; commit sabitlemesi kalktı.
- Telefon arayüzü (S-36, S-37): `ui/TouchControls.kt` (liste, FAB, alt sayfa, seçim) ve `ui/PhoneLayout.kt` (alt eylem çubuğu, telefon başlığı, boş durumlar). İki dosyada telefon algılama ayrı (`isCompactLayout()` ve `isPhone()`); ileride birleştirilebilir. DeX görüntüleri değişmedi.
- 1.2.0 (29.10.2026): alt sayfa parmakla çekilip kapanır (`AppSheet`, DeskMotion); yazar/yayınevi önerileri (`model/Suggestions.kt`, `ui/SuggestField.kt`); Ayarlar'da tek seferlik "Ad ve yazarları düzelt" (`text/TitleCase.kt`, `store/TitleCaseFix.kt`; tamamı büyük harfli hücreler, TDK'ya göre ve/ile/mı küçük, kısaltmalar ve Roma rakamları büyük; tek geri alma adımı). İmza: gizli değer yoksa CI anahtarı Actions önbelleğinde tutar (ARCHITECTURE 13).
- S-38 (telefon geri bildirimi 2): alt sayfalar `SheetHost` ile uygulamanın penceresinde çizilir (AppShell sarar; kökün safeDrawing boşluğu sayesinde gezinme çubuğu ve klavyenin üstünde); `ShelfFormDialog` imleci sayfa içeriğinde ister. `PhoneForm` + `isKeyboardOpen()`: alt düğme çubuğu klavye açıkken formun sonuna geçer. Ara'da satır yerinde açılır (`LazyListState.reveal`, `revealDelta`: en az kaydırma, başa taşımaz).

- S-41 (1.4.1, 13.11.2026): telefonda Ekle/Düzenle ve birleştirme açıkken alt gezinme çubuğu yok: `OverlayPage` kitin 2.9.0 `HideBottomNavigation()`'ını çağırır (kit PR #14, merge `8f395b87861d8b807bfe40db8a0927edd8e9283a`; kullanıcı 2.9.0 Release'ini açtı, `desktopKit = "2.9.0"`). Kayıttaki "başa atlama" kendiliğinden kayma değil, parmağın hızlı aşağı kaydırmasıydı (kare kare izlendi); asıl kusur formun altında kayıp gelen çubuk ve bıraktığı boş şeritti. `PhoneFormScrollTest`: form imleç Kitap adı'nda, klavye kapalıyken bırakılan yerde kalır (düzeltmeden önce de geçti); alt çubuk form açıkken yok (önce kırıldı).
- S-42 (1.4.2, 13.11.2026): telefonda ekranın son piksel satırında (sistem düğmelerinin altında) listenin sonraki satırı görünüyordu. Neden kitte: cam (Haze 2.0.1) bulanıklığı 0,79 ölçekli kopyada yapıp büyütür, yuvarlama kopyayı alt/sağ kenarda 0,63 piksele kadar kısa bırakır; pencerenin kenarında biten alt cam (S24: 339 px) son satırı boyamıyordu. Kit PR #16 (merge `2a6c41a7e70ea7e53659b39317da48db0635a1d5`, sürüm 2.9.0'da kaldı): cam bulanıklığın altına saydamsız rengini çizer; kök kabuğa `safeDrawing`'in altını bırakır (kesik/sistem çubuğu gezinme çubuğundan uzunsa da kaplanır). Kitin `WindowEdgeTest`'i (PixelCopy donanım çizimi, bulanıklık açık) düzeltmeden önce CI'da kırıldı (2339. satır 1080 px içerik). Uygulamada neden yoktu (MainActivity/AppShell kabuğu kaydırmıyor); `PhoneWindowEdgeTest` uygulamanın kabuğunu aynı pencerede dener (cam yarı saydam: API 34 Robolectric bulanıklığın gürültü gölgelendiricisini derleyemiyor; bulanıklığın kenarını kit testi denetler). Ekran görüntüleri değişmedi (testler camı yarı saydam çizer).
- Kit 2.8.0 (K-08, 13.11.2026): `desktopKit = "2.8.0"`; derleme ortamı değişmedi. Ne neyle değişti: `NoticeCard` → kitin `StatusBanner`'ı (başlık, iki eylem; ton Info/Warning/Error); `AppFab`/`AnimatedFab`/`fabPadding` → `ShellPrimaryAction` (yalnızca telefon yolunda çağrılır, yoksa DeX'in kenar çubuğuna da düğme koyar; listelerin sonundaki boşluğu kabuk ekler, +96 dp kalktı); DeX tablosunun seçim çubuğu → kitin `SelectionBar`'ı (`TableSelectionBar`); palete `controlBorder` (≥3:1), `overlayScrim`, `onOverlay`. Yeni: `PullToRefresh` telefonda Ara, Kütüphane, Raflar ve açık raf listesinde (`LibraryStore.userRefreshing`: yalnızca istenen okumada döner; açılış ve arka plan okumaları göstermez); `Modifier.verticalScrollbar` Ara sonuçlarında, Ayarlar'da, DeX raf listesinde ve birleştirme listesinde (tablo kendisi taşıyor); aramayı temizle düğmesinin ipucunda "Esc". Bildirim süreleri `show(durationMillis)`: geri al 8 sn, güncellendi notu 5 sn. `listAppear` anahtarı kişi (öteki listeye geçince satırlar gelir; ekran ve raf açılınca hemen görünür). `SettingRow`'a denetim adıyla verilir (`control =`). Uygulamada kalanlar ve nedeni: `FormField` (kitin `DeskTextField`'ı `KeyboardCapitalization` almıyor; görünüşü kitin 2.8.0 alanına uyduruldu: yüzey rengi, `controlBorder`, üzerine gelince ton, odakta 2 dp vurgu), `WideSegmentedChoice` (kitin `SegmentedChoice`'u seçenekleri yaymıyor), `SuggestField` açılır listesi (kitte tek değerli öneri alanı yok; `TokenField` çip yapar), `PhoneForm`/`BottomActionBar`, `PhoneHeader` (kabuk dışı ekranlar; alt başlık gerekiyor), kitap satırlarının Fiş görünümü.
- Kit 2.4.0 (K-07, 12.11.2026): `desktopKit = "2.4.0"`; API 2.3.0 ile aynı.
- Kit 2.3.0 (K-06, 04.11.2026): geçiş sırasında yapılanlar; AGP 9.4.1 (yerleşik Kotlin, modülde Kotlin eklentisi yok), Gradle 9.8.2, Kotlin 2.4.20, Compose BOM 2026.09.00, compileSdk 37, minSdk 34 (Android 14), targetSdk 36, Robolectric 4.17 (hâlâ API 34). Ne neyle değişti: `AppSheet` → kitin `GlassBottomSheet`'i üstünde ince sarmalayıcı (sayfa kapanınca eylem çalışır; `SheetHost`, sayfa hareketi ve `SheetHostTest` silindi, yerine `AppSheetTest`); sıralama sayfası → `MoreSheet`; kitap sayfası eylemleri → `DeskListRow`; `ConfirmDialog` ve raf pencereleri → `DeskDialog` (`ConfirmDialog` adı ve `DialogAction` kaldı); `DropdownChoice` → `MenuButton`; `CheckRow` → `CheckboxRow`; `SelectionMark` → `DeskCheckbox`; `UndoBar`/`RefreshBar` → kitin bildirimleri (`rememberToastState`, `DesktopShell(toasts)`, Ctrl+Z ipucu); `isPhone()`/`isCompactLayout()`/`LocalPhone` → `currentWidthClass() == WidthClass.Compact` (testlerde `WindowWidth` sarmalayıcısı kökün yerini tutar); kitap pencereleri `DesktopShell(overlays)` içinde. Kalanlar (kitte karşılığı yok): `AppFab`, `WideSegmentedChoice`, `SuggestField` açılır listesi, `PhoneForm`/`BottomActionBar`, `PhoneHeader`, `NoticeCard`, `FormField`, kitap satırlarının Fiş görünümü.
- Telefon düzeni (kit 2.x): içerik pencerenin tamamını kaplar; `AppShell` üst çubuğun boşluğunu verir, listeler (Ara, Kütüphane, Raflar, Ayarlar) alttaki boşluğu kendisi ekleyip cam çubuğun altından akar, formlar `AppShell`'den alt boşluk alır; yüzen düğme kitin `ShellPrimaryAction`'ı (çubukların üstünde; listelerin sonu ona göre boşluk alır). Satırlar `listAppear` ile yalnızca öteki listeye geçince gelir. `FormField` ve aramanın kutusu `keepsKeyboardOpen()` taşır.

## Kullanıcıdan beklenenler

1.5.0 için (27.12.2026):
- Kararlara bakması (itiraz ederse değişir): taşınan kitabın yeni listeye rafsız gelmesi; "Hepsini taşı"nın ikinci düğme olarak durması; Alınacaklar'ın Excel dosyasında ikinci sayfa olması; telefonda Ayarlar'ın "Daha fazla" sekmesine girmesi; Excel birleştirmenin benzer adları artık sorması (daha çok soru).
- Önce dosyaların bir kopyasıyla güvenlik denemesi: kitap ekleyip uygulamayı hemen kapatıp açmak (kitap bir kez, Adet 1); uçak kipinde birkaç ekleme-silme yapıp kapatmak, çevrimiçi açmak; Excel'de aynı dosyayı düzenlerken uygulamada kaydetmek; bütün listeyle bir kitap ekleyip yazma süresine bakmak.
- Tablette ve telefonda 1.5.0 kontrol listesi (son mesajda); iki cihazı da güncellemek (babanın cihazı 1.4.2'de kalırsa düzeltmeler orada geçerli olmaz). Güncellemeden önce iki cihazda da bekleyen değişiklik kalmasın (uygulama internet varken açılıp "bekleyen değişiklik" uyarısı gidene kadar beklenir; BACKLOG S-47, D-5).
- Kit için K-09 (BACKLOG): düzeltmek isterse kit deposunda yapılır, Release gerekir.

Önceki sürümlerden kalanlar:

- Windows sürümü (W-01) kullanıcının desktop-kit 1.0.0 çalışmasının bitmesini bekliyor; bitince haber verecek. Kararlar BACKLOG W-01'de.

1. Gizli değer artık gerekmez (28.10.2026): CI imza anahtarını GitHub Actions önbelleğinde tutar (ARCHITECTURE 13). Önbellekteki anahtarla imzalanan ilk APK için uygulama bir kez kaldırılıp kurulur; sonrakiler üstüne kurulur. Önbellek silinirse (ör. 60 gün depo etkinliği olmazsa) bir kez daha kaldırıp kurmak gerekir.
2. Telefonda 1.4.2 denemesi (yalnızca gerçek telefonda görülebilir): S-38 (kitap sayfasında "Sil" görünüyor, "Yeni raf" klavyenin üstünde, Ekle/Düzenle'de alt düğmeler klavyeye yapışmıyor), S-41 (Ekle/Düzenle ve birleştirme açıkken alt gezinme çubuğu yok, form kaydırınca zıplamıyor), S-42 (ekranın en altında, sistem düğmelerinin altında liste görünmüyor), K-08 (aşağı çekince yenileme, yüzen "+" düğmesi).
3. Tablette ve babanın telefonunda baştan sona deneme (kontrol listesi son mesajda); S-06 kalanları (yeniden başlatma sonrası izin, dosyanın öteki cihazda görünmesi, değişikliğin ulaşma süresi).
4. `ornek/Ortak.xlsx` ve dışa aktarılan `Kitaplar.xlsx` dosyasının Excel, Office NX ve Google E-Tablolar'da açılması.
5. Babanın telefonunun Android sürümü: uygulama 1.3.0'dan beri Android 14 ve üstünü ister (kit 2.x); daha eskiyse kurulmaz.

## Veri hakkında bilinenler

- Kaynak `Kütüphane.xlsx` babanın listesi: 7.325 satır, 2 sütun (kitap adı, yazar), başlık satırı listenin içinde (6856. satır), hepsi büyük harf, raf bilgisi yok. Kullanıcının kendi listesi henüz yok.
- Aynı satırın tekrarı o kitaptan birden çok kopya demek (kullanıcı söyledi).
- Temiz `Babam.xlsx` (Kitap Adı, Yazar, Raf, Adet, İmzalı, Yayınevi, Yıl, ISBN, Not): 6.775 satır, 7.324 adet; 183 satır imzalı; 164 benzer çift birleştirilmedi (raporun "Benzerler" sayfası).
- Yazar sütununda yer yer yayınevi ya da kurum adı var (dokunulmadı). 273 satırda yazar yok.
- Kaynak ve temiz dosyalar depoda değil. Betikler `tools/temizleme/`; listeye özgü kararlar ayrı bir `kararlar.json` dosyasında (depoda değil). Yeniden üretmek için kaynak dosyayı kullanıcıdan iste.
- Test dosyaları (`app/src/test/resources/fixtures/`): openpyxl, LibreOffice ve elle yazılmış uç durumlar; hepsi uydurma kitaplar. Üretici betikler `tools/fixtures/`.

## Kararlar

1.5.0 (27.12.2026; kullanıcı "biri taşınsın" ve "Alınacaklar sayfası" dedi, ayrıntılar orkestratörün kararıdır ve kullanıcıya bildirildi):
- Taşıma bir adet taşır; "Hepsini taşı" ikinci düğmedir; taşınan kitap rafsız gelir. Düzenleme formunda adet düşürülüp "Kimin" değiştirilirse o kadar adet taşınır.
- Alınacaklar kişinin kendi Excel dosyasında `Alınacaklar` sayfasındadır (cihazda değil): iki cihazda aynı liste, yedekli, Excel'de görünür. Raf listesinin cihazda durması kararı (15.10.2026) değişmedi.
- Aynı kitabın başka raftaki ya da başka baskıdaki kopyası ayrı satırdır; "Bir tane daha ekle" yalnızca uyuşan satırın adedini artırır.
- Birleştirmede gelen dosya imza işaretini kaldıramaz, adedi düşüremez; yazım hatası sanılan eşleşmeler sorulur.
- Aramada Türkçe harfli sorgu Türkçe harfsiz yazılmış kitabı da bulur (alt sırada).
- Pencerelerde Enter asıl düğmedir ("Sil" dahil); birden çok seçenek varsa asıl düğme az zararlı olandır ("Birini sil", "Birini taşı").
- Yazılmış bir form sormadan kapanmaz; başka ekrana geçilince form saklanır, o form yeniden açılınca geri gelir.

Öncekiler:

- Tekrar eden satırlar tek satır; sayı `Adet` sütununda. İmzalı kopya ayrı satır; `İmzalı` sütununda `Evet`, ithaf Not'ta.
- Excel biçimi genel olarak onaylı ama kesin değil; kullanıcı sonradan değişiklik isteyebilir.
- Büyük harfler, yazar adı yazımları ve yazar sütunundaki yayınevi adları olduğu gibi kalır.
- Güvenli yazmada "geçici dosya + yerine koy" yerine "üret, doğrula, yedekle, yaz, geri oku" (ARCHITECTURE 7).
- Sprint planı 6 kısa sprint; her sprint başında onay alınır.
- Telefonda yalnızca dikey; tablet ve DeX serbest.
- Opus işlerinde effort: high (kullanıcıya önerildi).
- Yazıcı boş hücreleri de metin biçemiyle yazar ve sütunlara `<col style>` verir; başlıklar takma adlarla tanınır; tarih biçimli hücre `15 MART 1998` / `NİSAN 1953` olur (ARCHITECTURE 5, 6).
- Arama: tam sözcük önekten önce sıralanır (katman içi); sorgudaki kesme işaretli sözcük yalnızca bitişik aranır (ARCHITECTURE 9).
- CI her yapımda örnek çalışma kitaplarını openpyxl ve LibreOffice ile açar; adımın süre sınırı var (bir kez 10 dk takılmıştı).
- Kurulum "Bitir" bu cihazın listesi okununca açılır; öteki liste Ayarlar'dan sonra eklenebilir. Klasör seçimi isteğe bağlı, yalnızca Ayarlar'da.
- Sütun eşleme dosya başına saklanır; başlık satırı değişirse ya da uygulamanın başlıkları belirirse kendiliğinden devre dışı kalır. Üstünde 3'ten fazla dolu satır olan başlık kabul edilmez.
- Aynı kitap iki listede de varsa Ara ekranında tek kartta iki satır ("Babam · Raf C2", "Benim · Raf 1B").

## Riskler

- 1.5.0'ın yazma yolu (yazma notu `WriteJournal`, yazmadan hemen önce ikinci okuma, katlama kuralı, Alınacaklar sayfası) yalnızca sahte dosya sağlayıcısıyla, rastgele kesinti testleriyle denendi; Drive'da ve gerçek 7.000 satırlık dosyada denenmedi. Her kayıt artık Drive'daki dosyayı 3 kez okur, 1 kez yazar (önceden 2 okuma) ve cihaza 4 kopya yazar (önceden 2); bir taşıma 8 okuma, 2 yazmadır; tablette süresi ölçülmedi. Ani güç kesintisi tam kapsanmıyor (fsync yok); cihaz doluyken yapılan değişiklik yer açılana kadar yalnızca bellekte durur (uyarı çıkar).
- Listenin sayfası artık adıyla izlenir: Excel'de sayfa silinip başka adla yenisi açılırsa ya da dosyanın yerine başka sayfa adlı bir dosya konursa uygulama Ayarlar'da sayfayı sorar; "Adet"e yazılmış sözler ("2 tane", "3 cilt") ilk kayıtta sayıya çevrilir, söz Not'a geçer. Babanın gerçek dosyasında böyle hücre olup olmadığı bilinmiyor.
- Excel birleştirme benzer adları artık sorar; babanın gerçek dosyasıyla kaç soru çıkacağı bilinmiyor. Yanıtlar hatırlanır.
- 1.5.0'da hiçbir şey gerçek cihazda denenmedi: DeX'te fare tıklamasından sonra tablonun tuşları, Samsung klavyesinin eylem tuşu, geri hareketi, "Daha fazla" sekmesi.

- minSdk 34: Android 13 ve öncesi cihazlar 1.3.0'ı kuramaz. Tablet ve Galaxy S24 etkilenmez; babanın cihazının Android sürümü bilinmiyor, sorulmalı.

- Google Drive klasör seçmeyi desteklemeyebilir; babanın telefonunda paylaşılan dosyanın görünmesi belirsiz. S-06 denemesi henüz yapılmadı.
- Raf bilgisi hiç yok; uygulamanın asıl faydası raflar girilince ortaya çıkar (S-22).
- Baba eski 2 sütunlu dosyasını kullanmayı sürdürürse birleştirme her seferinde aynı kuralları uygulamalı (ARCHITECTURE 10). Öneri: baba temiz `Babam.xlsx` ile devam etsin.
- Arama hızı CI'da 10.000 uydurma kitapla ölçülüyor (tuş başına 50 ms altı); gerçek tablette henüz denenmedi.
- Güvenli yazma yalnızca testlerde ve uydurma dosyalarla denendi; Drive'daki gerçek dosyada ilk yazma önce `Benim.xlsx` ile denenmeli.
- Excel birleştirme gerçek 7.000 satırlık dosyayla tablette denenmedi; testte 7.000 ekleme 2 sn'nin altında.

## Sprint 1 retro

Her yapımda CI'ı beklemek yerine birkaç hikâyeyi birlikte göndermek zaman kazandırır; beklentileri yazmadan önce katlama kurallarını bir kez daha okumak CI turlarını azaltır.

## Sprint 2 retro

Ekran görüntülerine bakmak iki gerçek hatayı yakaladı; her ekran hikâyesinde görüntüye bakmadan "bitti" demeyelim.

## Sprint 3 retro

Fable işini (S-15) öne alıp Opus işlerini arkaya toplamak model değişikliğini ikiye indirdi; kit deposuna erişim baştan oturuma eklenseydi K-01 beklemeden biterdi.

## Sprint 4–6 retro

Kullanıcı durmadan bitirmemi isteyince hikâyeleri ikişer üçer toplayıp CI'a göndermek iyi işledi (üç gönderim, üçü de ilk seferde yeşil); büyük birleştirmenin hızını en baştan testle ölçmek kare zamanlı bir döngüyü yakalattı.

## 1.5.0 retro

Denetçiden her bulguyu başarısız bir testle istemek ve düzeltmeyi aynı ajana vermek işe yaradı: test düzeltmenin kabul ölçütü oldu, 108 bulgunun tartışması kısa sürdü. Dosya sahipliğini baştan dağıtınca dokuz dalın birleştirmesinde tek çakışma çıktı. Yerel derleme CI turlarını sıfıra indirdi; bellek için aynı anda tek derleme gerekti. İşi görmemiş gözden geçirenler, 108 bulguluk denetimden ve düzeltmelerden sonra bile ciddi sorunlar buldu (telefonda "Kaydet"in üstüne düşen bildirim; güncellenen cihazda hatırlanmayan sayfa adı): "bitti" demeden önce bağımsız bir göz gerekli, düzeltmelerin kendisi için de. Ajanlar her bulgudan sonra commit ettiği için oturumun bir kez yeniden başlaması iş kaybettirmedi.

## Devam mesajı

`CLAUDE.md, docs/STATE.md ve docs/BACKLOG.md dosyalarını oku; önce 1.5.0'ın tablet ve telefon deneme sonuçlarını, kopya dosyalarla güvenlik denemesini ve onay bekleyen kararları (STATE "Kullanıcıdan beklenenler") sor, sonra geri bildirimleri ajanlarla tek seferde yap.`
