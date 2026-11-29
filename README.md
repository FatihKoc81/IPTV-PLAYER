# IPTV Player

Android telefon ve Android TV'de çalışan, M3U listesi destekli basit IPTV oynatıcı.

## Özellikler
- M3U / M3U8 liste ekleme: **adres (URL)** ile veya **cihazdaki dosyadan**
- Kategoriler (`group-title`), kanal logoları (`tvg-logo`), arama
- Favoriler (kanala uzun basın)
- HLS (.m3u8), MPEG-TS, DASH ve normal video yayınları (ExoPlayer / Media3)
- Kanal başına `User-Agent` / `Referer` desteği (`#EXTVLCOPT` ve `adres|User-Agent=...`)
- Android TV: kumanda ile tam kullanım, TV ana ekranında görünür
- İzlerken kanal değiştirme: kumandada **YUKARI/AŞAĞI** veya **CH+/CH−**, telefonda **yukarı/aşağı kaydırma**

## APK'yı indirme
Her `main` dalına gönderimde GitHub Actions APK'yı otomatik derler:
**Releases → en son sürüm → `IPTV-Player.apk`**. Telefonda indirip açın
(bilinmeyen kaynaklardan kuruluma izin vermeniz istenir).

Android TV'ye kurmak için: APK'yı USB bellekle aktarın veya TV'ye "Downloader" uygulamasını kurup
release sayfasındaki APK bağlantısını girin.

## M3U nedir, nereden bulunur?
M3U, kanal adlarını ve yayın adreslerini alt alta yazan bir metin dosyasıdır:

```
#EXTM3U
#EXTINF:-1 tvg-logo="https://.../logo.png" group-title="Haber",Kanal Adı
https://yayin-adresi/playlist.m3u8
```

Ücretsiz ve yasal kaynak: [iptv-org/iptv](https://github.com/iptv-org/iptv) (dünyadaki açık yayınlar)
- Türkiye: `https://iptv-org.github.io/iptv/countries/tr.m3u`
- Tüm kanallar: `https://iptv-org.github.io/iptv/index.m3u`

## Kendin derlemek
```
./gradlew assembleRelease
```
APK: `app/build/outputs/apk/release/app-release.apk`

> Not: `keystore/app.keystore` herkese açık bir imza anahtarıdır; amacı her derlemenin aynı imzayla
> çıkıp güncellemelerin sorunsuz kurulmasıdır. Uygulamayı Play Store'a koyacaksanız kendi gizli anahtarınızı kullanın.

## 🎙️ Kendi sesinle dublaj (F-STUDIO)
Film ve dizileri **kendi klonlanmış sesinle Türkçe** izleyebilirsin. Ağır işi (yazıya dökme, çeviri, ses klonlama)
ücretsiz Google Colab GPU'su yapar; uygulama oraya bağlanır.

1. `server/F-STUDIO-IPTV.ipynb` dosyasını Google Colab'da aç (Dosya → Not defteri yükle), T4 GPU seç.
2. 1. hücre: kurulum. 2. hücre: şifre yaz, çalıştır → bir link ve **eşleşme kodu** çıkar.
3. Linki telefonda aç, **Kayıt** sekmesinde ses profilini oluştur, 2-3 tane 15-30 sn kayıt ekle.
4. Uygulama → ⚙ Ayarlar → eşleşme kodu + şifre → "Bağlan ve sesleri getir" → sesini seç → Kaydet.
5. Bir filme **uzun bas → Dublajlı izle**.

Nasıl çalışır: video 60 sn'lik parçalara ayrılır. Her parçada konuşmalar Whisper ile yazıya dökülür,
NLLB-200 ile Türkçeye çevrilir, Chatterbox ile senin sesinle okunur; orijinal müzik/efektler kısık sesle altta kalır.
Parça hazır değilse video bekler. Dublajlanan parçalar Drive'da saklanır, aynı film tekrar işlenmez.

- Yalnızca süresi belli videolarda çalışır (film/dizi); canlı kanallarda çalışmaz.
- Colab ücretsiz sürümü bir süre kullanılmazsa kapanır; 1. ve 2. hücreyi yeniden çalıştırman yeterli.
- Eşleşme kodu, Colab'ın her seferinde değişen adresini uygulamaya iletmek için ntfy.sh'yi kullanır
  (yalnızca adres paylaşılır, şifre değil). İstemezsen ayarlarda adresi elle gir.
- Sunucu kodu `server/` klasöründe; değiştirince `python server/build_notebook.py` ile not defterini yeniden üret.
