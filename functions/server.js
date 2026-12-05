const express = require("express");
const {timingSafeEqual} = require("node:crypto");
const {getFirestore} = require("firebase-admin/firestore");
const {refreshPopular} = require("./refresh-popular");
const {
    adminAccounts, stripeSandboxCheckout, stripeSandboxCancel, stripeSandboxReturn, stripeSandboxWebhook
} = require("./index");

const app = express();
app.disable("x-powered-by");
app.get("/healthz", (_req, res) => res.send("PCGK Cinema Stripe Sandbox"));

app.get("/cron/popular", async (req, res) => {
    res.set("Cache-Control", "no-store");
    const secret = process.env.CRON_SECRET;
    if (!secret) return res.sendStatus(503);
    const expected = Buffer.from(`Bearer ${secret}`);
    const actual = Buffer.from(req.get("authorization") || "");
    if (actual.length !== expected.length || !timingSafeEqual(actual, expected)) {
        return res.sendStatus(401);
    }
    try {
        const result = await refreshPopular(getFirestore());
        return res.json({ok: true, ...result});
    } catch (error) {
        console.error("Could not refresh the popular catalog", error);
        return res.sendStatus(500);
    }
});

const json = express.json({limit: "32kb"});
app.post("/adminAccounts", json, adminAccounts);
app.post("/stripeSandboxCheckout", json, stripeSandboxCheckout);
app.post("/stripeSandboxCancel", json, stripeSandboxCancel);
app.get("/stripeSandboxReturn", stripeSandboxReturn);
app.post("/stripeSandboxWebhook", express.raw({type: "application/json", limit: "1mb"}), (req, res, next) => {
    if (!Buffer.isBuffer(req.body)) return res.sendStatus(400);
    req.rawBody = req.body;
    return Promise.resolve(stripeSandboxWebhook(req, res)).catch(next);
});

module.exports = app;

if (require.main === module && !process.env.VERCEL) {
    const port = Number(process.env.PORT || 3000);
    app.listen(port, "0.0.0.0", () => console.log(`PCGK Stripe Sandbox listening on port ${port}`));
}
