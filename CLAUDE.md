# Kitap Bulucu

İki kütüphanenin (Babam, Benim) kitaplarını Drive'daki iki Excel dosyasında tutan, "bu kitap var mı, kimde, hangi rafta" sorusunu yanıtlayan Android uygulaması. Cihazlar: Galaxy Tab S11 Ultra (çoğunlukla DeX, klavye+fare) ve babanın Android cihazı.

## Çalışma biçimi
- Sen orkestratör ve geliştiricisin. Kullanıcı teknik değil: Türkçe, kısa, sade, jargonsuz yaz. Kod, commit ve kod yorumları İngilizce.
- Oturum başında yalnızca bu dosyayı, `docs/STATE.md` ve `docs/BACKLOG.md` dosyalarını oku. Depoyu tarama. Mimari için `docs/ARCHITECTURE.md` içinde Grep ile ilgili bölümü bul.
- Dosyayı bütün okumadan önce Grep ile yerini bul, yalnızca o aralığı oku. Düzenlediğin dosyayı doğrulamak için yeniden okuma.
- Sprint yok (kullanıcı 15.10.2026'da kaldırdı): istenen işlerin hepsi tek seferde yapılır, model değişikliği sorulmaz.
- Opus orkestratördür: işleri alt ajanlara verir, her ajana en uygun model ve eforu kendisi seçer (zor tasarım, Excel, güvenli yazma, arama: Fable ya da Opus; kriteri belli ekran ve metin işleri: Sonnet). Aynı depoda aynı dosyalara aynı anda iki ajan dokunmaz. Ajan özetleri kullanıcıya gitmez; sonucu orkestratör yazar.
- Ara mesajlarda anlatım yapma; ilerlemeyi görev listesi göstersin. Kullanıcıya yalnızca karar, gereken eylem (Release, gizli değer) ya da sonuç yaz.
- Bitti tanımı: derleniyor ve CI yeşil; birim testleri var ve geçiyor (arama ve Excel okuyucu için kapsamlı); DeX genişliğinde açık ve koyu ekran görüntüsüne bakıldı; klavye ve fareyle kullanılabiliyor; kabul kriterleri tek tek işaretli.
- Hikâye bitince `docs/BACKLOG.md` içinde durumunu güncelle.
- İş bitince: en çok 5 satır özet (ne bitti, ne kaldı, APK nerede, ekran görüntüleri), `docs/STATE.md` güncel, sonraki oturum için tek satırlık devam mesajı, tablette denenecek 5 maddelik kontrol listesi. Sonuçlarını sonraki oturumun başında sor.

## Değişmez kararlar
- INTERNET izni yok; hesap, reklam, analitik yok. Buluta taşımayı Google Drive uygulaması yapar; uygulama dosyalara SAF ile erişir. Ek depolama izni istenmez.
- Bağımlılık en az. Her yeni kütüphane için tek cümleyle neden söyle ve onay al. Room yok, Apache POI yok, ML Kit yok.
- Arayüz kiti: `com.github.hesaplarimdijital-coder:desktop-kit` (JitPack, şu an 2.9.0). Kiti uygulamada kopyalama ya da yamama: kit deposunda düzelt, sürümü artır, kullanıcıdan GitHub'da Release oluşturmasını iste (oturum etiket gönderemez). Release beklenirken uygulama kitin commit sürümüyle (commit kimliğinin ilk 10 karakteri) derlenir; Release gelince sürüm numarasına geçilir.
- Sürümler (kit 2.x'in istediği): Kotlin 2.4.20, AGP 9.4.1 (Kotlin'i kendisi derler; modülde Kotlin eklentisi yok), Gradle 9.8.2, JDK 17, minSdk 34 (Android 14), compileSdk 37, targetSdk 36, Compose BOM 2026.09.00, activity-compose 1.13.0, Robolectric 4.17.
- Excel: `.xlsx` okuyucu ve yazıcı kendi kodumuz (`java.util.zip` + `XmlPullParser`). `.csv` desteklenir (`;` ya da `,`; UTF-8 ya da Windows-1254). `.xls` desteklenmez: ".xlsx olarak kaydedip tekrar deneyin".
- Asıl kaynak Drive'daki `Babam.xlsx` ve `Benim.xlsx`. Herkes kendi dosyasına yazar, ikisini de okur. Öteki kişinin dosyası için onay sorulur ve yazmadan hemen önce yeniden okunur.
- Veri güvenliği: her yazmadan önce dosya yeniden okunur; yedek alınır (son 10); içerik önce uygulama klasöründe üretilip doğrulanır, sonra yazılır ve geri okunur; yazılamayan değişiklik bekleyenlerde kalır, kaybolmaz. Her yazma önce cihaza not edilir (`WriteJournal`): yarım kalan ya da doğrulanamayan yazma ikinci kez uygulanmaz; boş (0 bayt) belge, kitabı okunmuş bir liste için yeni liste sayılmaz (27.12.2026; ARCHITECTURE 7).
- Öteki listeye taşıma: Adet 1'den büyükse biri taşınır, "Hepsini taşı" ikinci seçenektir (kullanıcı 27.12.2026). Taşınan kitap yeni listeye rafsız gelir; eski listedeki adet, kopya yeni dosyaya yazılmadan düşmez (orkestratör kararı, kullanıcıya bildirildi).
- Alınacaklar listesi kişinin kendi dosyasında `Alınacaklar` adlı ikinci sayfada durur (Kitap Adı, Yazar, Yayınevi, Not; kullanıcının sütunları korunur); liste boşken sayfa yazılmaz; `.csv` dosyada tutulmaz; o sayfa hiçbir zaman kitap listesi sayfası olarak seçilmez (27.12.2026, orkestratör kararı, kullanıcıya bildirildi).
- Aynı kitap, ayrı satır: eklenen kitap yalnızca rafı, yayınevi, yılı, ISBN'i ve tanınmayan sütunları uyuşan (ya da bir tarafta boş olan) satıra katılır ve o satırın boş alanlarını doldurur; yoksa ayrı satır olur. Silmenin geri alınması satırı aynen geri koyar (27.12.2026; ARCHITECTURE 7).
- Listenin sayfası: okunan sayfanın adı, kullanıcı seçmese de hatırlanır; Excel'de önüne konan başka sayfa liste sayılmaz, sayfa dosyada yoksa sorulur. Boşalan sayfanın yanında kitap başlıklı tek yeni sayfa belirirse liste oraya taşınmış sayılır (27.12.2026; ARCHITECTURE 7).
- `Adet` hücresi okunurken baştaki sayı alınır ("2 tane" → 2); sayı yoksa 1 sayılır ve yazılan söz Not'a geçer. İçinde kitap bilgisi olmayan satır (yalnızca raf yazılı ayraç) öteki listeye taşınmaz (27.12.2026).
- Raf listesi (oluşturulan raflar, boş olanlar dahil) yalnızca cihazda, kişi başına saklanır; Drive'a gitmez (kullanıcı 15.10.2026). Kitabın rafı yine Excel'deki `Raf` sütunundadır.
- Arayüzde iki liste MKE (babanın, dosyası `Babam.xlsx`) ve Barış (kullanıcının, dosyası `Benim.xlsx`) adıyla görünür (kullanıcı 22.10.2026; 15.10.2026'daki Babam/Benim adlarının yerine). Dosya adları, sayfa adı, `Owner` adları ve saklanan ayar anahtarları Babam/Benim olarak kalır; "Tek Excel olarak dışa aktar" dosyasındaki sayfalar MKE ve Barış'tır.
- Sütunlar: Kitap Adı, Yazar, Raf, Adet, İmzalı, Yayınevi, Yıl, ISBN, Not (biçim kesin değil; sütunlar başlık adıyla bulunur). Tanınmayan sütunlar silinmez. `Adet` sayı, diğer bütün hücreler metin biçiminde yazılır.
- Dışarıdan gelen Excel dosyanın yerine konmaz, birleştirilir; ilk temizlikteki kurallar aynen uygulanır (ARCHITECTURE 10).
- Arama Türkçe duyarlı (I/ı/İ/i, şapka), hataya toleranslı, sözcük sırası önemsiz; 10.000 kitapta tuş başına 50 ms altı.
- Tasarım: Taslak A "Fiş" (`docs/design/`). Tema kit üzerinden: `Accent.custom`, `colors = { it.copy(...) }`, `DeskFonts`. Her metin/arka plan çifti en az 4.5:1 ve testle denetlenir. Ara ekranında raf kodu 20 sp, kalın, mono ve vurgu renginde; kütüphane adı üstünde (kullanıcı 12.10.2026'da 36 sp'yi çok büyük buldu).
- Telefonda (dar ekran) yalnızca dikey kullanım; tablet ve DeX'te serbest.
- Kitap listesi depoya girmez (depo herkese açık): `.gitignore` içinde `*.xlsx`; testlerde yalnızca uydurma kitaplar.

## CI ve GitHub
- Yerel derleme: oturum `dl.google.com` adresine erişebiliyorsa `tools/dev/setup_local_build.sh` SDK'yı kurar; sonra `ANDROID_HOME=… ./gradlew :app:testDebugUnitTest` (27.12.2026'da çalıştı: derleme yaklaşık 1 dk, bütün testler 2–2,5 dk, ekran görüntüleri CI ile birebir aynı). Maven Central 429 verirse betiği `--central-mirror` ile çalıştır. 8 GB'lik oturumda `~/.gradle/gradle.properties` içine `org.gradle.jvmargs=-Xmx2g` yaz ve aynı anda tek derleme çalıştır; yoksa bellek yetmez.
- Erişemiyorsa derleme ve testler GitHub Actions'ta. Birkaç değişikliği birlikte gönder; CI'ı tek bekleme ile kontrol et (4–5 dk), arka arkaya sorgulama.
- Hata ayrıntısı: `gh api repos/<repo>/check-runs/<job-id>/annotations`. Ekran görüntüleri `ci/screenshots` dalından; bakmadan önce küçült, yalnızca değişenlere bak.
- GraphQL kapalı: `gh api` ile REST kullan. Etiket gönderilemez; Release'i ve depoyu kullanıcı oluşturur. Doğrudan `main`'e gönder, PR yok.
- Proxy bir isteği 403 ile reddederse dolanma, yineleme; kullanıcıya söyle.

## Tuzaklar
- Robolectric API 34'te çalışır: `src/test/resources/robolectric.properties` içinde `sdk=34` (API 35+ Java 21 ister; Robolectric 4.14'te başka düzeyler boş ekran görüntüsü veriyordu).
- Ekran görüntüsü klasörünü test görevinin çıktısı yap (`outputs.dir(...)`); yoksa önbellekten gelen test sonucu görüntü yazmaz.
- `?.let { { ... } }` içindeki lambda Composable sayılmaz; açık tip ver: `val slot: (@Composable () -> Unit)? = ...`.
- `LazyColumn` içinde `items` adlı parametre `items()` ile çakışır; başka ad ver.
- Etkinlikte (`dispatchKeyEvent`) yalnızca Ctrl/Alt/Meta'lı kısayolları ve F tuşlarını yakala (`matchNative`); tek tuşlar metin kutusuna yazmayı bozar.
- Kabuğun üst çubuğundaki arama kutusu düğmedir; gerçek arama kutusu Ara ekranındadır.
- SAF tek belge izniyle geçici dosya + yeniden adlandırma yapamaz; güvenli yazma sırası ARCHITECTURE 7'de.
- Oturum GitHub Actions gizli değerlerine ve iş günlüklerine erişemez (proxy 403); JitPack'e erişim oturuma göre değişir (27.12.2026'da erişildi). Hata için check-run annotation'larını oku; gizli değerleri kullanıcı ekler.
- Google Drive klasör seçmeyi desteklemeyebilir; birincil yol iki dosyayı tek tek seçmek.
- Telefonda içerik pencerenin tamamını kaplar (kit 2.x cam çubuklar): `AppShell` her ekrana üst çubuğun boşluğunu verir; listeler alt boşluğu `rememberShellContentPadding()` ile kendi `contentPadding`'ine ekler, liste olmayan ekranlar (formlar) `AppShell`'den alttan boşluk alır. Alt sayfalar ve iletişim kutuları kabuğun `overlays` yuvasında ya da ekranın içinde çizilir; kabuk dışında kitin alt sayfası ayrı pencere açar.
- Uygulamanın kendi `BasicTextField`'ları `Modifier.keepsKeyboardOpen()` alır; yoksa kabuk dokununca klavyeyi kapatır.
- Excel metin olmayan hücreleri tarihe çevirebilir ("Nis.53"); okuyucu tarih biçimli hücreyi metne çevirir, yazıcı her hücreyi metin biçiminde yazar.
- Telefonda kabuk içinde açılan tam ekran form (Ekle/Düzenle, birleştirme) `HideBottomNavigation()` çağırır (`OverlayPage`); yoksa alt gezinme çubuğu formun Vazgeç/Kaydet çubuğunun altında kaydırmayla kayıp gelir, altında boş şerit kalır ve form zıplıyor gibi görünür (S-41). Telefon kaydında "kendiliğinden kaydı" demeden önce dokunma noktasını kare kare izle: S-41'deki "başa atlama" parmağın hızlı aşağı kaydırmasıydı.
- `gradle/libs.versions.toml`'da `desktopKit` satırının sonuna yorum yazma: CI sürümü o satırdan olduğu gibi okur (JitPack'te bulamaz).
- Telefonda çubukların altındaki son piksel satırı: kitin camı (Haze) bulanıklığı küçültülmüş kopyada yapar ve pencerenin kenarında 1 piksel eksik kalabilir; kit 2.9.0 camın altına saydamsız renk çizer (S-42). Uygulamada camın ya da kabuğun altına kendi dolgu/kaydırmasını ekleme; sistem çubuklarını kabuk kaplar. Böyle bir şey görülürse kit testi `WindowEdgeTest` gibi donanım çizimiyle (PixelCopy, `LocalGlassMode` Blur) dene.
- Kitin `ShellPrimaryAction`'ı (yüzen düğme) yalnızca telefon yolunda çağrılır; genişte çağrılırsa kenar çubuğuna ve raya da vurgulu düğme koyar. Listelerin sonundaki düğme boşluğunu `rememberShellContentPadding()` zaten içerir, ayrıca ekleme. `SettingRow`'un denetimi adıyla (`control =`) verilir (2.8.0'da araya `onClick` girdi).
- Kitin alt çubuğu en çok 4 ekran alır; beşincisi kendiliğinden "Daha fazla" sekmesine düşer (Ayarlar orada). `MoreStyle.Sheet` kullanma: kapalı sayfa açılışta odağı alır, arama kutusu ve formlar imleçsiz açılır (BACKLOG K-09); `MoreStyle.Screen` kullanılır.
- `ConfirmDialog` ve raf pencerelerinde odak isteği pencerenin içeriğinin içinde yapılır; `DeskDialog`'un yanında yapılırsa pencere henüz yoktur, × odağı tutar ve Enter her soruda vazgeçer.
- `DenseTable` satırı fare tıklamasıyla odak almaz ve okların vardığı satırı bildirmez: Kütüphane ve Alınacaklar tabloları kendi seçimini ve odak hedefini tutar (`ui/library/TableMarks.kt`, `TableInput.kt`); tuşlar o seçime uygulanır.
- Kabuk, form açıkken altındaki ekranın `rememberSaveable` durumunu saklar (`SaveableStateProvider`); ekrana eklenen yeni durum (sekme, sıralama, açık satır) `rememberSaveable` olmalı, yoksa form kapanınca kaybolur. Açık form ve yarım formlar `ui/FormHost.kt` içindedir.
- Ctrl+Z: "Geri al" bildirimi ekrandayken ve o değişiklikten sonra hiçbir metin kutusuna yazılmamışsa (listeden seçmek de yazmak sayılır; formun Kaydet'ten sonra kendini boşaltması sayılmaz) kitap değişikliğini hemen geri alır, imleç metin kutusunda olsa da. Değişiklikten sonra yazıldıysa önce metin kutusunundur; kutunun geri alacak bir şeyi yoksa ve bildirim hâlâ ekrandaysa kitap değişikliği geri alınır. Bildirim gittikten sonra tuş metin kutusunundur; imleç metin kutusunda değilse her zaman kitaplığındır. Düzen menüsündeki "Geri al" her zaman kitap değişikliğini geri alır. Uygulamanın kendi yeni `BasicTextField`'ı yazmayı `TextEdits.noted()` ile bildirmelidir (`FormField` ve arama kutusu bildirir).
- Telefonda form açıkken hiçbir bildirim gösterilmez (`FormHost.hidesToasts`): form alt gezinme çubuğunu gizler, bildirim "Kaydet"in üstüne düşer ve oraya dokunmak önceki değişikliği geri alırdı. Ekrandaki bildirim form açılınca gider; son değişikliğin "Geri al" bildirimi ve "listesi güncellendi" notu form kapanınca gösterilir. Tablet ve DeX'te bildirim form açıkken de görünür (BACKLOG K-09).
- Testler ekrandaki Türkçe metni birebir yazar: bir metni değiştirince `app/src/test` içinde eski metni ara (büyük/küçük harf süzgecine dikkat: "kopyaları" aramasını "kopyala" süzgeci gizler; test cümlenin yalnızca bir parçasını yazmış olabilir, başını da sonunu da ara).
- Paralel ajanlar ayrı klonlarda çalışır, yeni metinleri kendi `strings_*.xml` dosyasına yazar ve var olan başvuru görüntülerini değiştirmez; bütün görüntüler birleştirmeden sonra bir kez yenilenir ve o zaman bakılır.
