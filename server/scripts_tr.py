"""Kayıt için okunacak Türkçe metinler. Farklı tonlar = daha iyi klon."""

READING_SCRIPTS = {
    "Belgesel anlatıcı": [
        "Binlerce yıl önce, bu topraklarda yaşayan insanlar gökyüzüne baktılar ve yıldızların düzeninde bir anlam aradılar.",
        "Anadolu'nun kalbinde, rüzgârın yonttuğu peri bacaları, zamanın sabırla işlediği birer heykel gibi yükselir.",
        "Kartal, kanatlarını açtığında iki metreyi aşan bir genişliğe ulaşır ve avını kilometrelerce öteden fark eder.",
    ],
    "Reklam / tanıtım": [
        "Yeni nesil teknolojiyle tanışın. Daha hızlı, daha güçlü, daha akıllı.",
        "Bu fırsat sadece bu hafta sonuna kadar geçerli. Kaçırmayın!",
        "Güven, yılların tecrübesiyle kazanılır. Biz, otuz yıldır yanınızdayız.",
    ],
    "Sesli kitap": [
        "Kapı gıcırdayarak açıldı. İçerisi karanlıktı; yalnızca pencereden süzülen ay ışığı, tozlu döşemeye solgun bir yol çiziyordu.",
        "\"Buraya neden geldin?\" diye sordu yaşlı adam, sesinde ne öfke ne de şaşkınlık vardı.",
        "O gece, hayatının geri kalanını değiştirecek kararı verdi ve bir daha asla arkasına bakmadı.",
    ],
    "Dublaj / karakter": [
        "Beni hafife alma evlat. Bu krallığı ben kurdum, ben de yıkarım!",
        "Sakin ol. Her şey kontrol altında... en azından şimdilik.",
        "Savaş bitmedi. Daha yeni başlıyor.",
    ],
    "Fonetik denge (tüm sesler)": [
        "Pijamalı hasta yağız şoföre çabucak güvendi.",
        "Şu çılgın Türk öğrencisi, ağır ödevini çabuk bitirip doğa yürüyüşüne çıktı.",
        "Saat on dokuz kırk beşte, yüzde yetmiş üç ihtimalle yağmur bekleniyor; lütfen şemsiyenizi unutmayın.",
    ],
}

RECORDING_TIPS = """
**Bedava ama profesyonel kayıt için:**
- Telefonun ses kaydedicisi bile yeter; ayarlardan **WAV / yüksek kalite** seç.
- Gardırobun önünde, kıyafetlerin arasında kaydet (doğal ses yalıtımı). Battaniye de olur.
- Ağzınla mikrofon arası ~15-20 cm, hafif yandan konuş (patlamalı 'p/b' sesleri azaltır).
- Klima, buzdolabı, fan kapalı. Kayda 2 sn sessizlikle başla.
- Davudi ses için: rahat otur, göğüsten konuş, acele etme. Su iç, gazlı içecek yok.
- Her parçayı 1-3 dk arası kaydet. Tek tonda değil; anlatıcı, reklam, karakter gibi farklı stillerde oku.
- ElevenLabs Professional Clone için hedef: **en az 30 dk, ideal 1-2 saat** temiz kayıt.
"""
