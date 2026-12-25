/**
 * DEPRECATED LEGACY MIRROR
 *
 * File kanonik yang di-deploy oleh `firebase.json` berada di `/functions/index.ts`.
 * File ini dipertahankan sementara hanya sebagai re-export aman agar tidak ada salinan
 * endpoint tanpa autentikasi atau CORS terbuka yang tertinggal di repositori.
 */
export {
  app,
  createTransaction,
  midtransProxy,
  midtransWebhook,
} from "../../../functions/index";
