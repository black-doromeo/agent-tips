package com.muse.schedulenote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class SyncReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        String b64 = intent.getStringExtra("items_b64");
        if (b64 == null) return;
        try {
            String json = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
            JSONArray items = new JSONArray(json);
            NoteStore.saveItems(ctx, items);
            SharedPreferences prefs = NoteStore.prefs(ctx);
            SharedPreferences.Editor ed = prefs.edit()
                .putString("widget_status", "체크리스트 " + items.length() + "개 · 탭해서 보기/적기");
            // 처리 완료 신호: processed extra에 처리한 entry 타임스탬프(쉼표 구분)를 실어 보내면
            // 앱의 '처리 중' 표식이 사라지고 '정리 완료' 배너가 뜬다.
            String processed = intent.getStringExtra("processed");
            if (processed != null && !processed.trim().isEmpty()) {
                Set<Long> doneTs = new HashSet<>();
                for (String part : processed.split(",")) {
                    try { doneTs.add(Long.parseLong(part.trim())); } catch (Exception ignored) {}
                }
                JSONArray pending;
                try { pending = new JSONArray(prefs.getString("pending_json", "[]")); }
                catch (Exception e) { pending = new JSONArray(); }
                JSONArray kept = new JSONArray();
                boolean cleared = false;
                for (int i = 0; i < pending.length(); i++) {
                    JSONObject o = pending.optJSONObject(i);
                    if (o != null && doneTs.contains(o.optLong("ts", -1))) { cleared = true; continue; }
                    if (o != null) kept.put(o);
                }
                ed.putString("pending_json", kept.toString());
                if (cleared) {
                    ed.putLong("done_banner_ts", System.currentTimeMillis());
                    ed.putString("done_banner_msg", "정리 완료");
                }
            }
            ed.apply();
            NoteStore.updateWidgets(ctx);
        } catch (Exception ignored) { }
    }
}
