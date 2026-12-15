package com.muse.schedulenote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;

import org.json.JSONArray;

import java.nio.charset.StandardCharsets;

public class SyncReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        String b64 = intent.getStringExtra("items_b64");
        if (b64 == null) return;
        try {
            String json = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
            JSONArray items = new JSONArray(json);
            NoteStore.saveItems(ctx, items);
            NoteStore.prefs(ctx).edit()
                .putString("widget_status", "체크리스트 " + items.length() + "개 · 탭해서 보기/적기")
                .apply();
            NoteStore.updateWidgets(ctx);
        } catch (Exception ignored) { }
    }
}
