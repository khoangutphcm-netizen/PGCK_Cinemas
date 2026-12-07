package com.example.pgck2;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Separate admin surface; the inherited editor still owns upload and episode forms. */
public class AdminPanelActivity extends MainActivity {
    private LinearLayout rows,tools;
    private TextView status;
    private EditText search;
    private MaterialButton retry;
    private MaterialButton viewerMode;
    private LinearLayout stateRow;
    private ScrollView scroll;
    private AdminStatsSection stats;
    private PremiumOrdersSection orders;
    private static final String[] TABS = {"stats", "videos", "users", "orders"};
    private String tab="stats",verifiedUid;
    private boolean verified,active,loading;
    private boolean accountBusy;
    private int generation;
    private final List<DocumentSnapshot> cache=new ArrayList<>();
    private final List<JSONObject> accounts = new ArrayList<>();
    private String nextAccountsPage = "";
    private final FirebaseFirestore database=FirebaseFirestore.getInstance();
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
    private LinearLayout column(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);return box;}
    private MaterialButton button(String title,int tint){MaterialButton b=new MaterialButton(this);b.setText(title);b.setTextSize(12);b.setTextColor(-1);b.setCornerRadius(dp(12));b.setAllCaps(false);b.setBackgroundTintList(ColorStateList.valueOf(tint));b.setMinWidth(0);b.setMinimumWidth(0);return b;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);if(state!=null)tab=state.getString("adminTab","stats");
        LinearLayout root=column();root.setId(R.id.main);root.setBackgroundColor(0xff101119);root.setPadding(dp(18),dp(18),dp(18),dp(12));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);root.addView(header);
        LinearLayout headings=column();header.addView(headings,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=text("PCGK CINEMA  /  ADMIN",11,0xffff7a87);brand.setLetterSpacing(.08f);headings.addView(brand);
        TextView heading=text("Quản trị",23,-1);heading.setTypeface(null,1);headings.addView(heading);
        viewerMode = button("Chế độ người xem", 0xff652b40);
        viewerMode.setMinHeight(dp(48));
        viewerMode.setVisibility(View.GONE);
        header.addView(viewerMode);
        viewerMode.setOnClickListener(v -> {
            if (verified && sameSession()) SessionNavigation.viewer(this);
        });
        addTabs(root);
        stats = new AdminStatsSection(this, () -> canView("stats"),
                state == null ? null : state.getBundle("statsFilters"));
        orders = new PremiumOrdersSection(this, () -> canView("orders"));
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(-1);root.addView(search,new LinearLayout.LayoutParams(-1,dp(54)));if(state!=null)search.setText(state.getString("adminSearch",""));search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(verified&&!loading)render();}public void afterTextChanged(android.text.Editable e){}});
        search.setVisibility(View.GONE);
        tools=new LinearLayout(this);root.addView(tools);stateRow=new LinearLayout(this);stateRow.setGravity(Gravity.CENTER_VERTICAL);root.addView(stateRow);status=text("",12,0xffa9b2c4);stateRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));retry=button("Làm mới",0xff29374e);stateRow.addView(retry);retry.setOnClickListener(v->verify());
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setPadding(0,0,0,dp(16));rows=column();scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout safeArea=column();safeArea.setBackgroundColor(0xff101119);safeArea.addView(root,new LinearLayout.LayoutParams(-1,-1));setContentView(safeArea);CinemaStyle.applyInsets(safeArea);
    }

    private void addTabs(LinearLayout root) {
        TabLayout navigation = new TabLayout(this);
        navigation.setTabMode(TabLayout.MODE_SCROLLABLE);
        navigation.setTabGravity(TabLayout.GRAVITY_START);
        navigation.setTabTextColors(0xffbfc1ce, 0xfffff3f6);
        navigation.setSelectedTabIndicatorColor(0xffed4b66);
        navigation.setTabRippleColor(ColorStateList.valueOf(0x24ed4b66));
        String[] names = {"Thống kê", "Video", "Tài khoản", "Đơn Premium"};
        int selected = Math.max(0, Arrays.asList(TABS).indexOf(tab));
        tab = TABS[selected];
        for (int i = 0; i < TABS.length; i++) {
            navigation.addTab(navigation.newTab().setText(names[i]), i == selected);
        }
        root.addView(navigation);
        navigation.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab item) {
                tab = TABS[item.getPosition()];
                if (scroll != null) scroll.scrollTo(0, 0);
                load();
            }
            @Override public void onTabUnselected(TabLayout.Tab item) {}
            @Override public void onTabReselected(TabLayout.Tab item) {}
        });
    }

    @Override protected void onResume(){super.onResume();active=true;verify();}
    @Override protected void onPause(){active=false;verified=false;generation++;stats.stop();orders.stop();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("adminTab",tab);state.putString("adminSearch",search.getText().toString());state.putBundle("statsFilters",stats.saveFilters());}
    private boolean sameSession(){FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();return active&&!isFinishing()&&user!=null&&user.getUid().equals(verifiedUid);}
    private boolean canView(String section){return verified&&sameSession()&&section.equals(tab);}
    private void verify(){
        if (status == null || !active) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { SessionNavigation.welcome(this); return; }
        int token = ++generation;
        verified = false;
        loading = true;
        stats.stop();
        orders.stop();
        rows.removeAllViews();
        tools.removeAllViews();
        viewerMode.setVisibility(View.GONE);
        retry.setEnabled(false);
        search.setEnabled(false);
        search.setVisibility(View.GONE);
        stateRow.setVisibility(View.VISIBLE);
        status.setText("Đang xác minh quyền quản trị…");
        SessionNavigation.loadRole(user).addOnCompleteListener(task -> {
            if (!active || isFinishing() || token != generation || !SessionNavigation.isCurrentUser(user)) return;
            if (!task.isSuccessful()) {
                loading = false;
                retry.setEnabled(true);
                status.setText("Chưa xác minh được quyền. Bấm Làm mới để thử lại.");
                return;
            }
            if (!SessionNavigation.isAdmin(task.getResult())) {
                Toast.makeText(this, "Tài khoản chưa có quyền quản trị.", Toast.LENGTH_LONG).show();
                SessionNavigation.viewer(this);
                return;
            }
            verified = true;
            verifiedUid = user.getUid();
            viewerMode.setVisibility(View.VISIBLE);
            load();
            restoreAdminDraft();
        });
    }
    @Override protected void onCatalogChanged(){if(verified&&sameSession())load();}
    @Override protected boolean canEditCatalog(){return verified&&sameSession();}
    private void load(){
        if (!verified || !sameSession()) return;
        int token = ++generation;
        loading = true;
        stats.stop();
        orders.stop();
        rows.removeAllViews();
        tools.removeAllViews();
        cache.clear();
        boolean isStats = "stats".equals(tab);
        boolean isOrders = "orders".equals(tab);
        boolean report = isStats || isOrders;
        search.setVisibility(report ? View.GONE : View.VISIBLE);
        stateRow.setVisibility(report ? View.GONE : View.VISIBLE);
        if (report) {
            loading = false;
            if (isStats) {
                rows.addView(stats);
                stats.start();
            } else {
                rows.addView(orders);
                orders.start();
            }
            return;
        }
        search.setEnabled(true);
        search.setHint("users".equals(tab) ? "Tìm theo email, tên hoặc UID" : "Tìm tên phim, mô tả hoặc thể loại");
        if (tab.equals("users")) {
            accounts.clear();
            nextAccountsPage = "";
            MaterialButton add = button("Tạo tài khoản", 0xffa12341);
            add.setMinHeight(dp(48));
            tools.addView(add, new LinearLayout.LayoutParams(-1, -2));
            add.setOnClickListener(v -> { if (canManageAccounts()) accountForm(null); });
            loadAccounts("", token);
            return;
        }
        if(tab.equals("videos")){MaterialButton add=button("+ Thêm phim mới",0xffe50924),genres=button("Thể loại",0xff24514b);LinearLayout.LayoutParams addParams=new LinearLayout.LayoutParams(0,-2,1);addParams.rightMargin=dp(8);tools.addView(add,addParams);tools.addView(genres,new LinearLayout.LayoutParams(0,-2,1));add.setOnClickListener(v->{if(verified&&sameSession())showAddEditVideoDialog(null);});genres.setOnClickListener(v->{if(verified&&sameSession())showAdminManageGenresDialog(new TextView(this),new ArrayList<>());});}
        retry.setEnabled(false);status.setText("Đang tải danh sách…");String collection=tab;
        database.collection(collection).get(Source.SERVER).addOnSuccessListener(snapshot->{if(!sameSession()||token!=generation)return;cache.addAll(snapshot.getDocuments());loading=false;retry.setEnabled(true);render();}).addOnFailureListener(e->{if(!sameSession()||token!=generation)return;loading=false;search.setEnabled(false);retry.setEnabled(true);status.setText("Không tải được dữ liệu. Kiểm tra kết nối/Rules rồi bấm Làm mới.");});
    }

    private void loadAccounts(String page, int token) {
        loading = true;
        retry.setEnabled(false);
        status.setText("Đang tải tài khoản…");
        AdminAccounts.request(this, accountPayload("list", null, "pageToken", page)).addOnCompleteListener(task -> {
            if (!sameSession() || token != generation || !"users".equals(tab)) return;
            loading = false;
            retry.setEnabled(true);
            if (!task.isSuccessful()) {
                status.setText(task.getException().getMessage());
                return;
            }
            JSONObject response = task.getResult();
            JSONArray list = response.optJSONArray("accounts");
            if (list != null) for (int i = 0; i < list.length(); i++) {
                JSONObject account = list.optJSONObject(i);
                if (account != null) accounts.add(account);
            }
            nextAccountsPage = response.optString("nextPage");
            render();
        });
    }
    private MaterialCardView card(LinearLayout content,int tint){MaterialCardView card=new MaterialCardView(this);card.setRadius(dp(16));card.setCardElevation(0);card.setCardBackgroundColor(tint);card.setStrokeWidth(dp(1));card.setStrokeColor(0xff414453);card.addView(content);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);rows.addView(card,p);return card;}
    private void render(){
        if (!canView("videos") && !canView("users")) return;
        rows.removeAllViews();
        String query = search.getText().toString();
        int count = 0;
        if ("users".equals(tab)) {
            for (JSONObject account : accounts) {
                if (!CatalogSearch.matches(query, account.optString("email"), account.optString("displayName"), account.optString("uid"))) continue;
                userCard(account);
                count++;
            }
            if (!nextAccountsPage.isEmpty()) {
                MaterialButton more = button("Tải thêm tài khoản", 0xff303744);
                rows.addView(more);
                more.setOnClickListener(v -> {
                    if (!canManageAccounts() || loading) return;
                    more.setEnabled(false);
                    loadAccounts(nextAccountsPage, generation);
                });
            }
            status.setText(count + " / " + accounts.size() + " tài khoản đã tải");
        } else {
            for (DocumentSnapshot doc : cache) {
                Video movie = doc.toObject(Video.class);
                if (movie == null || !CatalogSearch.matches(query, movie.getTitle(), movie.getDescription(), movie.getGenresString())) continue;
                movie.setId(doc.getId());
                videoCard(movie);
                count++;
            }
            status.setText(count + " / " + cache.size() + " video");
        }
        if (count == 0) {
            TextView empty = text(query.trim().isEmpty() ? "Chưa có dữ liệu." : "Không có kết quả. Thử từ khóa khác.", 15, 0xffb8bbc9);
            empty.setPadding(dp(8), dp(28), dp(8), 0);
            rows.addView(empty);
        }
    }
    private void videoCard(Video movie){
        LinearLayout content=column();content.setPadding(dp(14),dp(14),dp(14),dp(10));LinearLayout overview=new LinearLayout(this);content.addView(overview);ImageView poster=new ImageView(this);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);overview.addView(poster,new LinearLayout.LayoutParams(dp(62),dp(88)));com.bumptech.glide.Glide.with(this).load(movie.getThumbnailUrl()).placeholder(R.drawable.bg_gradient_top_down).into(poster);LinearLayout info=column();info.setPadding(dp(12),0,0,0);overview.addView(info,new LinearLayout.LayoutParams(0,-2,1));TextView title=text(movie.getTitle(),17,-1);title.setMaxLines(2);info.addView(title);info.addView(text(movie.getEpisodes().size()+" tập · "+movie.getGenresString(),12,0xffb3bbcd));info.addView(text((movie.isPremium()?"PREMIUM":"MIỄN PHÍ")+(movie.isPopular()?" · Nổi bật":""),11,movie.isPremium()?0xffffc476:0xff57d4bb));LinearLayout actions=new LinearLayout(this);content.addView(actions);MaterialButton edit=button("Chỉnh sửa",0xff394566),delete=button("Xóa",0xff6a2936);actions.addView(edit,new LinearLayout.LayoutParams(0,-2,1));actions.addView(delete,new LinearLayout.LayoutParams(0,-2,1));edit.setOnClickListener(v->{if(verified&&sameSession())showAddEditVideoDialog(movie);});delete.setOnClickListener(v->{if(verified&&sameSession())confirmDeleteVideo(movie);});card(content,0xff1d2231);
    }
    private boolean canManageAccounts() {
        return verified && sameSession() && !loading && !accountBusy && "users".equals(tab);
    }

    private void userCard(JSONObject account) {
        LinearLayout content = column();
        content.setPadding(dp(16), dp(14), dp(16), dp(12));
        String email = account.optString("email");
        content.addView(text(email.isEmpty() ? "Chưa có email" : email, 16, -1));
        String name = account.optString("displayName");
        if (!name.isEmpty()) content.addView(text(name, 14, 0xffd3e3de));
        boolean disabled = account.optBoolean("disabled");
        String role = "admin".equals(account.optString("role")) ? "Quản trị viên" : "Thành viên";
        content.addView(text(role + " · " + (disabled ? "Đã khóa" : "Đang hoạt động"),
                12, disabled ? 0xffffb6bd : 0xff83e3c4));
        TextView uid = text("UID · " + account.optString("uid"), 12, 0xffb2c7be);
        uid.setTextIsSelectable(true);
        content.addView(uid);
        MaterialButton manage = button("Quản lý tài khoản", 0xff255349);
        manage.setMinHeight(dp(48));
        content.addView(manage);
        manage.setOnClickListener(v -> { if (canManageAccounts()) manageUser(account); });
        card(content, 0xff182a28);
    }

    private void manageUser(JSONObject account) {
        String uid = account.optString("uid");
        String email = account.optString("email");
        boolean admin = "admin".equals(account.optString("role"));
        boolean locked = account.optBoolean("disabled");
        Map<String, Runnable> actions = new LinkedHashMap<>();
        if (!uid.equals(verifiedUid)) {
            actions.put("Sửa tên và email", () -> accountForm(account));
            if (admin || !locked) {
                actions.put(admin ? "Chuyển thành thành viên" : "Cấp quyền admin", () -> confirmAccountChange(
                        "Đổi quyền tài khoản?", email, accountPayload("role", uid, "role", admin ? "user" : "admin")));
            }
            if (!admin || locked) {
                actions.put(locked ? "Mở khóa tài khoản" : "Khóa tài khoản", () -> confirmAccountChange(
                        locked ? "Mở khóa tài khoản?" : "Khóa tài khoản?",
                        locked ? email : email + "\nPhiên đăng nhập hiện tại sẽ bị kết thúc.",
                        accountPayload(locked ? "unlock" : "lock", uid)));
            }
            if (!admin) {
                actions.put("Xóa tài khoản", () -> confirmAccountChange("Xóa tài khoản?",
                        email + "\nTài khoản này sẽ bị xóa khỏi Firebase Authentication.", accountPayload("delete", uid)));
            }
        }
        if (!email.isEmpty()) actions.put("Gửi email đặt lại mật khẩu", () -> sendReset(email));
        actions.put("Sao chép UID", () -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("UID", uid));
            Toast.makeText(this, "Đã sao chép UID", Toast.LENGTH_SHORT).show();
        });
        String[] options = actions.keySet().toArray(new String[0]);
        CinemaDialogs.menu(this, email.isEmpty() ? "Tài khoản" : email, options, index -> {
            if (canManageAccounts()) actions.get(options[index]).run();
        });
    }

    private void accountForm(JSONObject account) {
        boolean creating = account == null;
        LinearLayout form = column();
        form.setPadding(dp(20), 0, dp(20), dp(10));
        var email = CinemaDialogs.input(form, "Địa chỉ email", creating ? "" : account.optString("email"));
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        var name = CinemaDialogs.input(form, "Tên hiển thị", creating ? "" : account.optString("displayName"));
        EditText password = creating ? AuthScreen.field(form, "Mật khẩu tạm · ít nhất 8 ký tự", true) : null;
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(creating ? "Tạo tài khoản" : "Sửa tài khoản")
                .setView(scroll).setNegativeButton("Hủy", null).setPositiveButton(creating ? "Tạo" : "Lưu", null).create();
        dialog.show();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.getButton(-1).setOnClickListener(v -> {
            if (!canManageAccounts()) return;
            String address = email.getText().toString().trim();
            String displayName = name.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                email.setError("Nhập email hợp lệ");
                return;
            }
            if (displayName.length() > 80) { name.setError("Tối đa 80 ký tự"); return; }
            JSONObject payload;
            if (creating) {
                String temporary = password.getText().toString();
                if (temporary.length() < 8 || temporary.length() > 128) {
                    password.setError("Mật khẩu phải có 8–128 ký tự");
                    return;
                }
                payload = accountPayload("create", null, "email", address, "displayName", displayName, "password", temporary);
            } else {
                payload = accountPayload("edit", account.optString("uid"), "email", address, "displayName", displayName);
            }
            dialog.getButton(-1).setEnabled(false);
            runAccountChange(payload, dialog::dismiss, () -> dialog.getButton(-1).setEnabled(true));
        });
    }

    private void confirmAccountChange(String title, String detail, JSONObject payload) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail).setNegativeButton("Hủy", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> {
                    if (canManageAccounts()) runAccountChange(payload, () -> {}, () -> {});
                }).show();
    }

    private void runAccountChange(JSONObject payload, Runnable success, Runnable retryForm) {
        accountBusy = true;
        status.setText("Đang cập nhật tài khoản…");
        AdminAccounts.request(this, payload).addOnCompleteListener(task -> {
            accountBusy = false;
            if (!sameSession()) return;
            if (task.isSuccessful()) {
                Toast.makeText(this, "Đã cập nhật tài khoản.", Toast.LENGTH_SHORT).show();
                success.run();
                if ("users".equals(tab)) load();
            } else {
                String message = task.getException().getMessage();
                if ("users".equals(tab)) status.setText(message);
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                retryForm.run();
            }
        });
    }

    private void sendReset(String email) {
        new MaterialAlertDialogBuilder(this).setTitle("Gửi liên kết đặt lại mật khẩu?")
                .setMessage(email).setNegativeButton("Hủy", null).setPositiveButton("Gửi", (dialog, which) -> {
                    if (!canManageAccounts()) return;
                    FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(task -> {
                        if (sameSession()) Toast.makeText(this, task.isSuccessful() ? "Đã gửi liên kết đặt lại."
                                : "Chưa gửi được liên kết. Hãy thử lại.", Toast.LENGTH_LONG).show();
                    });
                }).show();
    }

    private JSONObject accountPayload(String action, String uid, String... fields) {
        Map<String, Object> values = new HashMap<>();
        values.put("action", action);
        if (uid != null) values.put("uid", uid);
        for (int i = 0; i < fields.length; i += 2) values.put(fields[i], fields[i + 1]);
        return new JSONObject(values);
    }
}
