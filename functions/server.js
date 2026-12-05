const express = require("express");
const {
    stripeSandboxCheckout, stripeSandboxCancel, stripeSandboxReturn, stripeSandboxWebhook
} = require("./index");

const app = express();
app.disable("x-powered-by");
app.get("/healthz", (_req, res) => res.send("PCGK Cinema Stripe Sandbox"));

const json = express.json({limit: "32kb"});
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
