# Vakit

Diyanet namaz vakitleri için az pil harcayan Android widget'ları: sıradaki vakte dev geri sayım, altı vakit,
kerahat uyarısı ve kıble.

![Widget'lar](fastlane/metadata/android/tr-TR/images/phoneScreenshots/1.png)

## Özellikler

- **Vakitler ve geri sayım (2×2 widget):** sıradaki vakte saniye saniye geri sayım, altında günün altı vakti;
  sıradaki vakit vurgulu.
- **Kerahat:** akşamdan önceki 45 dakikalık kerahat vakti; ikindiden itibaren başlangıç saati, girince uyarı.
- **Kilit ekranında geri sayım (isteğe bağlı):** sıradaki vakte kalan süre bildirim olarak.
- **Kıble (2×2 widget):** kayıtlı konuma göre kıble açısı. Düğmeye basınca pusula en fazla 60 saniye açılır ve
  ok kıbleyi gösterir.
- **Az pil:** saniyeleri telefonun kendisi sayar. Uygulama yalnızca vakit girince, kerahat başlayınca ve gece
  yarısı kısa süre çalışır; telefonu uyandırmaz. Vakitler ayda bir indirilir.
- **Gizlilik:** reklam, hesap, analiz ya da takip yok. Konum yalnızca düğmeye basınca bir kez alınır ve
  telefondan çıkmaz. Ayrıntılar: [PRIVACY.md](PRIVACY.md).

### Xiaomi / HyperOS

HyperOS ekran kilitlendikten bir süre sonra uygulamaları kapatabiliyor; o zaman widget vakit girişinde
güncellenmez. Bunu önlemek için **Ayarlar → Uygulamalar → Vakit** içinde:

- **Pil tasarrufu → Kısıtlama yok**
- **Otomatik başlatma → Açık**

## Diller

Uygulama ve mağaza metinleri 13 dilde: Türkçe, İngilizce, Almanca, Fransızca, Felemenkçe, Azerbaycan Türkçesi,
Boşnakça, Arnavutça, Arapça, Rusça, İspanyolca, Endonezce ve Urduca. Uygulama telefonun dilini kullanır;
Android 13 ve sonrasında **Ayarlar → Uygulamalar → Vakit → Dil** içinden ayrıca seçilebilir. Telefonun dili
bunlardan biri değilse İngilizce görünür.

Çeviri düzeltmeleri ve yeni diller memnuniyetle karşılanır. Uygulama metinleri
`app/src/main/res/values-<dil>/strings.xml`, mağaza metinleri `fastlane/metadata/android/<dil>/` içinde.
`./gradlew testDebugUnitTest` her dilde aynı anahtarların ve yer tutucuların bulunduğunu denetler.

## Kurulum

En son APK'yı [Releases](https://github.com/devfurkancakir/vakit/releases) sayfasından indirip kurun.
Android 8.0 ve üstü gerekir.

## Veri kaynağı

Vakitler, Diyanet İşleri Başkanlığı vakitlerini sunan resmi olmayan
[ezanvakti.emushaf.net](https://ezanvakti.emushaf.net) servisinden alınır.
**Vakit, Diyanet İşleri Başkanlığı'nın resmi uygulaması değildir ve onunla bir bağı yoktur.**

## Derleme

JDK 17 veya üstü ve Android SDK (platform 36) gerekir.

```sh
./gradlew testDebugUnitTest assembleDebug   # testler ve deneme sürümü
./gradlew assembleRelease                   # yayın sürümü
```

Yayın sürümü, proje kökünde `keystore.properties` varsa onunla imzalanır; yoksa imzasız çıkar.
[keystore.properties.example](keystore.properties.example) dosyasını kopyalayıp doldurun. Anahtar oluşturmak
için:

```sh
keytool -genkeypair -v -keystore ../vakit-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias vakit
```

Anahtar dosyasını ve şifreleri güvenli bir yerde yedekleyin: kaybolursa aynı uygulamaya güncelleme
yayınlanamaz.

## Lisans

[GPL-3.0](LICENSE)

---

## English

Low-power Android widgets for Turkey's official (Diyanet) prayer times, for places in Turkey and around the
world: a large countdown to the next prayer, the day's six times, a makruh time warning before maghrib, an
optional lock screen countdown and a qibla compass that uses sensors only for up to 60 seconds after a tap.
No ads, accounts, analytics or tracking. Prayer times come from the unofficial ezanvakti.emushaf.net service;
this app is not affiliated with Diyanet. Licensed under GPL-3.0.

The app and its store listing are available in English, Turkish, German, French, Dutch, Azerbaijani, Bosnian,
Albanian, Arabic, Russian, Spanish, Indonesian and Urdu. Translation fixes and new languages are welcome:
app texts live in `app/src/main/res/values-<lang>/strings.xml`, store texts in
`fastlane/metadata/android/<locale>/`. `./gradlew testDebugUnitTest` checks that every language has the same
keys and placeholders.
