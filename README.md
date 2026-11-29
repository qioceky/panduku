# PanduKu

Pemandu belajar Android (clean-room, ditulis dari nol): panel floating di atas
aplikasi lain, membaca teks layar lewat aksesibilitas, lalu meminta petunjuk
bertahap ke AI memakai API key milik user sendiri (Gemini / ChatGPT / Grok).

Fitur v1.1.0 (tahap 1 + 2):
- Aplikasi utama: provider AI, API key + key cadangan, model, batas waktu,
  bahasa tujuan translate, tes API, status izin, statistik pemakaian.
- Panel floating: tab PANDU (baca layar -> petunjuk P1/P2/P3 + JAWAB + penjelasan),
  CHAT, RINGKAS (layar/teks), TRANSLATE (Google gtx, cadangan MyMemory).
- Mode Web: browser bawaan yang membaca isi halaman lalu menampilkan petunjuk.
- Chat dengan foto: foto soal/materi dikirim ke AI vision provider terpilih, input suara.
- Tema floating transparan/kaca (Kaca/Putih/Krem/Gelap) + slider opacity panel,
  blur belakang (Android 12+), ukuran panel, ukuran & transparansi gelembung;
  gelembung snap ke tepi, panel bisa digeser lewat header.
- Tab LATIHAN (5 soal + kunci tersembunyi), KARTU (flashcard balik/berikutnya),
  TEKS (jelaskan teks/clipboard), RIWAYAT (navigasi hasil sebelumnya).
- Foto Layar (screenshot aksesibilitas Android 11+) untuk soal berupa gambar,
  Tambah Bacaan (kumpulkan beberapa layar manual), Bacakan hasil (TTS).
- Riwayat hasil lokal + bagikan, grafik statistik, gaya jawaban (singkat/lengkap/
  langkah + bahasa + instruksi tambahan), pengingat belajar harian,
  periksa pembaruan via GitHub Releases.

Batas yang disengaja:
- PanduKu hanya MEMBACA layar/halaman dan menampilkan petunjuk. Ia tidak
  menekan tombol, tidak mengisi jawaban, tidak melakukan gesture.
- Layar login (kolom password) tidak diproses.
- Tidak ada server PanduKu; API key hanya dikirim ke provider pilihan user.
- Tanpa iklan, tanpa analitik.

Build hanya via GitHub Actions dengan keystore yang di-pin sejak rilis pertama
(secret PANDUKU_*). Package: id.panduku.
