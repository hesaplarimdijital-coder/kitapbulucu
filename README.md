# Kitap Bulucu

İki kütüphanenin (MKE, Barış) kitaplarını Google Drive'daki iki Excel dosyasında tutan ve "bu kitap var mı, kimde, hangi rafta" sorusunu yanıtlayan Android uygulaması.

- İnternet izni yok; hesap, reklam, analitik yok. Dosyaları buluta Google Drive uygulaması taşır.
- Asıl kaynak Drive'daki `Babam.xlsx` (uygulamada MKE) ve `Benim.xlsx` (uygulamada Barış); dosya adları değişmez. Herkes kendi dosyasına yazar, ikisini de okur.
- Her yazmadan önce dosya yeniden okunur ve yedeği alınır (son 10 yedek saklanır).
- Tablet (Samsung DeX, klavye ve fare) ve telefon için tasarlandı.

<p align="center">
  <img src="app/src/test/screenshots/dex-dark-search-open.png" width="74%" alt="DeX'te klavyeyle arama: kitap kimde, hangi rafta">
  <img src="app/src/test/screenshots/phone-dark-search-results.png" width="19%" alt="Telefonda arama">
</p>
<p align="center">
  <img src="app/src/test/screenshots/dex-light-library.png" width="74%" alt="DeX'te kütüphane tablosu">
  <img src="app/src/test/screenshots/phone-light-library-list.png" width="19%" alt="Telefonda kütüphane listesi">
</p>
<p align="center">
  <img src="app/src/test/screenshots/dex-dark-wishes.png" width="74%" alt="DeX'te Alınacaklar">
  <img src="app/src/test/screenshots/phone-dark-wishes.png" width="19%" alt="Telefonda Alınacaklar">
</p>

<sub>Ekran görüntüleri otomatik testlerden gelir; kitap adları uydurmadır.</sub>

<details>
<summary>English summary</summary>

Kitap Bulucu ("Book Finder") is an Android app for a family library kept in two Excel files on Google Drive. It answers one question: do we own this book, who has it, and on which shelf? It runs on phones, tablets and Samsung DeX with touch, keyboard and mouse. It has no internet permission, no account, no ads and no analytics; the spreadsheets stay the source of truth, and every write is preceded by a re-read and a backup. The interface is built on [desktop-kit](https://github.com/hesaplarimdijital-coder/desktop-kit).

</details>

## Kurulum

1. APK'yı indirin: [kitapbulucu.apk](https://github.com/hesaplarimdijital-coder/kitapbulucu/raw/ci/apk/kitapbulucu.apk).
2. Tablette ya da telefonda dosyayı açın. "Bilinmeyen uygulamalar" izni sorulursa o kez izin verin.
3. Uygulama açılınca "Bu cihaz kimin?" sorusunu yanıtlayın (MKE ya da Barış).
4. İki dosyayı tek tek seçin: önce `Babam.xlsx`, sonra `Benim.xlsx`. Dosya yoksa "Oluştur" boş, başlıklı bir dosya açar.
5. Sütun adları farklıysa uygulama bir kez hangi sütunda ne olduğunu sorar.

Yeni sürüm aynı yoldan kurulur; ayarlar, dosya bağlantıları ve yedekler kalır.

## Drive klasörü

1. Drive'da `Kitap Bulucu` adlı bir klasör açın, `Babam.xlsx` ve `Benim.xlsx` dosyalarını içine koyun.
2. Klasörü babanızla paylaşın ("Düzenleyen" yetkisiyle).
3. İki cihazda da Google Drive uygulamasında bu iki dosyayı "Çevrimdışı kullanılabilir" yapın. Böylece internet yokken de okunur.
4. İsteğe bağlı: Ayarlar → Kitaplık → "Klasör seç" ile klasörü de gösterin. Uygulama o zaman Excel'de açık kalmış dosyaları ve çakışan kopyaları fark edip uyarır.

## Babanın telefonu

1. Telefona Google Drive uygulaması kurulu ve babanızın hesabı açık olsun; paylaşılan klasör "Benimle paylaşılanlar" altında görünür.
2. APK'yı kurun, "Bu cihaz kimin?" sorusuna "MKE" deyin.
3. İki dosyayı Drive'dan seçin. Telefon yalnızca dikey kullanılır.
4. Babanız kendi listesine yazar; sizin listenize bir şey eklemek isterse uygulama önce sorar.

## Kullanım

- **Ara** (Ctrl+K): adın ya da yazarın bir parçasını yazın. Türkçe harfler, şapka ve küçük yazım hataları sorun değil; sözcük sırası önemsiz.
- **Kütüphane**: bütün liste tablo hâlinde; sütun başlığına tıklayınca sıralanır. Sağ tık ya da uzun basış: düzenle, sil, taşı, rafa koy, raftaki öteki kitaplar. Seçili satırda Enter ya da F2 düzenler, Del siler; Shift ya da Ctrl ile birkaç kitap seçilip birlikte silinir ya da rafa konur. "+" yeni kitap ekler (Ctrl+N).
- **Taşı**: kitabı öteki listeye geçirir. Kitaptan birden fazla varsa yalnızca biri taşınır ("Hepsini taşı" da seçilebilir); taşınan kitap yeni listeye rafsız gelir.
- **Raflar**: raf raf kitaplar. "Yeni raf" ile raf oluşturun (raf listesi yalnızca bu cihazda durur); rafı açıp "Kitap ekle" ile kitapları arayıp art arda o rafa koyun. Raf adı değiştirilebilir, boş raf silinebilir.
- **Alınacaklar**: almak istediğiniz kitaplar (Ctrl+Shift+N yeni kayıt). Kitap bir kütüphanede zaten varsa yanında kimde, hangi rafta olduğu yazar. "Aldım" kitabı kütüphanenize geçirir. Ara'da bulunamayan kitap "Alınacaklara ekle" ile listeye yazılır.
- **Geri al** (Ctrl+Z): son değişiklikleri birer birer geri alır; telefonda Ayarlar → Yedek ve aktarma → "Son işlemi geri al".
- **Ayarlar → Yedek ve aktarma**: başka bir Excel'i birleştirme (Ctrl+Shift+O), iki listeyi tek Excel olarak dışa aktarma, bekleyen değişiklikler, yedekten geri yükleme.
- F5 iki dosyayı yeniden okur; Ctrl+O kendi listenizin dosyasını yeniden seçtirir; Ctrl+/ bütün kısayolları gösterir.

## Excel dosyası

Sütunlar: Kitap Adı, Yazar, Raf, Adet, İmzalı, Yayınevi, Yıl, ISBN, Not. Sütunlar adlarından bulunur; sırası ve fazladan sütunlar sorun değildir, tanınmayan sütunlar silinmez. `.xlsx` ve `.csv` okunur; eski `.xls` dosyasını Excel'de ".xlsx olarak kaydet" deyip yeniden seçin.

Alınacaklar listesi aynı dosyada `Alınacaklar` adlı ikinci sayfada durur (Kitap Adı, Yazar, Yayınevi, Not); liste boşken sayfa yazılmaz. Bu sayfa `.csv` dosyada tutulamaz.

## Nasıl geliştirildi

- İş hikâyelere bölündü (şu an 58). Her hikâyenin kabul kriterleri ve durumu [docs/BACKLOG.md](docs/BACKLOG.md) içinde izlenir.
- 865 otomatik test (arama ve Excel okuyucu için kapsamlı) ve 145 referans ekran görüntüsü. Derleme, testler ve ekran görüntüleri her gönderimde GitHub Actions'ta çalışır.
- Ürün tanımı, kararlar ve kabul testleri depo sahibine aittir; kod yapay zekâ kodlama ajanlarıyla (Claude Code) yazıldı. Çalışma kuralları [CLAUDE.md](CLAUDE.md) içinde.
- Sürüm notları: [CHANGELOG.md](CHANGELOG.md).

## Geliştirme

- Kotlin 2.4.20, AGP 9.4.1, Gradle 9.8.2, JDK 17, minSdk 34 (Android 14), compileSdk 37, targetSdk 36, Compose BOM 2026.09.00.
- Arayüz kiti: [desktop-kit](https://github.com/hesaplarimdijital-coder/desktop-kit) (JitPack).
- Excel okuyucu ve yazıcı uygulamanın kendi kodu (`java.util.zip` + `XmlPullParser`); Apache POI kullanılmaz.
- Derleme, testler ve ekran görüntüleri GitHub Actions'ta. APK `ci/apk`, ekran görüntüleri `ci/screenshots` dalında. `dl.google.com` adresine erişen bir ortamda yerel derleme: `tools/dev/setup_local_build.sh`, sonra `ANDROID_HOME=… ./gradlew :app:testDebugUnitTest`.
- APK'nın hep aynı anahtarla imzalanması için iki gizli değer gerekir: `KB_KEYSTORE_BASE64`, `KB_KEYSTORE_PASSWORD`.
- Kitap listesi depoya girmez (`*.xlsx` yok sayılır); testlerde yalnızca uydurma kitaplar var.
- Mimari: `docs/ARCHITECTURE.md`; iş listesi: `docs/BACKLOG.md`; durum: `docs/STATE.md`.

## Lisanslar

Literata yazı tipi SIL Open Font License 1.1 ile dağıtılır (`licenses/Literata-OFL.txt`).
