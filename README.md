# SIMP Pesantren Al-Mustaqim (NISWA)

Aplikasi Android native (Kotlin, Jetpack Compose Material 3, Gradle Kotlin DSL) untuk operasional pesantren: data santri, tahfidz, presensi, perizinan, asrama, uang saku, tagihan syahriah, dapur santri, PPDB, dan integrasi pembayaran Midtrans.

## Struktur Proyek Utama

- `app/` — Modul Android utama (Jetpack Compose, Room, WorkManager, Media3, Firebase Auth/Firestore/Storage/App Check/AI Logic).
  - `app/src/debug/java/com/example/util/AppCheckHelper.kt` — Konfigurasi App Check khusus debug (`DebugAppCheckProviderFactory`).
  - `app/src/release/java/com/example/util/AppCheckHelper.kt` — Konfigurasi App Check khusus release (`RecaptchaAppCheckProviderFactory`).
- `functions/` — Backend Cloud Functions resmi (referensi aktif di `firebase.json`) untuk webhook Midtrans dan sinkronisasi Firestore.
- `backend/midtrans-proxy/` — Salinan legacy proxy Midtrans; gunakan `functions/` sebagai sumber kebenaran tunggal untuk deployment baru.
- `firestore.rules` & `storage.rules` — Aturan keamanan Firebase.
- `firestore.test.js` & `storage.test.js` — Pengujian aturan keamanan Firestore/Storage menggunakan Firebase Emulator.

## Setup Lokal

1. Salin `.env.example` menjadi `.env`, lalu isi konfigurasi non-rahasia Midtrans (`MIDTRANS_CLIENT_KEY`, `MIDTRANS_BACKEND_URL`, dll.). **Jangan pernah** menaruh `MIDTRANS_SERVER_KEY` di `.env` sisi klien/APK atau melakukan commit file `.env`.
2. Pastikan `app/google-services.json` tersedia dari project Firebase Anda.
3. Build dan jalankan unit test Android:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Cek tipe, build, dan jalankan unit test Cloud Functions (test mengimpor logika produksi dari hasil build):
   ```bash
   cd functions && npm ci && npm test
   ```
5. Jalankan pengujian aturan Firestore & Storage (memerlukan Firebase Emulator dan Java):
   ```bash
   npm ci && npm run test:rules
   ```
   CI menjalankan langkah yang sama pada job `rules`, serta smoke build `:app:assembleRelease` dengan keystore ephemeral khusus CI.

### Persiapan Import ke Google AI Studio / Mesin Baru

Proyek ini adalah **aplikasi Android native**, sedangkan Google AI Studio hanya
menjalankan aplikasi web — meng-import repo ini ke AI Studio hanya membuka kode
untuk dilihat/diedit dengan bantuan AI, **bukan** build/preview APK. Jalankan
aplikasi di **Android Studio** atau **Firebase Studio**.

Agar clone/import baru langsung bisa dikompilasi:

1. Jalankan skrip penyiapan (tidak pernah menimpa file yang sudah ada):
   ```bash
   ./scripts/prepare-local.sh        # Linux/macOS
   powershell -ExecutionPolicy Bypass -File scripts/prepare-local.ps1  # Windows
   ```
   Atau salin manual: `app/google-services.example.json` → `app/google-services.json`
   dan `.env.example` → `.env`.
2. `app/google-services.json` hasil salinan adalah **dummy khusus kompilasi**
   (template yang sama dipakai CI). Untuk terhubung ke backend Firebase sungguhan,
   ganti dengan file dari Firebase Console (package `com.aistudio.simpalmustaqim.kmpzqt`).
   File asli **tidak pernah di-commit** (sudah tercantum di `.gitignore`).
3. Tanpa `.env`, build memakai `.env.example` sebagai fallback (plugin
   *secrets-gradle*); isi `.env` asli untuk pembayaran Midtrans sungguhan.
4. Deploy backend lewat Firebase CLI: `firebase deploy --only functions`
   dan `firebase deploy --only firestore:rules`. Build TypeScript functions
   dijalankan otomatis oleh `predeploy` di `firebase.json`.
   **Alternatif via GitHub Actions** (manual, tidak pernah otomatis saat push):
   sekali saja admin menjalankan `firebase login:ci` lalu menyimpan tokennya
   sebagai secret repository `FIREBASE_TOKEN` (Settings → Secrets and variables
   → Actions), kemudian deploy dipicu dari tab **Actions → Deploy Firebase
   (manual) → Run workflow** dengan mengisi project ID asli (field `project_id`
   pada `google-services.json` asli; repo ini sengaja tidak memakai `.firebaserc`)
   dan memilih target (`functions`, `firestore:rules`, `storage:rules`, atau `all`).
   Token CI Firebase memberi hak deploy ke project — perlakukan seperti kredensial
   produksi dan jangan pernah di-commit.

## Catatan Keamanan Penting

- **Akun Staf Bawaan:** Kata sandi default staf di `SimpRepository.kt` hanya aktif pada build `BuildConfig.DEBUG` (pengembangan & unit test). Pada build rilis, kata sandi staf dimulai kosong (*fail-closed*) hingga ditetapkan oleh Admin/backend.
- **Hashing & Sandi:** Kredensial akun baru disimpan sebagai `PBKDF2WithHmacSHA256` (salt acak per sandi, verifikasi waktu-konstan) melalui `PasswordHasher`. Hash SHA-256 lama tetap dapat diverifikasi saat login agar akun existing tidak terkunci, tetapi tidak lagi dibuat untuk kredensial baru; nilai tersimpan non-hash selalu gagal verifikasi (*fail-closed*).
- **PPDB:** Penyimpanan lokal menggunakan `EncryptedSharedPreferences` di perangkat (fallback privat hanya saat Android Keystore tidak tersedia di lingkungan test JVM). Koleksi `tbl_ppdb` dilindungi di `firestore.rules`.
- **Firebase Storage & Named Database:** Karena proyek menggunakan named Firestore database (`firebase.json`), `storage.rules` memvalidasi akses berdasarkan custom claims token (`role`, `linkedStudentId`) dan metadata `uploadedBy`, bukan `firestore.get()` ke `(default)`. Function trigger `syncStorageClaims` di `functions/index.ts` menyelaraskan claims tersebut dari dokumen `users` aktif setiap kali roles/linkage berubah; perubahan berlaku pada token berikutnya (refresh otomatis/berikutnya).
- **Room Database:** Migrasi destruktif dimatikan di `AppDatabase.kt` agar catatan lokal yang belum tersinkron tidak terhapus diam-diam. Setiap perubahan skema wajib disertai objek `Migration`.
- **Build Rilis:** `isMinifyEnabled = true`, `isShrinkResources = true`, dan `debugImplementation(libs.firebase.appcheck.debug)` sudah aktif di `app/build.gradle.kts`. Uji APK rilis secara menyeluruh setelah setiap pembaruan model/serializer.

## Roadmap Modularisasi Bertahap

Beberapa file saat ini masih berukuran besar (`SimpRepository.kt`, `PpdbScreen.kt`, `PocketMoneyRepository.kt`, `AttendanceRepository.kt`, `DisciplinePointScreen.kt`, `DisciplineLeaveRepository.kt`). Tahap pemecahan yang direkomendasikan:

1. Pisahkan utilitas murni & serializer (dimulai dari `PasswordHasher.kt` dan pemisahan `AppCheckHelper.kt`).
2. Ekstrak seed data dan JSON mapper `PpdbRepository.kt` ke file terpisah.
3. Pecah komponen tab/dialog besar di `PpdbScreen.kt` dan `DisciplinePointScreen.kt` ke paket `ui/screens/ppdb/` dan `ui/screens/discipline/`.
4. Pecah listener Firestore dari `SimpRepository.kt` ke kelas `SyncCoordinator` per domain.
