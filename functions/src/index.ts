import { initializeApp } from "firebase-admin/app";
import { setGlobalOptions } from "firebase-functions/v2";
import { REGION } from "./config.js";

initializeApp();
setGlobalOptions({ region: REGION, maxInstances: 10 });

export { createOrder, confirmPayment, razorpayWebhook } from "./payments.js";
export { verifyPlayPurchase, playRtdn } from "./billing.js";
export { bookSlot, assessorUpdateBooking } from "./bookings.js";
export { submitDossier, completeDossier } from "./dossiers.js";
export { deleteAccount } from "./account.js";
export { refreshNews } from "./news.js";
