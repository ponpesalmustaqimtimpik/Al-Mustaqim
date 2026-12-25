# DEPRECATED — Backend Legacy Mirror

Direktori `backend/midtrans-proxy/` **sudah tidak menjadi sumber deploy utama** karena `firebase.json` mengarah ke direktori kanonik **`/functions`** (`functions/index.ts`).

Gunakan **`/functions`** untuk seluruh pengembangan, pengujian, dan deployment:
- `createTransaction`
- `midtransWebhook` (top-up uang saku + pelunasan tagihan syahriah + kuitansi digital atomik)
- `midtransProxy` (`/checkout`, `/createTransaction`, `/status/:orderId`, `/midtrans-webhook`, `/health`)

Lihat **`functions/.env.example`** untuk daftar variabel lingkungan yang diperlukan.
> **Jangan pernah memasukkan `MIDTRANS_SERVER_KEY` ke `.env` root aplikasi Android atau Secrets client!**
