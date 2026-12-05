const {getAuth} = require("firebase-admin/auth");
const {FieldValue, getFirestore} = require("firebase-admin/firestore");
const {randomUUID} = require("node:crypto");

class RequestError extends Error {
    constructor(status, message) {
        super(message);
        this.status = status;
    }
}

function accountFields(body) {
    const email = typeof body.email === "string" ? body.email.trim() : "";
    const displayName = typeof body.displayName === "string" ? body.displayName.trim() : "";
    if (email.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || displayName.length > 80) {
        throw new RequestError(400, "Kiểm tra email và tên hiển thị (tối đa 80 ký tự).");
    }
    return {email, displayName};
}

async function listAccounts(auth, db, pageToken) {
    const page = await auth.listUsers(100, pageToken || undefined);
    const profiles = page.users.length ? await db.getAll(...page.users.map(user => db.doc(`users/${user.uid}`))) : [];
    const blocks = page.users.length ? await db.getAll(...page.users.map(user => db.doc(`blockedAccounts/${user.uid}`))) : [];
    const accounts = page.users.map((user, i) => ({
        uid: user.uid,
        email: user.email || "",
        displayName: user.displayName || "",
        role: profiles[i].get("role") === "admin" ? "admin" : "user",
        disabled: user.disabled || blocks[i].exists
    }));
    return {accounts, nextPage: page.pageToken || ""};
}

async function createAccount(auth, db, body) {
    const fields = accountFields(body);
    if (typeof body.password !== "string" || body.password.length < 8 || body.password.length > 128) {
        throw new RequestError(400, "Mật khẩu tạm phải có từ 8 đến 128 ký tự.");
    }
    const user = await auth.createUser({...fields, password: body.password, disabled: true});
    try {
        await db.doc(`users/${user.uid}`).set({...fields, photoUrl: "", role: "user", createdAt: FieldValue.serverTimestamp()});
        await auth.updateUser(user.uid, {disabled: false});
    } catch (error) {
        console.error("New account activation failed", error.code || error.name);
        throw new RequestError(503, "Đã tạo tài khoản ở trạng thái khóa. Hãy làm mới danh sách để kiểm tra và mở khóa.");
    }
    return {uid: user.uid};
}

async function changeAccount(auth, db, caller, uid, action, body) {
    if (typeof uid !== "string" || !uid || uid.includes("/") || uid.length > 128 || uid === "." || uid === "..") {
        throw new RequestError(400, "UID tài khoản không hợp lệ.");
    }
    if (uid === caller) throw new RequestError(403, "Hãy chỉnh hồ sơ của chính bạn trong mục Cá nhân.");

    const profileRef = db.doc(`users/${uid}`);
    const blockRef = db.doc(`blockedAccounts/${uid}`);
    const lease = db.doc(`accountAdminLocks/${uid}`);
    const operationId = randomUUID();
    await db.runTransaction(async tx => {
        const lock = await tx.get(lease);
        if ((lock.get("expiresAt") || 0) > Date.now()) {
            throw new RequestError(409, "Tài khoản đang được cập nhật. Hãy thử lại sau.");
        }
        tx.set(lease, {operationId, expiresAt: Date.now() + 120000});
    });

    try {
        const profile = await profileRef.get();
        const target = await auth.getUser(uid).catch(error => {
            // A retry can complete profile cleanup after the Auth user was already deleted.
            if (action === "delete" && error.code === "auth/user-not-found") return null;
            throw error;
        });
        if (!target && !(await blockRef.get()).exists) throw new RequestError(404, "Không tìm thấy tài khoản.");
        const admin = profile.get("role") === "admin";
        if (admin && ["lock", "delete"].includes(action)) {
            throw new RequestError(409, "Hãy chuyển tài khoản về thành viên trước khi khóa hoặc xóa.");
        }
        if (action === "edit") {
            const fields = accountFields(body);
            const update = {...fields};
            if (target.email !== fields.email) update.emailVerified = false;
            await auth.updateUser(uid, update);
            await profileRef.set({...fields, ...(!profile.exists && {role: "user", createdAt: FieldValue.serverTimestamp()})}, {merge: true});
        } else if (action === "role") {
            if (!["admin", "user"].includes(body.role)) throw new RequestError(400, "Vai trò không hợp lệ.");
            if (body.role === "admin" && (target.disabled || (await blockRef.get()).exists)) {
                throw new RequestError(409, "Mở khóa tài khoản trước khi cấp quyền quản trị.");
            }
            await profileRef.set({role: body.role, email: target.email || "", displayName: target.displayName || ""}, {merge: true});
        } else if (action === "unlock") {
            if (!profile.exists) {
                await profileRef.set({email: target.email || "", displayName: target.displayName || "",
                    role: "user", createdAt: FieldValue.serverTimestamp()}, {merge: true});
            }
            await auth.updateUser(uid, {disabled: false});
            await blockRef.delete();
        } else if (action === "lock") {
            await blockRef.set({reason: "locked", updatedAt: FieldValue.serverTimestamp()});
            await auth.updateUser(uid, {disabled: true});
            await auth.revokeRefreshTokens(uid);
        } else if (action === "delete") {
            const payment = await db.doc(`stripeEntitlements/${uid}`).get();
            if ((payment.get("paidThrough")?.toMillis() || 0) > Date.now()) {
                throw new RequestError(409, "Tài khoản còn Premium. Hãy kết thúc gói trước khi xóa.");
            }
            await blockRef.set({reason: "deleted", updatedAt: FieldValue.serverTimestamp()});
            if (target) await auth.deleteUser(uid);
            await profileRef.delete();
        }
        return {uid};
    } finally {
        await db.runTransaction(async tx => {
            const lock = await tx.get(lease);
            if (lock.get("operationId") === operationId) tx.delete(lease);
        }).catch(error => console.error("Account lease release failed", error.code));
    }
}

function adminAccounts(authenticatedUid) {
    return async (req, res) => {
        res.set("Cache-Control", "no-store");
        if (req.method !== "POST") return res.sendStatus(405);
        const caller = await authenticatedUid(req);
        if (!caller) return res.status(401).json({message: "Phiên đăng nhập không còn hợp lệ."});

        const db = getFirestore();
        const auth = getAuth();
        try {
            const profile = await db.doc(`users/${caller}`).get();
            if (profile.get("role") !== "admin") throw new RequestError(403, "Bạn không có quyền quản lý tài khoản.");
            const body = req.body || {};
            const {action, uid} = body;
            if (action === "list") return res.json(await listAccounts(auth, db, body.pageToken));
            if (action === "create") return res.status(201).json(await createAccount(auth, db, body));
            if (["edit", "role", "lock", "unlock", "delete"].includes(action)) {
                return res.json(await changeAccount(auth, db, caller, uid, action, body));
            }
            throw new RequestError(400, "Thao tác tài khoản không hợp lệ.");
        } catch (error) {
            if (error instanceof RequestError) return res.status(error.status).json({message: error.message});
            if (error.code === "auth/email-already-exists") return res.status(409).json({message: "Email đã được sử dụng."});
            if (error.code === "auth/user-not-found") return res.status(404).json({message: "Không tìm thấy tài khoản."});
            if (String(error.code).startsWith("auth/invalid-")) return res.status(400).json({message: "Dữ liệu tài khoản không hợp lệ."});
            console.error("Admin account operation failed", error.code || error.name);
            return res.status(503).json({message: "Máy chủ chưa hoàn tất thao tác. Hãy làm mới danh sách trước khi thử lại."});
        }
    };
}

module.exports = {adminAccounts};
