# Değişiklikler

## 1.5.0 — 27.12.2026

- **Taşıma**: bir kitaptan birden fazla varsa "Taşı" yalnızca birini öteki listeye geçirir, kalanı yerinde durur ("Birini taşı" / "Hepsini taşı"). Taşınan kitap yeni listeye rafsız gelir; orada aynı kitap varsa adedi artar. Eski listedeki adet, kitap yeni dosyaya yazılmadan düşmez.
- **Alınacaklar** (yeni sayfa): almak istediğiniz kitapların listesi. Kendi Excel dosyanızda "Alınacaklar" adlı ikinci sayfada durur; telefonda ve tablette aynı liste görünür. Kitap bir kütüphanede zaten varsa yanında kimde ve hangi rafta olduğu yazar. "Aldım" kitabı kütüphaneye geçirir. Ara'da bulunamayan kitap "Alınacaklara ekle" ile listeye yazılır (Ctrl+Shift+N).
- **Kütüphane (DeX)**: tabloda oklar, Home/End, Shift ile aralık, Ctrl+A; Enter ve F2 düzenler, Del siler; birkaç kitap tek soruyla silinir, tek adımda geri alınır. Raf sütunu doğal sırada (A2, A10'dan önce), rafsızlar sonda; sıralayınca liste baştan görünür. Tablette satıra dokununca kitabın sayfası açılır.
- **Ara**: Türkçe harfle yazılan arama, listede Türkçe harfsiz yazılmış kitabı da bulur ("suç ve ceza" → "SUC VE CEZA"); "1984" artık "1985"i getirmez; sonuç sayısı gerçek sayıdır. Açılan sonuçta "Rafa koy…" ve "Kopyala" var; klavyede Tab düğmelere geçer, F2 düzenler; uzun raf adı kitap adını ezmez.
- **Raflar**: "Raftaki diğer kitaplar" her seferinde doğru rafı açar; rafa kitap eklerken bütün sonuçlar görünür, "hepsini koy" gerçekten hepsini koyar; raf satırında sağ tık menüsü; uzun raf adı kısalmaz.
- **Formlar**: düzenlerken yazdıklarınız tema ya da pencere değişince geri dönmez; form kapanınca arama, liste, sıralama ve açık raf yerinde kalır; yarım kalan form sormadan kapanmaz; tablette ve DeX'te "Kapat" ve Esc formu kapatır; pencerelerde Enter asıl düğmeyi çalıştırır.
- **Geri al**: metin yazarken Ctrl+Z yazıyı geri alır; "Geri al" bildirimi ekrandayken ve o arada bir şey yazmadıysanız Ctrl+Z, imleç arama kutusunda olsa da kitabı geri alır. Kitap değişikliği geri alınınca ne geri alındığı yazar; Ayarlar'da "Son işlemi geri al" satırı var. Yedekten geri yükledikten sonra eski "Geri al" listeyi bozmaz. Telefonda form açıkken bildirim "Kaydet" düğmesinin üstüne düşmez (oraya dokunmak önceki değişikliği geri alıyor, formu kaydetmiyordu); bildirim form kapanınca gösterilir.
- **Excel birleştirme**: gelen dosya imza işaretini ve adedi silemez; dosyadaki satır sırası sonucu değiştirmez; "Birinci Kitap / İkinci Kitap" gibi benzer adlar sessizce üstüne yazılmaz, sorulur.
- **Veri güvenliği**: başlıksız bir sütuna yazılmış notlar silinmez; yarım kalan bir yazmadan sonra liste boşalmaz, aynı değişiklik iki kez işlenmez; aynı kitap başka raftaysa ayrı satırda kalır; öteki kişinin eklediği adetler silinmez; aynı dosya iki liste için seçilemez; bozuk bir hücre uygulamayı kapatmaz. Excel'de listenin önüne başka bir sayfa konursa uygulama onu liste sanmaz; dışa aktarma ve "yeni liste" bir listenin kendi dosyasının üstüne yazamaz; aynı dosyayı iki kez birleştirmek adet eklemez; Adet'e "2 tane" yazılmışsa 2 okunur; içinde kitap bilgisi olmayan satır öteki listeye taşınmaz; arka arkaya kesilen yazmalar yedekleri doldurmaz.
- **Metinler**: daha sade ve tutarlı ifadeler ("Sütunları seç", "Rafı yazılmamış", "adet"); telefonda geri tuşu sütun seçmeyi ve yeniden açılan kurulumu kapatır; Ayarlar'daki sonuç cümleleri ilgili satırın altında çıkar.

## 1.4.2 — 13.11.2026

- **Telefon**: ekranın en altında, sistemin düğmelerinin altında listenin bir sonraki satırı ince bir çizgi olarak görünmüyor; alt çubuğun camı ekranın kenarına kadar uzanır (arayüz kiti düzeltildi).

## 1.4.1 — 13.11.2026

- **Telefon**: kitap ekleme, düzenleme ve Excel birleştirme açıkken alttaki Ara / Kütüphane / Raflar / Ayarlar çubuğu görünmez. Form kaydırılırken altında çubuk kayıp gidip gelmez, "Vazgeç / Kaydet" ekranın altında yerinde durur, form da bırakılan yerde kalır.

## 1.4.0 — 13.11.2026

- **Telefon**: Ara, Kütüphane ve Raflar listesi parmakla aşağı çekilince iki Excel dosyası yeniden okunur; "Kitap ekle" / "Yeni raf" düğmesi kaydırınca küçülür, klavye açılınca gizlenir.
- **Uyarılar**: dosya okunamadı, yazılamadı gibi uyarılar renkli simgeli şeritler olarak çıkar; metin kutularının kenarı daha belirgin.
- **DeX**: uzun listelerde fareyle kaydırma çubuğu; tabloda başlık ve seçili satır belirgin, birden çok kitap seçilince üstte "× N kitap seçili · Rafa koy…" çubuğu; simge düğmelerinin üstüne gelince adı yazar.
- **Bildirimler**: "Geri al" 8 saniye, "listesi güncellendi" 5 saniye kalır; fare üstündeyken kaybolmaz.

## 1.3.0 — 04.11.2026

- **Telefon**: listeler alttaki buzlu cam çubuğun altından akar; satırlar açılışta sırayla belirir; alttan açılan sayfalar, menüler ve geçişler arayüz kitinin yeni, daha akıcı hareketleriyle çalışır.
- **Geri al**: "… silindi · Geri al" artık ekranın altında küçük bir bildirim; klavye varsa yanında Ctrl+Z yazar. "Listesi güncellendi" notu da aynı biçimde çıkar.
- **Pencereler**: onay kutuları, seçim kutucukları, açılır listeler ve "Emin misiniz?" pencereleri kitin kendi görünümünde; pencerede × (klavyede Esc) ile kapatma düğmesi var.
- **Kurulum**: uygulama artık Android 14 ve sonrasında çalışır (tablet ve Galaxy telefonlar etkilenmez; daha eski Android'li bir cihaz kuramaz).

## 1.2.0 — 29.10.2026

- **Telefon**: alttan açılan sayfalar parmakla aşağı çekilip kapanır; kitaplığın 0.2.0 sürümüyle daha akıcı geçişler, kaydırınca gizlenen alt çubuk, aramada "Hepsi / MKE / Barış" seçim düğmeleri, açık rafta kayan geçiş ve Android'in geri hareketi.
- **Öneriler**: kitap eklerken ve düzenlerken Yazar ve Yayınevi yazdıkça iki listeden öneri çıkar.
- **Ad ve yazarları düzelt** (Ayarlar): tamamı büyük harfle yazılmış adlar ve yazarlar bir kez "Fyodor Dostoyevski" biçimine çevrilir; yedek alınır, tek adımda geri alınır.
- **Kurulum**: her APK aynı anahtarla imzalanır, güncellemeler eskisinin üstüne kurulur (ilk seferde bir kez kaldırıp kurmak gerekir).

## 1.1.0 — 22.10.2026

- **Adlar**: listeler artık "MKE" ve "Barış" olarak görünüyor (Drive'daki dosya adları ve ayarlar değişmedi). Dışa aktarılan Excel'in sayfaları da MKE ve Barış.
- **Otomatik güncelleme**: uygulama açılınca, öne gelince, DeX'te pencereye dönünce ve açık kaldıkça dakikada bir iki dosyayı yeniden okur; dışarıda değişen liste için "… listesi güncellendi" notu çıkar.
- **Raflar**: raflar cihazda oluşturulur ("Yeni raf"), rafa arayarak kitap eklenir, Kütüphane'den bir ya da birçok kitap "Rafa koy…" ile rafa konur; raf adı değiştirilir, boş raf silinir.
- **Telefon**: iki satırlı listeler, yüzen "Kitap ekle"/"Yeni raf" düğmeleri, alttan açılan ayrıntı sayfaları, uzun basarak çoklu seçim, üst çubukta geri ve eylemler; formlarda düğmeler klavyeye yapışmaz; klavye açıkken alt menü gizlenir.
- **Animasyonlar**: ekran geçişleri, açılan paneller, pencereler, geri al çubuğu ve seçimler yumuşak geçişli.
- **DeX**: klavye-fare modunda yazılar 1 punto büyük; aramada satır olduğu yerde açılır; Ctrl/Shift ile çoklu seçim.

## 1.0.0 — 14.10.2026

İlk tam sürüm.

- **Arama**: Türkçe harf ve şapka duyarlı, yazım hatasına toleranslı, sözcük sırası önemsiz; iki kütüphanede birden. Sonuç yoksa en yakın öneriler ve "Kitap ekle". 10.000 kitapta tuş başına 50 ms'nin altında.
- **Sonuç satırı**: kitap adı, yazar; sağda kütüphane ve raf (20 sp, kalın). Satır yerinde açılır: Düzenle, Taşı, Sil.
- **Kütüphane**: bütün liste sıralanabilir tabloda; sağ tık menüsü, F2 düzenle, Del sil; "+" ile kitap ekleme.
- **Raflar**: raf listesi, raftaki kitaplar ve "Raf doldur".
- **Kitap ekleme ve düzenleme**: aynı kitap varsa sorar; öteki kişinin listesine yazmadan önce onay ister.
- **Güvenli yazma**: her yazmadan önce yeniden okuma, yedek (son 10), uygulama klasöründe üretip doğrulama, geri okuma. Yazılamayan değişiklik bekler, kaybolmaz.
- **Geri al**: Ctrl+Z ya da 8 saniyelik "Geri al" çubuğu; birleştirme tek adımda geri alınır.
- **Excel birleştirme**: başka bir Excel ya da CSV; ilk temizliğin kuralları (İMZALI işareti, ithaf, tekrar eden satırlar) uygulanır. Yeni, değişen, dosyada olmayan kitaplar ve belirsiz eşleşmeler tek tek seçilir; yanıtlar hatırlanır.
- **Ayarlar**: ben kimim, dosyalar, klasör, görünüm, giriş, kısayollar; yedekten geri yükleme, bekleyen değişiklikler ("Şimdi dene"), iki listeyi tek Excel olarak dışa aktarma.
- **Kısayollar**: Ctrl+K ara, Ctrl+N ekle, Ctrl+O dosya seç, Ctrl+Shift+O birleştir, Ctrl+Z geri al, F5 yenile, Ctrl+, ayarlar, Ctrl+/ kısayol listesi.
- **Görünüm**: Taslak A "Fiş"; "Kâğıt" ve "Gece okuması" temaları, dört sıcak vurgu rengi; her metin en az 4.5:1 kontrastta. Başlıklar ve kitap adları Literata, arayüz IBM Plex Sans, raf kodları mono.
- **Excel okuyucu ve yazıcı**: kendi kodumuz; `.xlsx` ve `.csv` (UTF-8 ya da Windows-1254). Tanınmayan sütunlar korunur, tarihe dönmüş hücreler metne çevrilir.
