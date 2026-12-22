# NISWA Midtrans Payment Gateway Backend (Firebase Cloud Functions TypeScript / Gen 2)

Backend Firebase Cloud Functions (Node.js / TypeScript) untuk otomasi 100% pembayaran Syahriah dan Top-Up Uang Saku Santri melalui **Midtrans Snap API & Core API** secara aman tanpa menyimpan `MIDTRANS_SERVER_KEY` di dalam APK Android.

## Cloud Functions & Endpoint Tersedia

1. **`createTransaction`** (juga tersedia di Express router sebagai `POST /checkout` & `POST /create-snap-transaction`):
   - Menerima `studentId`, `amount`/`grossAmount`, `customerDetails` (`first_name`, `email`, `phone`), `channel` (`SNAP_ALL`, `QRIS_CORE`, `BRI_VA`), serta metadata `invoiceId`/`purposeType`.
   - Memanggil Midtrans Snap (`/snap/v1/transactions`) atau Core API (`/v2/charge`) menggunakan `MIDTRANS_SERVER_KEY` dari Firebase Secret Manager.
   - Mengembalikan `snapToken` & `redirectUrl` (atau `qr_string` / `va_number`) serta mencatat snapshot awal `PENDING` di `payment_gateway_transactions/{orderId}`.
2. **`midtransWebhook`** (alias `POST /midtrans-webhook` pada `midtransProxy`):
   - Memverifikasi `signature_key = SHA512(order_id + status_code + gross_amount + MIDTRANS_SERVER_KEY)` dengan `crypto.timingSafeEqual`.
   - Saat `transaction_status` adalah `settlement`, `success`, atau `capture` (bukan `challenge`), transaksi Firestore atomik (`db.runTransaction`) berjalan pada named database `ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8`:
     - Memperbarui `payment_gateway_transactions/{orderId}` (`status: "SETTLEMENT"`, `isReconciled: true`).
     - Untuk Top-Up Uang Saku (`TOPUP_SALDO` / `inv_topup_*` / `INV/STR/*`): menambahkan `pocket_money_transactions/pm_gw_{orderId}` (`type: "IN"`, `status: "COMPLETED"`) dan menambah `students/{studentId}.pocketMoneyBalance`.
     - Untuk Tagihan Syahriah: memperbarui `invoices/{invoiceId}.paidAmount` dan status menjadi `"LUNAS"` (atau `"SEBAGIAN"`).
     - Menerbitkan kuitansi digital otomatis di `receipts/KWT-GW-{orderId}`.
3. **`GET /status/:orderId`** (pada `midtransProxy`):
   - Mengecek status order secara real-time ke Midtrans Core API (`/v2/{orderId}/status`).

---

## Langkah Deploy ke Firebase Cloud Functions (Gen 2)

```bash
cd backend/midtrans-proxy
npm install
npm run build
```

Setel secret server (hanya tersimpan di server Google Cloud Secret Manager, tidak masuk ke repo/APK):
```bash
firebase functions:secrets:set MIDTRANS_SERVER_KEY
```

Deploy Cloud Functions:
```bash
firebase deploy --only functions:createTransaction,functions:midtransWebhook,functions:midtransProxy
```

---

## Konfigurasi URL & Dashboard Midtrans

1. **Secrets Panel AI Studio (APK Client)**:
   - `MIDTRANS_BACKEND_URL` = `https://asia-southeast2-<project-id>.cloudfunctions.net/midtransProxy/`
   - `MIDTRANS_CLIENT_KEY` = `SB-Mid-client-...` (atau Live Client Key saat produksi)
   - `MIDTRANS_IS_PRODUCTION` = `false` (Sandbox) / `true` (Live)
   > **Jangan pernah memasukkan `MIDTRANS_SERVER_KEY` ke `.env` root aplikasi Android atau Secrets client!**
2. **Midtrans Dashboard (Settings -> Configuration -> Payment Notification URL)**:
   - Masukkan URL `midtransWebhook`: `https://asia-southeast2-<project-id>.cloudfunctions.net/midtransWebhook` (atau `<URL_midtransProxy>/midtrans-webhook`).
