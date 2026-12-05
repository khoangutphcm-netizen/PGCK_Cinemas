const {initializeApp} = require("firebase-admin/app");
const {getFirestore, Timestamp} = require("firebase-admin/firestore");

const LIMIT = 10;
const WEEK_MS = 7 * 24 * 60 * 60 * 1000;

async function refreshPopular(db, now = Timestamp.now()) {
    const cutoff = Timestamp.fromMillis(now.toMillis() - WEEK_MS);
    const events = await db.collection("viewEvents")
        .where("createdAt", ">=", cutoff).where("createdAt", "<=", now).get();
    const scores = new Map();
    for (const event of events.docs) {
        const {videoId, createdAt} = event.data();
        if (typeof videoId !== "string" || !(createdAt instanceof Timestamp)) continue;
        const score = scores.get(videoId) || {views: 0, latest: 0};
        score.views++;
        score.latest = Math.max(score.latest, createdAt.toMillis());
        scores.set(videoId, score);
    }
    const ranked = [...scores.keys()].sort((a, b) => scores.get(b).views - scores.get(a).views
        || scores.get(b).latest - scores.get(a).latest || a.localeCompare(b));
    const shelf = db.doc("popular/current");
    const history = db.collection("popularHistory");

    return db.runTransaction(async tx => {
        const [current, catalog] = await Promise.all([tx.get(shelf), tx.get(db.collection("videos"))]);
        const refreshedAt = current.get("refreshedAt");
        if (refreshedAt && refreshedAt.toMillis() >= now.toMillis()) return;
        const movies = new Map(catalog.docs.map(doc => [doc.id, doc.data()]));
        const pinned = movie => movie?.isPopular === true || movie?.popular === true;
        const pins = [...movies.values()].filter(pinned).length;
        const capacity = Math.max(0, LIMIT - pins);
        const eligible = id => movies.has(id) && movies.get(id).videoType !== "TRAILER" && !pinned(movies.get(id));
        const items = (current.get("items") || [])
            .filter(item => eligible(item.videoId) && item.expiresAt.toMillis() > now.toMillis())
            .slice(0, capacity);
        const active = new Set(items.map(item => item.videoId));
        const expiresAt = Timestamp.fromMillis(now.toMillis() + WEEK_MS);
        const candidates = ranked.filter(id => eligible(id) && !active.has(id));

        // Read history in batches so a long-running catalog can skip previously featured titles.
        for (let offset = 0; items.length < capacity && offset < candidates.length; offset += 25) {
            const batch = candidates.slice(offset, offset + 25);
            const markers = await tx.getAll(...batch.map(id => history.doc(id)));
            for (const marker of markers) {
                if (items.length === capacity) break;
                if (!marker.exists) items.push({videoId: marker.id, expiresAt});
            }
        }
        for (const item of items) {
            if (!active.has(item.videoId)) {
                tx.create(history.doc(item.videoId), {firstAutoFeaturedAt: now});
            }
        }
        tx.set(shelf, {items, refreshedAt: now});
        return {automatic: items.length, pinned: Math.min(pins, LIMIT)};
    });
}

if (require.main === module) {
    const projectId = process.argv[2];
    if (!projectId) {
        console.error("Usage: node refresh-popular.js <Firebase project ID>");
        process.exitCode = 1;
    } else {
        initializeApp({projectId});
        refreshPopular(getFirestore()).then(result => console.log(result || "Already refreshed"))
            .catch(error => { console.error(error.message); process.exitCode = 1; });
    }
}

module.exports = {refreshPopular};
