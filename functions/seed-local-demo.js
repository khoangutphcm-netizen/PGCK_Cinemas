const {initializeApp} = require("firebase-admin/app");
const {getAuth} = require("firebase-admin/auth");
const {getFirestore, FieldValue} = require("firebase-admin/firestore");

// Force both services onto localhost. These accounts are deliberately disposable.
process.env.FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099";
process.env.FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080";
initializeApp({projectId: "demo-pcgk-cinema"});

async function seed() {
    const auth = getAuth();
    const db = getFirestore();
    for (const role of ["user", "admin"]) {
        const email = role + "@pcgk.test";
        let user;
        try {
            user = await auth.getUserByEmail(email);
        } catch (error) {
            if (error.code !== "auth/user-not-found") throw error;
            user = await auth.createUser({email, password: "CinemaTest123!"});
        }
        await db.collection("users").doc(user.uid).set({email, role, createdAt: FieldValue.serverTimestamp()}, {merge: true});
    }
    const media = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4";
    for (const premium of [false, true]) {
        await db.collection("videos").doc(premium ? "demo-premium" : "demo-free").set({
            title: premium ? "Phim Premium thử nghiệm" : "Phim miễn phí thử nghiệm",
            description: "Video mẫu để thử Stripe Sandbox",
            thumbnailUrl: "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            popular: true, premium, schemaVersion: 2,
            episodes: [{episodeNumber: 1, title: "Tập 1", videoUrl: media}]
        }, {merge: true});
    }
    console.log("Local accounts: user@pcgk.test and admin@pcgk.test, password CinemaTest123!");
}
seed().catch(error => { console.error(error.message); process.exitCode = 1; });
