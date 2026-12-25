# SIMP Pesantren Al-Mustaqim (NISWA)

Aplikasi Android native (Kotlin, Jetpack Compose Material 3, Gradle Kotlin DSL) untuk operasional pesantren: data santri, tahfidz, presensi, perizinan, asrama, uang saku, tagihan syahriah, dapur santri, PPDB, dan integrasi pembayaran Midtrans.

## Struktur Proyek Utama

- `app/` — Modul Android utama (Jetpack Compose, Room, WorkManager, Media3, Firebase Auth/Firestore/Storage/App Check/AI Logic).
  - `app/src/debug/java/com/example/util/AppCheckHelper.kt` — Konfigurasi App Check khusus debug (`DebugAppCheckProviderFactory`).
  - `app/src/release/java/com/example/util/AppCheckHelper.kt` — Konfigurasi App Check khusus release (`RecaptchaAppCheckProviderFactory`).
- `functions/` — Backend Cloud Functions resmi (referensi aktif di `firebase.json`) untuk webhook Midtrans dan sinkronisasi Firestore.
- `backend/midtrans-proxy/` — Salinan legacy proxy Midtrans; gunakan `functions/` sebagai sumber kebenaran tunggal untuk deployment baru.
- `firestore.rules` & `storage.rules` — Aturan keamanan Firebase.
- `firestore.test.js` — Pengujian aturan keamanan Firestore menggunakan Firebase Emulator.

## Setup Lokal

1. Salin `.env.example` menjadi `.env`, lalu isi konfigurasi non-rahasia Midtrans (`MIDTRANS_CLIENT_KEY`, `MIDTRANS_BACKEND_URL`, dll.). **Jangan pernah** menaruh `MIDTRANS_SERVER_KEY` di `.env` sisi klien/APK atau melakukan commit file `.env`.
2. Pastikan `app/google-services.json` tersedia dari project Firebase Anda.
3. Build dan jalankan unit test Android:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Cek tipe dan build Cloud Functions:
   ```bash
   cd functions && npm ci && npm run typecheck && npm run build
   ```
5. Jalankan pengujian aturan Firestore (memerlukan Firebase Emulator):
   ```bash
   firebase emulators:exec --only firestore "node --test firestore.test.js"
   ```

## Catatan Keamanan Penting

- **Akun Staf Bawaan:** Kata sandi default staf di `SimpRepository.kt` hanya aktif pada build `BuildConfig.DEBUG` (pengembangan & unit test). Pada build rilis, kata sandi staf dimulai kosong (*fail-closed*) hingga ditetapkan oleh Admin/backend.
- **Hashing & Sandi:** Gunakan `PasswordHasher` (`PBKDF2WithHmacSHA256` dengan salt acak dan perbandingan waktu-konstan). Fungsi `hashSha256Hex` dipertahankan untuk kompatibilitas hash legacy dan melempar exception bila gagal (tidak pernah mengembalikan plaintext).
- **PPDB:** Penyimpanan lokal menggunakan `EncryptedSharedPreferences` di perangkat (fallback privat hanya saat Android Keystore tidak tersedia di lingkungan test JVM). Koleksi `tbl_ppdb` dilindungi di `firestore.rules`.
- **Firebase Storage & Named Database:** Karena proyek menggunakan named Firestore database (`firebase.json`), `storage.rules` memvalidasi akses berdasarkan custom claims token (`role`, `linkedStudentId`) dan metadata `uploadedBy`, bukan `firestore.get()` ke `(default)`.
- **Room Database:** Migrasi destruktif dimatikan di `AppDatabase.kt` agar catatan lokal yang belum tersinkron tidak terhapus diam-diam. Setiap perubahan skema wajib disertai objek `Migration`.
- **Build Rilis:** `isMinifyEnabled = true`, `isShrinkResources = true`, dan `debugImplementation(libs.firebase.appcheck.debug)` sudah aktif di `app/build.gradle.kts`. Uji APK rilis secara menyeluruh setelah setiap pembaruan model/serializer.

## Roadmap Modularisasi Bertahap

Beberapa file saat ini masih berukuran besar (`SimpRepository.kt`, `PpdbScreen.kt`, `PocketMoneyRepository.kt`, `AttendanceRepository.kt`, `DisciplinePointScreen.kt`, `DisciplineLeaveRepository.kt`). Tahap pemecahan yang direkomendasikan:

1. Pisahkan utilitas murni & serializer (dimulai dari `PasswordHasher.kt` dan pemisahan `AppCheckHelper.kt`).
2. Ekstrak seed data dan JSON mapper `PpdbRepository.kt` ke file terpisah.
3. Pecah komponen tab/dialog besar di `PpdbScreen.kt` dan `DisciplinePointScreen.kt` ke paket `ui/screens/ppdb/` dan `ui/screens/discipline/`.
4. Pecah listener Firestore dari `SimpRepository.kt` ke kelas `SyncCoordinator` per domain.
