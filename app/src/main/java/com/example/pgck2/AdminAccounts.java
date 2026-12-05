package com.example.pgck2;

import android.content.Context;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONException;
import org.json.JSONObject;

final class AdminAccounts {
    private static final OkHttpClient HTTP = new OkHttpClient.Builder().followRedirects(false)
            .callTimeout(30, TimeUnit.SECONDS).build();

    private AdminAccounts() {}

    static Task<JSONObject> request(Context context, JSONObject payload) {
        TaskCompletionSource<JSONObject> result = new TaskCompletionSource<>();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            result.setException(new IOException("Hãy đăng nhập lại."));
            return result.getTask();
        }
        String url = BackendEndpoint.url(context, "adminAccounts");
        user.getIdToken(false).addOnCompleteListener(task -> {
            if (!task.isSuccessful() || !SessionNavigation.isCurrentUser(user) || task.getResult().getToken() == null) {
                result.setException(new IOException("Chưa xác minh được phiên đăng nhập."));
                return;
            }
            Request request = new Request.Builder().url(url)
                    .header("Authorization", "Bearer " + task.getResult().getToken())
                    .post(RequestBody.create(payload.toString(), MediaType.get("application/json"))).build();
            HTTP.newCall(request).enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException exception) {
                    result.setException(new IOException("Chưa kết nối được máy chủ. Hãy làm mới danh sách trước khi thử lại."));
                }

                @Override public void onResponse(Call call, Response response) {
                    try (Response reply = response) {
                        JSONObject json = new JSONObject(reply.body() == null ? "" : reply.body().string());
                        if (reply.isSuccessful()) result.setResult(json);
                        else result.setException(new IOException(json.optString("message", "Không thực hiện được thao tác.")));
                    } catch (IOException | JSONException error) {
                        result.setException(new IOException(response.code() == 404
                                ? "Máy chủ chưa có tính năng quản lý tài khoản. Hãy cập nhật bản deploy."
                                : "Máy chủ chưa trả về dữ liệu hợp lệ. Hãy thử lại."));
                    }
                }
            });
        });
        return result.getTask();
    }
}
