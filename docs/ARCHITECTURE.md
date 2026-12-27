# Mimari

Uygulama: Kitap Bulucu. Bu dosya kalıcı teknik kararları tutar. Gerekince ilgili bölümü Grep ile bul, tamamını okuma.

## 1. Tek cümleyle

İki Excel dosyasını (Babam.xlsx, Benim.xlsx) okuyup bellekte arayan, değişiklikleri güvenli biçimde aynı dosyalara geri yazan, internet izni olmayan tek modüllü bir Android uygulaması.

## 2. Modül ve paketler

Tek Gradle modülü: `app`. Ek modül yok (bakım az olsun diye).

| Paket | İş | Android'e bağımlı mı |
| --- | --- | --- |
| `model` | `Book`, `Owner`, `Library` | Hayır |
| `text` | Türkçe küçültme, katlama (fold), sıralama anahtarı | Hayır |
| `search` | Dizin, eşleştirme, sıralama | Hayır |
| `xlsx` | `XlsxReader`, `XlsxWriter`, `CsvReader` | Yalnızca `XmlPullParser` |
| `importing` | Sütun eşleme, içe aktarma kuralları, birleştirme planı | Hayır |
| `store` | SAF okuma/yazma, önbellek, yedek, bekleyen değişiklikler | Evet |
| `ui` | Ekranlar (kit ile), tema, kısayollar | Evet |

Kural: `model`, `text`, `search`, `importing` içinde `android.*` içe aktarılmaz; testleri düz JUnit ile hızlı çalışır. `xlsx` ve `store` testleri Robolectric (sdk=34) ile çalışır.

## 3. Veri modeli

```kotlin
enum class Owner { DAD, ME }          // ekranda "Babam" / "Benim"
data class Book(
    val title: String, val author: String, val shelf: String,
    val copies: Int = 1, val signed: Boolean = false,
    val publisher: String, val year: String, val isbn: String, val note: String,
    val extra: List<String> = emptyList(),   // tanımadığımız sütunlar, aynen geri yazılır
)
```

- Excel'de satırın kalıcı kimliği yok. Bir satır, alanlarının tamamıyla tanınır.
- Aynı kitabın birden çok kopyası tek satırdır; kaç tane olduğu `Adet` sütunundadır.
- İmzalı kopya ayrı satırdır; `İmzalı` sütununda `Evet` yazar. "Bülent Ecevit'e imzalı" gibi ithaflar ayrıca Not'ta durur.

## 4. Dosya biçimi (kullanıcı onayı bekliyor)

- Biçim kullanıcı tarafından genel olarak onaylandı ama kesin değil; sonradan değişebilir. Okuyucu sütunları sıraya göre değil başlık adına göre bulur.
- Kişi dosyası: tek sayfa. Başlık satırı: `Kitap Adı, Yazar, Raf, Adet, İmzalı, Yayınevi, Yıl, ISBN, Not`. Başlık kalın ve dondurulmuş, sütun genişlikleri ayarlı.
- `Adet` sayı olarak yazılır; boşsa 1 sayılır. `İmzalı` sütununda `Evet` ya da boş; okurken `evet`, `e`, `x`, `var`, `imzalı`, `1` da imzalı sayılır.
- `Adet` dışındaki bütün hücreler metin biçiminde (`@`). Neden: Excel "3-4" gibi raf kodlarını ve "Nis.53" gibi yazıları tarihe çevirmesin (kaynak dosyada 3 hücre böyle bozulmuştu), ISBN bilimsel gösterime dönmesin.
- Okurken sayfa adı önemli değil; ilk dolu sayfa okunur. Birden çok dolu sayfa varsa kullanıcı seçer.
- Tanınmayan sütunlar silinmez: okunur, `extra` içinde taşınır, standart sütunlardan sonra aynı başlıkla geri yazılır.
- Dışa aktarılan ortak dosya: `Babam` ve `Benim` adlı iki sayfa. Uygulama bu dosyadan okumaz.
- Uygulandı (Alınacaklar, 27.12.2026): kişinin alınacaklar listesi kendi dosyasında ikinci bir sayfadır, adı `Alınacaklar` (`model.Wishes`). Sütunlar: `Kitap Adı, Yazar, Yayınevi, Not`; başlık kalın ve dondurulmuş, bütün hücreler metin. Sayfa adı başlıklar gibi katlanarak tanınır (`ALINACAKLAR`, `Alinacaklar`); bu sayfa hiçbir zaman kütüphane sayılmaz, sayfa seçiminde ve "öteki sayfalar" bildiriminde görünmez. Alınacak kitap bir `Book`'tur; raf, adet, imzalı, yıl, ISBN kullanılmaz. Excel'de yazılmış öteki sütunlar (tanıdığımız `Raf`, `Adet` da) hücre hücre aynen `extra` içinde taşınır, böylece "2 tane" gibi bir yazı 1'e dönmez; tanınan ama tümüyle boş sütun geri yazılmaz, başlıksız hücre de korunur. Liste boşsa sayfa yazılmaz (kullanıcının kendi sütunu varsa başlıkla kalır). İçerik varken başlık satırı bulunamıyorsa, başlığın üstünde yazı varsa ya da aynı adda iki dolu sayfa varsa sayfa olduğu gibi taşınır ve liste değiştirilemez (`WishesBlocked.UNREADABLE_SHEET`). Çalışma kitabında yalnızca bu sayfa varsa kütüphane boş sayılmaz: okuma `NO_HEADER` ile durur, hiçbir şey yazılmaz.

## 5. Excel okuyucu (`xlsx`)

- `java.util.zip` + `XmlPullParser`. Apache POI yok.
- Okunan parçalar: `xl/workbook.xml` (sayfalar, 1904 tarih sistemi), `xl/_rels/workbook.xml.rels`, `xl/sharedStrings.xml` (zengin metin parçaları birleştirilir, `rPh` atlanır), `xl/styles.xml` (yalnızca tarih biçimini anlamak için), `xl/worksheets/sheetN.xml`.
- Hücre türleri: `s`, `inlineStr`, `str`, `b`, `e`, sayı, boş. Hücre adresi (`r="C7"`) esas alınır; seyrek satır ve sütunlar doğru yere oturur.
- Sayılar: tam sayı `.0` olmadan, uzun sayılar (ISBN) bilimsel gösterim olmadan metne çevrilir.
- Tarih biçimli sayı hücresi metne çevrilir: biçimde gün varsa `15 MART 1998`, yoksa `NİSAN 1953`. Bu kural ilk temizlikte de uygulandı; aynı kalmalı.
- `.csv`: ayraç `;` ya da `,` (ilk satırlardan anlaşılır), kodlama UTF-8 (BOM'lu ya da BOM'suz), olmazsa Windows-1254.
- `.xls`: uzantı ya da ilk baytlardan tanınır; "Excel'de .xlsx olarak kaydedip tekrar deneyin" denir.
- Uygulandı (1.5.0): zip'in sonundaki dizini olmayan ya da çalışma kitabında adı geçen sayfası bulunmayan dosya "bozuk" sayılır (iki parça arasında kesilmiş dosya önceden boş liste gibi okunuyordu). Tarih biçimli hücredeki sayı Excel'in son tarihinden (31.12.9999) büyükse tarih değil sayıdır (ISBN). Ondalıklı sayılar 15 basamağa yuvarlanır (Excel 3.4'ü 3.3999999999999999 diye saklar); tam sayılar olduğu gibi kalır. Excel'in `_x000D_` kaçışları karaktere çevrilir. Grafik sayfası hücresiz sayfadır. CSV'de tırnak yalnızca hücrenin başında açılır; `\r` tek başına da satır sonudur.

## 6. Excel yazıcı (`xlsx`)

- Parçalar: `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels`, `xl/styles.xml`, `xl/worksheets/sheet1.xml` (dışa aktarmada `sheet2.xml` de).
- Metinler satır içi (`inlineStr`) yazılır: tek geçişte yazılır, kod kısa kalır. Temizlenmiş Babam.xlsx de bu biçimde; tablette Excel, Office NX ve Google E-Tablolar'da açılması bu kararın ilk sınavı.
- XML'de geçersiz denetim karakterleri atılır, özel karakterler kaçırılır.
- Dosya her yazışta baştan oluşturulur; elle verilmiş renk ve biçim korunmaz. Uygulama bunu ilk yazmadan önce bir kez söyler.
- Uygulandı (S-08): `XlsxWriter(sheets: List<SheetSpec>)`. Üç hücre biçemi: 0 metin (`numFmtId=49`), 1 kalın metin (başlık), 2 tam sayı (`numFmtId=1`). Boş hücreler de biçemle yazılır ve her sütuna `<col style>` verilir; böylece kullanıcının Excel'de sonradan yazdığı "3-4" de metin kalır. Başlık `pane ySplit=1` ile dondurulur. Excel'in kabul ettiği sayfa adı olduğu gibi yazılır (baştaki, sondaki, çift boşluk dahil); yalnızca yasak karakter varsa boşluğa çevrilir ve ad 31 karakterde kesilir. Satır başı (`\r`) `&#13;` olarak yazılır; metinde gerçekten geçen `_x000D_` gibi yazıların alt çizgisi kaçırılır. Sayısal sütundaki sayı olmayan değer metin olarak yazılır, kaybolmaz.
- Kitap ↔ satır eşlemesi `model.BookTable` içinde: başlıklar katlanarak (Türkçe küçültme, ASCII) ve takma adlarla tanınır ("Raf No", "Sayı", "İmza", "Basım Yılı", "Notlar"...); tanınmayan sütunlar `extraHeaders` ile taşınır; `Adet` boşsa 1; "2 tane" 2 okunur; sayıyla başlamıyorsa 1 sayılır ve `Problem` listesine girer; hücrede sayıdan başka söz varsa ("2 (1 ödünç)", "iki") `Not`'a "Adet: …" olarak geçer, çünkü yazarken yalnızca sayı kalır; `İmzalı` için `evet/e/x/var/imzalı/1/doğru/true/✓`. Başlık satırı ilk 20 satırda aranır (Kitap Adı + en az bir sütun daha); yoksa `parse` null döner (başlıksız eski biçim içe aktarmada, S-23).
- CI her yapımda `Babam.xlsx`, `Benim.xlsx`, `Ortak.xlsx` örneklerini üretir, openpyxl ve LibreOffice ile açar (`tools/ci/check_samples.py`) ve `ci/apk` dalında `ornek/` altına koyar.

## 7. Saklama ve güvenli yazma (`store`)

Asıl kaynak Drive'daki iki dosyadır. Uygulama klasöründe yalnızca yardımcı dosyalar durur: önbellek, yedekler, bekleyen değişiklikler.

Değişiklikler anlık görüntü olarak değil **işlem** olarak tutulur:

```kotlin
sealed interface Change
data class Add(val owner: Owner, val book: Book) : Change
data class Edit(val owner: Owner, val before: Book, val after: Book) : Change
data class Remove(val owner: Owner, val before: Book) : Change
// Taşıma = hedefe Add, başarılı olunca kaynaktan Remove. En kötü durumda kitap iki dosyada da kalır, kaybolmaz.
```

Bir dosyaya yazma sırası (tek iş parçacığı, `Mutex`):

1. Dosyayı SAF'tan **yeniden oku** (her yazmadan önce; son değişme zamanı ve boyut da kaydedilir).
2. Bekleyen işlemleri sırayla taze içeriğe uygula.
3. Yeni dosyayı uygulama klasöründe geçici dosyaya üret ve kendi okuyucumuzla geri okuyup karşılaştır.
4. 1. adımda okunan baytları yedekle (dosya başına son 10 yedek).
5. Baytları belgeye yaz (`"wt"`), kapat.
6. Belgeyi geri oku, özetini (hash) karşılaştır.
7. Başarılıysa işlemleri bekleyenlerden düş, önbelleği güncelle. Başarısızsa hata açıkça gösterilir, işlemler bekleyenlerde kalır ve sonraki açılışta, öne gelişte ya da F5'te yeniden denenir.

Çakışma kuralları (2. adım):

- `Edit`: `before` satırı aynen bulunamazsa aynı ad+yazar+İmzalı değerli satır aranır; bulunursa yalnızca kullanıcının değiştirdiği alanlar uygulanır, bulunamazsa `after` yeni satır olarak eklenir.
- `Remove`: satır aynen ya da ad+yazar+İmzalı değeriyle bulunamazsa atlanır ve "zaten yok" diye bildirilir. Satırın `Adet`'i bu arada artmışsa yalnızca değişiklikteki kadarı düşülür (`REMOVED_SOME`): başkasının eklediği kopya kalır. Aynı nedenle birebir bulunamayan satırda `Edit`, `Adet` değişikliğini fark olarak uygular (en az 1).
- `Add`: aynı ad+yazar+İmzalı değerli satır **uyumluysa** yeni satır eklenmez: raf, yayınevi, yıl, ISBN ve tanınmayan sütunlar aynı ya da birinde boş olmalı. O zaman `Adet` artar, satırın boş alanları gelen kitaptan dolar, farklı not "; " ile sona eklenir; dolu alan asla değişmez. Uyumlu satır yoksa (başka raf, başka baskı) kitap kendi satırı olur.
- Aynı kitabın birden çok satırı varsa birebir olmayan eşleşme, alanları en çok uyan satırı seçer.
- Geri alma (kütüphane): silinen satır `Add.headings` ile hep kendi satırı olarak döner; katlanmış bir `Add`'in tersi, uygulamanın kullandığı aynı işlevle (`ChangeApplier.folded`) hesaplanır. Silip geri alınca ve ekleyip geri alınca dosyada tam olarak önceki satırlar kalır.

Zorunlu gereksinimden bilinçli sapma: SAF tek belge izniyle "geçici dosyaya yaz, sonra yerine koy" yapamaz (kardeş dosya oluşturma ve yeniden adlandırma yok). Yerine 3–6. adımlar uygulanır: hedefe yalnızca eksiksiz ve doğrulanmış içerik yazılır, öncesinde yedek alınır, sonrasında geri okunur. Klasör izni çalışırsa (spike) gerçek geçici dosya yöntemi de denenir.

Öteki kişinin dosyasına yazmadan önce onay sorulur; yazma yolu aynıdır (zaten her seferinde yeniden okur).

Açılışta önbellek gösterilir, ardından iki dosya arka planda okunur; fark varsa ekran güncellenir ve birkaç saniyelik sessiz bir not çıkar. Öne geliş, pencerenin odak alması, uygulama açıkken dakikada bir ve F5 aynı okumayı tetikler (aşağıda S-12 sonrası).

Ayarlar `SharedPreferences` içinde: kim olduğum, dosya URI'leri, sütun eşlemeleri, bir kerelik uyarı bayrakları. Bekleyen işlemler `org.json` ile dosyada (Android'de yerleşik, yeni kütüphane değil).

- Uygulandı (S-12): `store.LibraryStore` — `start()` önce `LibraryCache` (uygulama klasöründe son iyi kopya + özet/okuma zamanı notu) ile listeyi gösterir, sonra iki dosyayı okur; `refresh()` her öne gelişte (`MainActivity.onStart`) ve F5 ile çağrılır, süren okuma varsa bir kez daha okumaya katlanır. Değişiklik yalnızca SHA-256 özetiyle anlaşılır (Drive'ın değişme zamanı gecikiyor, ARCHITECTURE 8); aynı özet tabloyu ve dizini yerinde bırakır. Okuma başarısız olursa son iyi liste kalır, `LoadFailure` nedeni ekrana yazılır. "Güncellendi" zamanı = sağlayıcının verdiği zaman ile değişikliğin görüldüğü anın büyüğü. Klasör izni varsa `~$` ve "çakışan kopya" adları bir kez uyarılır (`FileLinks.warnedFileNames`). Bağlantılar `FileLinks` (SharedPreferences `files`): uri, görünen ad, seçili sayfa, klasör.

- Uygulandı (otomatik yenileme, 22.10.2026): `store.AutoRefresh` + `MainActivity`. Okuma: her `onStart` (tam `refresh()`), pencere odak alınca (`onWindowFocusChanged(true)`; DeX'te etkinlik başka pencerede çalışılırken de "başlamış" kalır, `onStart` gelmez) ve etkinlik `RESUMED` iken her 60 sn (`repeatOnLifecycle`, son okumadan sayılır). Odak ve zamanlayıcı son okumadan 10 sn geçmeden okumaz ve `refreshInBackground()` kullanır: süren okuma varsa düşer, ekrandaki liste "okunuyor"a geçmez. Bekleyen değişiklikler her okumada yine yazılmaya çalışılır; yazma her denemede yeniden denendiği için en yeni yedekle aynı baytlar ikinci kez yedeklenmez (son 10 yedek tekrarlarla dolmaz). Okuma bir dosyada yeni içerik bulursa (bilinen özet farklı ve kitaplar değişmiş; bağladıktan, sayfa seçtikten, sütun eşledikten sonraki ilk okuma ve uygulamanın kendi yazması sayılmaz) `LibraryStore.updated` dolar; `AppShell.RefreshBar` "MKE'nin listesi güncellendi" / "Barış'ın listesi güncellendi" / "İki liste de güncellendi" notunu 5 sn gösterir (düğmesiz; telefonda alt çubuğun hemen üstünde). Kendi yazmamızdan sonra özet, belgeden geri okunan baytlardan alınır. **Drive notu:** Drive uygulaması dosyanın cihazdaki kopyasını verir; öteki cihazdaki değişiklik ancak Drive onu bu cihaza indirince görülür (genellikle birkaç saniye–dakika; çevrimdışıyken hiç). `COLUMN_LAST_MODIFIED`/boyut değişikliği atlamak için kullanılmaz (ARCHITECTURE 8: güvenilmez); her okuma baytları okuyup özetle karşılaştırır, ayrıştırma yalnızca özet değişince yapılır.

- Uygulandı (S-15): `store.Change` (Add/Edit/Remove, `org.json` ile `pending.json`), `ChangeApplier` (çakışma kuralları yukarıdaki gibi; satır önce birebir, sonra ad+yazar+İmzalı ile bulunur), `Backups` (`backups/<kişi>/<zaman>.xlsx`, son 10), `LibraryStore.submit(change)`. Ekranda görünen tablo = dosyadaki tablo + bekleyen değişiklikler. Yazma `refreshNow` içinde: bekleyen değişiklik olan dosya okunmak yerine yazılır (oku → uygula → üret ve kendi okuyucumuzla geri oku → yedekle → yaz → belgeyi geri oku ve karşılaştır → bekleyenleri düş). Başarısızlık `LibraryState.writeFailure` olarak görünür (okunamadı, .xlsx değil, doğrulanamadı, yedek alınamadı, izin yok, yazılamadı, geri okuma farklı); değişiklik bekleyenlerde kalır, öne gelişte ve F5'te yeniden denenir. Dosyadaki öteki sayfalar düz metin sayfası olarak (`SheetSpec.plain`) aynen taşınır ve ilk yazışta bir kez bildirilir; biçim ve formüller korunmaz, bu da ilk değişiklikte bir kez söylenir (`FileLinks.formatNoticeShown`). Farklı uygulanan değişiklikler (`adet artırıldı`, `yalnızca değişen alanlar`, `zaten yok`) `StoreNotice.ChangesLanded` ile bildirilir. `.csv` ve `.xls` dosyalarına yazılmaz. Boş (0 bayt) belgeye ilk yazışta başlıklar eklenir.

- Uygulandı (S-33, S-34, S-35): **raf listesi** `store.ShelfCatalog` — kişi başına oluşturulan raflar (kod + isteğe bağlı açıklama), uygulama klasöründe önbelleğin yanında `shelves.json` (`org.json`); Drive'a ve Excel'e gitmez (kullanıcı kararı 15.10.2026), kitabın rafı yine `Raf` sütunudur. `LibraryStore.shelfCatalog` (`entries: StateFlow`) ekranlara açılır. Raflar ekranı `Shelves.overview(kitaplar, liste)` gösterir: oluşturulan raflar ∪ kitapların rafları, doğal sıra, `Shelves.key` ile aynı raf bir kez, "Rafı yazılmamış" en sonda. Raf adı değiştirme `LibraryStore.renameShelf`: listede adı değişir (yalnızca kitaplarda geçen raf listeye girer) ve o raftaki her kitap için `Change.Edit` tek `submitAll` adımıdır; geri alınca `onUndo` raf listesindeki eski adı da geri koyar. Yalnızca kitapsız ve oluşturulmuş raf silinir (yalnızca listeden). Rafa koyma `store.ShelfPlacement.plan` (değişenler, başka raftan taşınanlar, zaten orada olanlar) + `ui.BookActions.putOnShelf(owner, books, raf, askMove, confirm)`: başka raftaki kitap için "B2 rafından B3 rafına taşınsın mı?", öteki kişinin listesi için oturumda bir kez onay, tek geri alma adımı. "Rafa koy…" `BookActions.placeOnShelf(owner, books)` raf seçiciyi açar (süzme, ↑↓/Enter, "Yeni raf"); birden çok kitap alır, kütüphane tablosu şimdilik tek satır verir (çoklu seçim kit 0.1.2 ile). Eski "Raf doldur" açık raftaki "Kitap ekle" aramasına katıldı.

- Uygulandı (tek kopya taşıma): `Change.waitFor` artık `Remove` gibi `Edit`'te de var. Bir kopyayı taşıma = hedefe `Add` + kaynakta `Adet`'i düşüren, o `Add`'i bekleyen `Edit` (`store.BookMove`); beklenen değişiklik yazılmadan bekleyen (ve o dosyada arkasındakiler) yazılmaz. Geri almada sıra tersine döner: Y'yi bekleyen X'in tersi yazılmadan Y'nin tersi yazılmaz. Beklenen değişiklik yazılmadan silinirse (yedekten dönme, okunamayan kayıt) bekleyen de silinir: kitap eski yerinde kalır. Tanınmayan sütunların hücreleri taşınırken hedefteki aynı başlığın altına gider; başlık yoksa taşınmaz ve soruda söylenir. `ChangeApplier` eklenen satırı dosyanın sütun sayısına uydurur (yoksa geri okuma tutmaz ve o listeye hiçbir şey yazılamazdı).

- Uygulandı (Alınacaklar, 27.12.2026): her `Change` bir listeye aittir: `Change.list` (`BookList.LIBRARY` varsayılan, `WISHES` alınacaklar); `pending.json`'a yalnızca `WISHES` iken yazılır, eski kayıtlar `LIBRARY` okunur. Görünen tablolar, geri alma, `ChangeApplier` ve yazma listeyi ayırır; bir dosyaya tek yazış iki sayfanın bekleyenlerini birlikte uygular, doğrulama ve geri okuma iki sayfaya da bakar. Alınacaklarda satır ad+yazar ile bulunur (imza sayılmaz); listede olan kitabın `Add`'i hiçbir şey yapmaz ve bildirim çıkarmaz. "Aldım" = aynı kişiye `Add` (kütüphane) + `Remove` (alınacaklar): tek adım, tek yazış, beklemesiz; kitap öteki kişinin dosyasına ekleniyorsa `Remove` o yazılana kadar bekler. Geri almada silinen satır `Add.headings` (hücrelerinin başlıkları) ile döner: aynı kitabın ikinci satırı olsa da, sütunu bu arada kalkmış olsa da içindekiler kaybolmaz. `LibraryState.wishes` listeyi, `wishesBlocked` neden değiştirilemediğini söyler (okunamayan sayfa; `.csv`/`.xls`). Kapalıyken `submitAll` ve `undo` adımın tamamını geri çevirir (`false`); önceden bekleyen alınacaklar değişikliği kütüphaneyi durdurmadan bekler, sayfa düzelince yazılır.

Ad ve yazar düzeltmesi (1.2.0): `store/TitleCaseFix` iki liste için `Change.Edit` üretir, tek `submitAll` (tek geri alma adımı, liste başına bir güvenli yazma, önce yedek). `ChangeApplier.Rows` ilk silmeye kadar kimliğe göre konum dizini tutar; binlerce düzeltme doğrusal kalır.

- Uygulandı (yazma güvenliği, 1.5.0):
  - **Yazma notu** (`store.WriteJournal`, uygulama klasöründe `writing-<kişi>.json` + önceki ve yeni baytlar): belgeye dokunmadan hemen önce konur, değişiklikler `pending.json`'dan düşünce silinir; konamazsa yazılmaz. Satırın kimliği olmadığı için "değişiklik dosyada mı" diye satır aranmaz, yazma tanınır. Sonraki yazmada not duruyorsa belgenin özeti yeni baytlarınkiyse değişiklikler yazılmıştır, bir daha uygulanmaz; eski baytlarınkiyse yazılmamıştır; belge boşsa, yeni baytların başıysa ya da bozuk `.xlsx` ise yarım kalan kendi yazmamızdır, eski baytlardan yeniden başlanır; başka bir şeyse biri araya kaydetmiştir ve her kitap yazma öncesi/amaçlanan/şimdiki satırlarına göre değerlendirilir (kuşkuda "yazılmadı": iki kez sayılan kopya görünür, kaybolan görünmez). Kapanma ve hata anlarını `StoreCrashTest` rastgele dener.
  - Yeni not eskisinin yanına yazılır, en son tek adımda onun yerine geçer; hiçbir değişikliği artık beklemeyen not yok sayılır. `pending.json` diske yazılamadıysa belgeye de yazılmaz. Bir yazmanın sonu bilinmiyorken liste yeniden okunmaz (değişiklik iki kez görünmesin).
  - Yedek önce geçici ada yazılır (yarım yedek sayılmaz); kendi yarım yazmamızın yedeği alınmaz; geri yüklenen yedek silinmez. Dışa aktarma ve "yeni liste" bağlı bir liste dosyasının üstüne yazmaz.
  - Kitap okunmuş bir dosya 0 bayt gelirse yeni liste değil bozuk dosya sayılır (iki sayfa için de); hiç kitap okunmamış boş belge eskisi gibi ilk yazışta başlık alır.
  - Yazmadan hemen önce belge bir kez daha okunur; arada değişmişse baştan başlanır (en çok 3 kez).
  - Yazılamayan ama dokunulmamış dosya yine okunur: başkasının değişikliği görünür. Bekleyen taşıma yalnızca o kitabın sonraki değişikliklerini bekletir, listenin gerisini değil.
  - Okuma/yazma ve yedek geri yükleme aynı kilitle (`Mutex`) sıraya girer; geri yüklemeden önce şimdiki dosya yedeklenemezse geri yüklenmez.
  - Dosya, sayfa ya da eşleme değişince (`linkVersions`) süren okuma ve yazmanın getirdiği atılır. Aynı dosya iki listeye birden bağlanamaz. Yedek geri yükleme, başka dosya ya da başka sayfa o listenin geri alma geçmişini siler.
  - Listenin okunduğu sayfanın adı, kullanıcı seçmese de saklanır (`FileLinks.sheetName`; boş sayfa saklanmaz): Excel'de önüne konan başka sayfa liste sanılmaz.
  - Bu sayfa dosyada yoksa başka sayfa onun yerine konmaz: daha önce görülmemiş tek dolu sayfa varsa o adı değişmiş sayfadır ve seçim onunla gider; yoksa `LoadFailure.SHEET_GONE` (Ayarlar'da sayfa sorulur). Boşaltılan seçili sayfa yine listedir; ama sayfa boşalmışken daha önce görülmemiş, kitap başlıklı tek bir sayfa belirdiyse liste oraya taşınmış sayılır ve o sayfa izlenir. Ad saklanmamışsa (1.4.2'den güncellenen cihaz) ilk okumada önbellekteki kopyadan alınır.
  - Hiç yazılmamış adım geri alınınca ters değişiklik eklenmez, bekleyenlerden düşer.
  - Adı kalmayan ve içi boşalan sütun dosyadan çıkar. Dosyanın taşıyamayacağı denetim karakterleri kaydederken atılır.

## 8. Dosya erişimi (SAF) ve Sprint 1 spike'ı

- Birincil yol: iki dosyayı tek tek seçmek (`ACTION_OPEN_DOCUMENT`, kalıcı okuma+yazma izni). Dosya yoksa `ACTION_CREATE_DOCUMENT` ile oluşturulur.
- İkincil yol: klasör seçmek (`ACTION_OPEN_DOCUMENT_TREE`). Varsayım, doğrulanacak: Google Drive klasör seçmeyi desteklemiyor olabilir.
- `~$` ile başlayan ve "çakışan kopya" dosyalarını görmek yalnızca klasör izni varsa mümkündür.
- Spike'ta ölçülecekler: Drive'da okuma, geri yazma, yeniden başlatma sonrası kalıcı izin; babanın telefonunda paylaşılan dosyanın görünmesi; değişikliğin öteki cihaza ulaşma süresi; `COLUMN_LAST_MODIFIED` değerinin güvenilirliği.
- INTERNET izni yok. CI, APK izinlerinde INTERNET görürse kırılır.
- İlk ölçüm (12.10.2026, Samsung SM-S921B, Android 16, Google Drive sağlayıcısı `com.google.android.apps.docs.storage`):
  - Drive'daki dosyayı okuma 100–160 ms, `wt` kipiyle geri yazma 71 ms; yazılan içerik hemen geri okundu. Kalıcı okuma+yazma izni alındı.
  - `COLUMN_LAST_MODIFIED` güvenilmez: yazmadan sonra geri okumada dosya değişme zamanı eski kaldı (15:23:36, yazma 15:24:04). Karar: değişiklik tespiti zaman damgasıyla değil içerik özetiyle (hash) yapılır; ARCHITECTURE 7 zaten böyle.
  - Drive klasör seçmeye izin verdi (`ACTION_OPEN_DOCUMENT_TREE`, kalıcı izin alındı) ama seçilen klasörde 0 öğe listelendi; klasörün gerçekten boş olup olmadığı açık. Birincil yol iki dosyayı tek tek seçmek olarak kalır; klasör yolu yalnızca `~$` ve "çakışan kopya" dosyalarını görmek için isteğe bağlı.
  - Henüz ölçülmedi: yeniden başlatma sonrası izin, paylaşılan dosyanın öteki cihazda görünmesi ve değişikliğin oraya ulaşma süresi, tablet (Tab S11 Ultra) sonuçları.

- Uygulandı (S-13): ilk açılışta `SetupScreen` (bu cihaz kimin → `AppSettings.me`; iki dosya kartı: seç / yeni oluştur / sayfa seç / sütunları eşle); "Bitir" bu cihazın listesi okununca açılır, öteki liste Ayarlar'dan sonra eklenebilir. Dosya seçici `OpenDocument` (xlsx, xls, csv ve `*/*`), yeni dosya `CreateDocument` + başlıklı boş çalışma kitabı. Kalıcı izin `Documents.keepPermission` (okuma+yazma, olmazsa okuma). Klasör yalnızca Ayarlar'da, isteğe bağlı.
- Sütun eşleme: `model.ColumnMapping` (başlık satırı ya da -1, sütun → alan, başlık metinleri). Önce başlıklar adlarından tanınır; tanınmazsa ve eşleme sayfaya uyuyorsa eşleme kullanılır. Başlıksız eşleme dosyada tanınan başlık belirince, başlıklı eşleme başlık satırı değişince devre dışı kalır. Üstünde 3'ten fazla dolu satır olan "başlık" kabul edilmez (eski listede "KİTAP | YAZAR" ortada tekrar ediyor); listenin içinde tekrar eden başlık satırı kitap sayılmaz.

## 9. Arama (`text`, `search`)

Katlama iki düzeylidir:

- Düzey 1 (Türkçe): `I→ı`, `İ→i` ile küçült; sonra `ı→i`; şapkayı kaldır (`â→a`, `î→i`, `û→u`). "islik" → "Islık", "hala" → "hâlâ".
- Düzey 2 (ASCII): ayrıca `ç→c, ğ→g, ö→o, ş→s, ü→u`. Türkçe harfsiz yazılan sorgular için; düzey 1 eşleşmesinin altında sıralanır.

Sözcüklere ayırma: harf ve rakam dışı her şey ayraçtır. Kesme işaretli sözcük hem ayrık hem bitişik dizinlenir ("İSTANBUL'UN" → `istanbul`, `un`, `istanbulun`).

Eşleşme: her sorgu sözcüğü, kitabın ad ya da yazar sözcüklerinden biriyle eşleşmeli; sıra önemsiz. Sözcük eşleşme türleri: tam, önek, içerme (3+ harf), yakın (düzenleme uzaklığı: 4–7 harfte 1, 8+ harfte 2; yer değiştirme 1 sayılır).

Sıralama katmanları: (1) tüm ad ya da yazar sorguyla aynı, (2) ad sorguyla başlıyor, (3) bütün sözcükler tam ya da önek eşleşiyor, (4) içerme, (5) yakın eşleşme. Katman içinde: ad eşleşmesi yazardan önce, düzey 1 düzey 2'den önce, kısa ad önce, sonra Türkçe alfabetik.

Hız: sözcük dağarcığı sıralı dizi (önek için ikili arama), sözcük → kitap listeleri, yakın eşleşme için uzunluk süzgeci + bit paralel Levenshtein. Yakın eşleşme yalnızca gerekince çalışır. Hedef 10.000 kitapta tuş başına 50 ms altı; üretilmiş 10.000 kitaplık veriyle ölçen bir test yazılır.

"Yok" durumu: en yakın 3 öneri ve aranan adla dolu "Ekle" düğmesi.

Uygulandı (S-09): `text.Fold` (`turkish` = düzey 1, `ascii` = düzey 2, `words`), `search.SearchIndex.build(Map<Owner, List<Book>>)` ve `search(query, owner?, limit)`. Sözcük dağarcığı sıralı dizi; her sözcüğün düzey bayrağı (1/2) ve `(kitapNo shl 1) or alan` biçiminde listesi var. Sorgu sözcüğü için adaylar `IntArray` (kitap başına en iyi eşleşme; `tür*4 + (düzey-1)*2 + alan`), kesişim dizileri tarayarak. Katman içi sıra: ad önce, düzey 1 önce, tam sözcük önek'ten önce, kısa ad, sonra `Collator(tr)` anahtarı (dizin kurulurken hesaplanır). Sorgudaki kesme işaretli sözcük yalnızca bitişik biçimiyle aranır. Yakın eşleşme (`MatchKind.NEAR`, katman 5) ve öneri S-10'da.

Uygulandı (inceleme sonrası düzeltmeler):

- Türkçe harfli sorgu sözcüğü ayrıca ASCII'ye düzleştirilip aranır (iki harften başlayarak, tam ve önek; içerme değil, yoksa "aşk" her "maske"yi bulurdu): "suç" → "SUC", "çag" → "Çağ". Bu satırlar sorguyu düzleştirmeden bulunanların hepsinin altında, yakın eşleşmelerin üstündedir.
- İçinde rakam olan sözcük `search`'te yazım hatası sayılmaz: "1984" "1985"i bulmaz, "yok" denir. `suggest` yine önerebilir.
- Ara ekranı bütün sonuçları alıp sonra gruplar (`limit = Int.MAX_VALUE`); önce kesilince sayı yanlış çıkıyor ve kitabın ikinci sahibi düşebiliyordu. Grup anahtarı dizin kurulurken hesaplanır (`SearchHit.groupKey`).
- Grup anahtarı (`BookGroups.key`), tam ad sıralaması ve ekleme formunun "zaten var" uyarısı noktalamaya bakmaz ("A.Hamdi" = "A. Hamdi"). Yazmanın hangi satırı bulduğunu belirleyen `ChangeApplier.identity` noktalamaya bakar.
- `Fold` bütün aksanları kaldırır (`ž→z`, `ø→o`) ve ayrı saklanan aksanı birleştirir; her zaman bir harfe bir harf (öneri listesindeki kalın yazı konumları buna dayanır).

## 10. İçe aktarma ve birleştirme (`importing`)

İlk temizlikte uygulanan kurallar gelen her dosyaya aynen uygulanır (babanın dosyası 2 sütunlu, başlıksız ve büyük harfli gelmeye devam edebilir):

1. Baştaki, sondaki, çift boşluk silinir.
2. Listenin içine karışmış başlık satırı (`KİTAP | YAZAR`) atılır.
3. Tarih hücresi metne çevrilir (bkz. 5).
4. `İMZALI` işareti addan ya da yazardan çıkarılır, `İmzalı` sütununa `Evet` yazılır; "… 'E İMZALI" gibi ithaflar ayrıca Not'a taşınır; `ŞİİR` türü adda kalır; `İMZASIZ` sözcüğüne dokunulmaz.
5. Birebir aynı satırlar tek satır olur, sayıları `Adet` sütununa yazılır.

Karşılaştırma büyük/küçük harfe ve boşluğa duyarsızdır. Gelen dosyadaki boş alan dolu alanı asla silmez (özellikle Raf). Belirsiz eşleşmelerde verilen kararlar yerelde hatırlanır ki her birleştirmede yeniden sorulmasın.

Başlıksız dosyada eşleme ekranı ilk satırları gösterip "1. sütun Kitap Adı, 2. sütun Yazar" önerir.

Uygulama (S-23):

- `text/Cleaning` `tools/temizleme/booklib.py` kurallarının Kotlin karşılığı (İMZALI çıkarma, ithaf, tür etiketi, cilt numarası).
- `importing/MergePlan`: `clean` → `plan` → `changes`. Eşleme sırası, her adım bütün satırlar için bitmeden sonrakine geçilmez (dosyadaki sıra sonucu değiştirmesin): aynı kimlik (ad + yazar + imza, katlanmış; birden çok satırda önce aynı raftaki) → ad + yazar tek eşse imza farkı → aynı yazarda yazım hatası (EditDistance) ve kuşkulu çiftler (yalnızca sayısı, sıra sözcüğü ya da tek harfi farklı, ya da cilt eklenmiş ad) kullanıcıya sorulur. Listedeki ad ve yazar birleştirmede değişmez. Yanıtlar `FileLinks.mergeDecisions` içinde (`decisionKey`), bir dahaki birleştirmede sorulmaz.
- Birleştirme imzalı işaretini kaldırmaz ve `Adet`'i düşürmez, yalnızca ekler ve artırır (o sütunları olmayan dosya hepsini silerdi). Artış, dosyadaki toplam ile listede o kitabın bütün satırlarının toplamı arasındaki farktır: iki rafa ayrılmış kitap yeniden sayılmaz. Yalnızca harf büyüklüğü ve boşluk farkı değişiklik değildir. Düzeltmeler eklemelerden önce uygulanır.
- Okuma (`BookTable.parse`; kendi dosyalarımız için de geçerli): başlığı olmayan dolu sütun da tanınmayan sütun olarak taşınır. Başlığın üstünde birden çok hücresi dolu satır varsa (kitap olabilir) dosya eşleme ekranına gider. Araya karışmış başlık satırı ancak içinde yalnızca başlık sözcükleri varsa ve `Adet`'inde sayı yoksa atılır ("Kitap / Yazar" adlı kitap kalır). `İmzalı` hücresindeki başka yazı ("Ayşe'ye imzalı") imzalı sayılır ve Not'a geçer.
- Gelen kitaplar hedef dosyanın tanınmayan sütunlarına uydurulur (`fitTo`, boş). Gelen dosyanın kendi fazla sütunları alınmaz.
- Ekran (`ui/importing/ImportScreen`) ayrı bir yol değil, Ekle/Düzenle gibi içeriğin üstünde açılır. Seçimler: yeniler varsayılan açık, değişenler açık, dosyada olmayanlar kapalı; soru yanıtlanmadan "Uygula" kapalı. Öteki kişinin listesine yazmadan önce onay sorulur.
- "Uygula" tek `submitAll` çağrısıdır: tek geri alma adımı, tek `pending.json` yazımı, sonra her zamanki güvenli yazma (yedek dahil). Binlerce değişiklik için `ChangeApplier.Rows` her satırın kimliğini bir kez hesaplar ve sayar; kimliği olmayan kitap aramasız eklenir (7.000 ekleme + 1.000 düzeltme/silme 7.000 satırda testte 2 sn'nin altında).
- Küçük karşılaştırmalar (≤ 2.000 satır) hemen, büyükler arka iş parçacığında yapılır.

Ayarlar (S-24, S-25): "Yedek ve aktarma" bölümü. Geri yükleme şimdiki dosyanın da yedeğini alır, yedeğin baytlarını yazar, geri okur; o listenin bekleyen değişiklikleri atılır. Dışa aktarma `Babam` ve `Benim` sayfalı tek dosyayı `CreateDocument` ile kullanıcının seçtiği yere yazar; uygulama onu okumaz.

## 11. Arayüz

- Kit: `desktop-kit` 0.2.0. Kabuk `DesktopShell` + `ShellSpec`; ekranlar: Ara, Kütüphane, Raflar, Ayarlar. Tablet ve DeX'te yazıları kabuk 1 sp büyütür (kabuk dışındaki kurulum, sütun eşleme ve pencereler için `LargeWindowText`); telefonda kitin sıkı boyutları ve kaydırınca çekilen alt çubuk. Telefonda raf açma `DetailTransition` (öngörülü geri), alt sayfalar (`AppSheet`) parmakla aşağı çekilip kapanır.
- Kabuğun üst çubuğundaki arama kutusu bir düğmedir, metin kutusu değildir. Gerçek arama kutusu Ara ekranının içindedir; Ctrl+K oraya götürüp odaklar.
- Kabuğun alt çubuk yuvası durum satırı olarak kullanılır: eşitleme zamanı, bekleyen yazma, "Geri al".
- Telefon: yalnızca dikey. En dar kenarı 600 dp'den küçük cihazda etkinlik dikeye kilitlenir (`requestedOrientation`); tablet ve DeX serbest kalır. Dar pencerede kit üst çubuk + alt gezinme çubuğu gösterir (Ara, Kütüphane, Raflar, Ayarlar). Seçilen tasarım: Taslak A "Fiş" (`docs/design/taslak-a-*.png`); renkler `docs/design/tokens.json` içindeki `A/...` paletleri, başlık serifi Literata. Telefonda da aynı tek sütun düzeni.
- Tablolar `DenseTable`; hücreler yalnızca metin. Sıralamayı uygulama yapar (`Collator`, Türkçe).
- Kısayollar tek `ShortcutRegistry` içinde. Etkinlik düzeyinde yalnızca Ctrl/Alt/Meta'lı ve F tuşları (`matchNative`); F2, Del gibi tek tuşlar ekranın içinde yakalanır.
- Tema: kitin renkleri `colors = { it.copy(...) }` ile ısıtılır, vurgular `Accent.custom`. Uygulamada kitin `PaletteContrastTest` benzeri bir test bütün tema × vurgu çiftlerini 4.5:1 için denetler.
- Kitte eksik (kit deposunda düzeltilecek, uygulamada yamanmayacak): `DeskFonts` yalnızca `sans` ve `mono` alıyor, başlıklar için serif aile yok; `TableColumn` hücre yazı stilini değiştiremiyor; `DenseTable` tek satır seçiyor.
- Uygulandı (1.5.0, 27.12.2026): beşinci ekran **Alınacaklar** (`ui/wishes/`: tablo, telefon listesi, form, "Aldım"); kenar çubuğunda Raflar'dan sonra, telefonda alt çubukta dördüncü sekme, Ayarlar kitin "Daha fazla" sekmesinde (`MoreStyle.Screen`; kit en çok 4 sekme alır). Açık form ve yarım bırakılan formlar `ui/FormHost.kt` içinde, etkinliğe bağlı: form kapanınca altındaki ekranın durumu (arama metni, liste, sıralama, açık raf, açık sonuç) `SaveableStateProvider` ile geri gelir; yazılmış bir form Geri/×/Esc/Vazgeç ile kapanırken sorar, başka ekrana geçilince saklanır. Kütüphane ve Alınacaklar tablolarında tuşlar uygulamanın kendi seçimine uygulanır (`ui/library/TableMarks.kt`, `TableInput.kt`): oklar, Home/End, PgUp/PgDn, Shift ile aralık, Ctrl+A, Esc, Enter/F2 düzenle, Del sil (birkaç satır tek soru, tek geri alma). Onay pencerelerinde Enter asıl düğme, Esc vazgeç. Ctrl+Z: "Geri al" bildirimi ekrandayken ve o değişiklikten sonra hiçbir metin kutusuna yazılmamışsa kitap değişikliğini hemen geri alır; yazıldıysa önce metin kutusunundur, kutunun geri alacak bir şeyi yoksa ve bildirim hâlâ ekrandaysa kitaplığındır (`MainActivity.undoKey`, `TextEdits`). Telefonda form açıkken hiçbir bildirim gösterilmez (`FormHost.hidesToasts`): form alt gezinmeyi gizlediği için bildirim "Kaydet"in üstüne düşerdi; "Geri al" bildirimi form kapanınca gösterilir.

## 12. Açık kararlar

| Konu | Durum |
| --- | --- |
| Excel biçimi | Genel olarak onaylı, kesin değil; kullanıcı sonradan değişiklik isteyebilir |
| Kit 0.1.1 (serif başlık ailesi, tablo sütun stili) | Kullanıcı onayı ve Release gerekir |

## 13. Paket ve imza

- Paket adı: `com.hesaplarimdijital.kitapbulucu` (uygulama kimliği ve Kotlin paketi).
- CI release APK'sı üretir (küçültme kapalı). `versionCode` = CI çalıştırma numarası, böylece her yeni APK eskisinin üstüne kurulur.
- İmza: her APK aynı anahtarla imzalanır (takma ad `kitapbulucu`), böylece yeni APK eskisinin üstüne kurulur ve veriler kalır. Gizli değer gerekmez:
  - GitHub gizli değerleri `KB_KEYSTORE_BASE64` ve `KB_KEYSTORE_PASSWORD` tanımlıysa onlar kullanılır (isteğe bağlı; şu an yok).
  - Yoksa anahtar GitHub Actions önbelleğinde sabit adla (`kb-signing-key-v1`, yol `~/kb-signing`, depo dışında) durur: CI her çalışmada onu geri yükler. Önbellekte yoksa bir kez `keytool` ile üretir (RSA 2048, 100 yıl), rastgele parolayı yanındaki `password` dosyasına yazar, ikisini hemen önbelleğe kaydeder ve bir uyarı bırakır. Parola günlükte görünmez (`::add-mask::`); depo herkese açık olduğu için anahtar depoya girmez.
  - CI her yapımda imza sertifikasının SHA-256 parmak izini not olarak yazar; değer değişmiyorsa APK'lar birbirinin üstüne kurulur.
  - `keep-signing-key.yml` haftada iki kez (Pzt, Per) ve elle çalıştırılınca yalnızca önbelleği geri yükler; GitHub 7 gün kullanılmayan önbelleği siler.
  - Sınırlar: GitHub önbelleği yine de silebilir (depo başına 10 GB sınırı, elle silme); herkese açık depoda zamanlanmış iş akışları 60 gün depo etkinliği olmayınca durur. Önbellek giderse sonraki yapım yeni anahtar üretir: telefonda ve tablette uygulama bir kez kaldırılıp yeniden kurulur (Drive'daki Excel dosyaları etkilenmez; cihazdaki ayarlar, dosya seçimleri ve raf listesi silinir, bu yüzden önce bekleyen değişiklik kalmadığından emin olunur). Önbellekteki anahtarın ilk APK'sı da eski atılık anahtarlı sürümün üstüne kurulamaz: bir kez kaldır, sonra güncellemeler üst üste kurulur.
- JitPack bir kit sürümünü ilk istekte derler; CI derlemeden önce kitin JitPack'te hazır olmasını bekler.

## 14. Sürümler

Kotlin 2.1.0, AGP 8.7.3, Gradle 8.11.1, JDK 17, compileSdk/targetSdk 35, minSdk 26, Compose BOM 2024.12.01 (kit üzerinden), activity-compose 1.9.3, Robolectric 4.14.1 (sdk=34), JUnit 4.13.2.

Bağımlılıklar (hepsi desktop-kit'te zaten kullanılanlar): `desktop-kit` (arayüz), `activity-compose` (Compose'u etkinliğe bağlar); testte `junit`, `robolectric`, `androidx.test:core`, `compose-ui-test-junit4`. Yeni her kütüphane için kullanıcıdan onay alınır.
