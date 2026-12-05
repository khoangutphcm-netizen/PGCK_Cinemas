const {onRequest} = require("firebase-functions/v2/https");
const {defineSecret, defineString} = require("firebase-functions/params");
const {cert, initializeApp} = require("firebase-admin/app");
const {getAuth} = require("firebase-admin/auth");
const {getFirestore, FieldValue, Timestamp} = require("firebase-admin/firestore");
const Stripe = require("stripe");
const {randomUUID} = require("node:crypto");
const {adminAccounts} = require("./admin-accounts");

const credentialJson = process.env.FIREBASE_ADMIN_JSON;
initializeApp(credentialJson ? {credential: cert(JSON.parse(credentialJson))} : undefined);
const db = getFirestore();
const key = defineSecret("STRIPE_SANDBOX_KEY");
const webhookSecret = defineSecret("STRIPE_SANDBOX_WEBHOOK_SECRET");
const month = defineString("STRIPE_MONTH_PRICE");
const year = defineString("STRIPE_YEAR_PRICE");
const region = "us-central1";

function stripeClient() {
    if (!key.value().startsWith("sk_test_")) throw new Error("Expected a Stripe sandbox key");
    return new Stripe(key.value(), {apiVersion: "2024-06-20"});
}

function checkoutReturnUrl() {
    if (process.env.FUNCTIONS_EMULATOR === "true") {
        return "http://10.0.2.2:5001/demo-pcgk-cinema/us-central1/stripeSandboxReturn";
    }
    if (process.env.VERCEL === "1") {
        return "https://videoapp-7b327.web.app/stripe-return.html";
    }
    if (process.env.RENDER_EXTERNAL_URL) {
        const url = new URL("/stripeSandboxReturn", process.env.RENDER_EXTERNAL_URL);
        if (url.protocol !== "https:") throw new Error("Render return URL must use HTTPS");
        return url.toString();
    }
    return `https://${region}-${process.env.GCLOUD_PROJECT}.cloudfunctions.net/stripeSandboxReturn`;
}

async function authenticatedUid(req) {
    const token = /^Bearer (\S+)$/.exec(req.get("authorization") || "");
    if (!token) return null;
    try {
        const {uid} = await getAuth().verifyIdToken(token[1], true);
        return (await db.doc(`blockedAccounts/${uid}`).get()).exists ? null : uid;
    } catch {
        return null;
    }
}

exports.adminAccounts = onRequest({region}, adminAccounts(authenticatedUid));

async function revokeSubscription(uid, subscription) {
    const access = db.collection("stripeEntitlements").doc(uid);
    const canceled = db.collection("stripeCanceledSubscriptions").doc(subscription.id);
    const checkout = db.collection("stripeCheckoutAttempts").doc(uid);
    await db.runTransaction(async tx => {
        const [current, attempt] = await tx.getAll(access, checkout);
        tx.set(canceled, {canceledAt: FieldValue.serverTimestamp()});
        if (current.get("subscriptionId") === subscription.id) {
            tx.update(access, {paidThrough: Timestamp.fromMillis(0), cancelAtPeriodEnd: false});
        }
        if (attempt.exists && subscription.metadata?.checkoutAttempt === attempt.get("id")) {
            tx.delete(checkout);
        }
    });
}

exports.stripeSandboxCheckout = onRequest({region, secrets: [key]}, async (req, res) => {
    if (req.method !== "POST") return res.sendStatus(405);
    const uid = await authenticatedUid(req);
    if (!uid) return res.sendStatus(401);
    const plan = req.body?.plan;
    if (plan !== "month" && plan !== "year") return res.sendStatus(400);

    try {
        const stripe = stripeClient();
        const checkout = db.collection("stripeCheckoutAttempts").doc(uid);
        const entitlement = db.collection("stripeEntitlements").doc(uid);
        const now = Math.floor(Date.now() / 1000);
        const reservation = await db.runTransaction(async tx => {
            const [access, pending] = await tx.getAll(entitlement, checkout);
            if (access.get("paidThrough")?.toMillis() > Date.now()) return null;
            const prior = pending.data();
            if (prior?.expiresAt > now) return prior;
            const next = {
                id: randomUUID(), plan, price: plan === "month" ? month.value() : year.value(),
                expiresAt: now + 3600, tracksSubscription: true
            };
            tx.set(checkout, next);
            return next;
        });
        if (!reservation) return res.status(409).json({message: "Gói Premium đang hoạt động."});
        if (reservation.plan !== plan) return res.status(409).json({
            message: "Đang có phiên mua gói khác. Chọn lại gói cũ để tiếp tục hoặc chờ phiên hết hạn."
        });
        const price = await stripe.prices.retrieve(reservation.price);
        if (price.livemode || !price.active || price.recurring?.interval !== plan
                || price.recurring.interval_count !== 1 || !price.unit_amount) {
            throw new Error("Invalid sandbox subscription price");
        }
        const back = checkoutReturnUrl();
        const metadata = {firebaseUid: uid, plan};
        if (reservation.tracksSubscription) metadata.checkoutAttempt = reservation.id;
        const session = await stripe.checkout.sessions.create({
            mode: "subscription",
            client_reference_id: uid,
            line_items: [{price: reservation.price, quantity: 1}],
            payment_method_types: ["card"],
            expires_at: reservation.expiresAt,
            subscription_data: {metadata},
            success_url: back + "?checkout=complete",
            cancel_url: back + "?checkout=cancel"
        }, {idempotencyKey: reservation.id});
        if (!session.url || session.status !== "open") return res.status(409).json({
            message: "Phiên thanh toán đã đóng. Quay về app để kiểm tra trạng thái."
        });
        return res.json({url: session.url});
    } catch (error) {
        console.error("Stripe checkout failed", error.code || error.name);
        return res.status(503).json({message: "Chưa mở được Stripe Sandbox. Thử lại sau."});
    }
});

exports.stripeSandboxCancel = onRequest({region, secrets: [key]}, async (req, res) => {
    if (req.method !== "POST") return res.sendStatus(405);
    const uid = await authenticatedUid(req);
    if (!uid) return res.sendStatus(401);
    const mode = req.body?.mode;
    const expectedId = req.body?.subscriptionId;
    if ((mode !== "period_end" && mode !== "now") || typeof expectedId !== "string") {
        return res.sendStatus(400);
    }
    try {
        const access = db.collection("stripeEntitlements").doc(uid);
        const snapshot = await access.get();
        const id = snapshot.get("subscriptionId");
        if (!id || id !== expectedId || snapshot.get("environment") !== "stripe_sandbox") {
            return res.status(409).json({message: "Gói đã thay đổi. Hãy kiểm tra trạng thái và thử lại."});
        }
        const stripe = stripeClient();
        let subscription = await stripe.subscriptions.retrieve(id);
        if (subscription.livemode || subscription.metadata?.firebaseUid !== uid) {
            return res.sendStatus(403);
        }
        if (subscription.status !== "canceled") {
            subscription = mode === "now"
                ? await stripe.subscriptions.cancel(id, {invoice_now: false, prorate: false})
                : subscription.cancel_at_period_end ? subscription
                    : await stripe.subscriptions.update(id, {cancel_at_period_end: true});
        }
        if (subscription.status === "canceled") {
            await revokeSubscription(uid, subscription);
            return res.json({canceled: true});
        }
        if (subscription.cancel_at_period_end) {
            await db.runTransaction(async tx => {
                const [current, canceled] = await tx.getAll(
                    access, db.collection("stripeCanceledSubscriptions").doc(id));
                if (current.get("subscriptionId") === id && !canceled.exists) {
                    tx.update(access, {cancelAtPeriodEnd: true});
                }
            });
            return res.json({canceled: false});
        }
        return res.status(409).json({message: "Stripe chưa xác nhận hủy. Hãy kiểm tra trạng thái và thử lại."});
    } catch (error) {
        console.error("Stripe cancellation failed", error.code || error.name);
        return res.status(503).json({message: "Chưa đồng bộ được thao tác hủy. Hãy kiểm tra trạng thái và thử lại."});
    }
});

exports.stripeSandboxReturn = onRequest({region}, (req, res) => {
    res.set("Cache-Control", "no-store").type("html").send(
        '<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width">' +
        '<title>PCGK Cinema</title><h1>Quay lại PCGK Cinema</h1>' +
        '<p>Mở lại app và bấm “Kiểm tra trạng thái” để xem gói Premium.</p></html>'
    );
});

exports.stripeSandboxWebhook = onRequest({region, secrets: [key, webhookSecret]}, async (req, res) => {
    if (req.method !== "POST") return res.sendStatus(405);
    let stripe, event;
    try {
        stripe = stripeClient();
        event = stripe.webhooks.constructEvent(req.rawBody, req.get("stripe-signature"), webhookSecret.value());
    } catch {
        return res.sendStatus(400);
    }
    if (event.livemode) return res.sendStatus(400);
    const object = event.data.object;
    const paid = event.type === "invoice.paid";
    const ended = event.type === "customer.subscription.deleted";
    const subscriptionId = object.subscription || object.parent?.subscription_details?.subscription;
    if ((!paid && !ended) || (paid && !subscriptionId)) return res.sendStatus(200);

    try {
        const subscription = paid ? await stripe.subscriptions.retrieve(subscriptionId) : object;
        const {firebaseUid: uid, plan} = subscription.metadata || {};
        const price = plan === "month" ? month.value() : plan === "year" ? year.value() : null;
        if (subscription.livemode || !uid || uid.includes("/") || !price) return res.sendStatus(200);
        if (ended) {
            await revokeSubscription(uid, subscription);
            return res.sendStatus(200);
        }
        const line = paid && object.lines.data.find(item =>
            (item.price?.id || item.pricing?.price_details?.price) === price
            && (item.type === "subscription" || item.parent?.type === "subscription_item_details"));
        if (paid && (!line || object.status !== "paid" || object.amount_paid <= 0)) return res.sendStatus(200);
        const access = db.collection("stripeEntitlements").doc(uid);
        const invoice = db.collection("stripeInvoices").doc(object.id);
        const canceled = db.collection("stripeCanceledSubscriptions").doc(subscription.id);
        await db.runTransaction(async tx => {
            const [prior, recorded, revoked] = await tx.getAll(access, invoice, canceled);
            const previousId = prior.get("subscriptionId");
            if (recorded.exists) return;
            const paidThrough = line.period.end * 1000;
            tx.create(invoice, {
                uid, plan, amount: object.amount_paid, currency: object.currency,
                environment: "stripe_sandbox", subscriptionId: subscription.id,
                paidAt: Timestamp.fromMillis((object.status_transitions.paid_at || event.created) * 1000),
                recordedAt: FieldValue.serverTimestamp()
            });
            const previousStart = prior.get("subscriptionCreated") || 0;
            const previousEnd = prior.get("paidThrough")?.toMillis() || 0;
            if (!revoked.exists && subscription.status !== "canceled" && subscription.status !== "incomplete_expired"
                    && subscription.created >= previousStart && paidThrough > previousEnd) {
                tx.set(access, {subscriptionId: subscription.id, subscriptionCreated: subscription.created,
                    environment: "stripe_sandbox", plan, paidThrough: Timestamp.fromMillis(paidThrough),
                    cancelAtPeriodEnd: subscription.cancel_at_period_end === true
                        || (previousId === subscription.id && prior.get("cancelAtPeriodEnd") === true)});
            }
        });
        return res.sendStatus(200);
    } catch (error) {
        console.error("Stripe webhook processing failed", error.code || error.name);
        return res.sendStatus(500);
    }
});
