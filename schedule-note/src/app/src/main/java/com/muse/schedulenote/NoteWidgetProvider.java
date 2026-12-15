package com.muse.schedulenote;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

public class NoteWidgetProvider extends AppWidgetProvider {
    private static final int[] ROWS = {R.id.widget_row1,R.id.widget_row2,R.id.widget_row3,R.id.widget_row4,R.id.widget_row5,R.id.widget_row6,R.id.widget_row7,R.id.widget_row8};
    private static final int[] CHECKS = {R.id.widget_check1,R.id.widget_check2,R.id.widget_check3,R.id.widget_check4,R.id.widget_check5,R.id.widget_check6,R.id.widget_check7,R.id.widget_check8};
    private static final int[] ITEMS = {R.id.widget_item1,R.id.widget_item2,R.id.widget_item3,R.id.widget_item4,R.id.widget_item5,R.id.widget_item6,R.id.widget_item7,R.id.widget_item8};
    private static final int[] DUES = {R.id.widget_due1,R.id.widget_due2,R.id.widget_due3,R.id.widget_due4,R.id.widget_due5,R.id.widget_due6,R.id.widget_due7,R.id.widget_due8};
    private static final int MAX_ROWS = 8;
    public static final String ACTION_TOGGLE = "com.muse.schedulenote.TOGGLE";

    @Override public void onReceive(Context ctx, Intent intent) {
        if (intent != null && ACTION_TOGGLE.equals(intent.getAction())) {
            String itemId = intent.getStringExtra("item_id");
            JSONArray items = NoteStore.loadItems(ctx);
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.optJSONObject(i);
                if (o == null || !o.optString("id", "").equals(itemId)) continue;
                boolean checked = !o.optBoolean("done", false);
                try { o.put("done", checked); } catch (Exception ignored) {}
                NoteStore.saveItems(ctx, items);
                long now = System.currentTimeMillis();
                String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.KOREA)
                        .format(new java.util.Date(now));
                String body = "작성시각: " + stamp + " ("+java.util.TimeZone.getDefault().getID()+")\n종류: done\nid: "
                        + o.optString("id", "") + "\n제목: " + o.optString("title", "")
                        + "\ndone: " + checked + "\n";
                NoteStore.writeDownload(ctx, "done-" + now + ".txt", body);
                break;
            }
            return;
        }
        super.onReceive(ctx, intent);
    }

    @Override public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        onUpdate(ctx, mgr, new int[]{id});
    }

    @Override public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        JSONArray items = NoteStore.loadItems(ctx);
        int remaining = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o != null && !o.optBoolean("done", false)) remaining++;
        }

        // day 필드 기준 오늘/내일/이후 구분, 라벨 행 삽입
        java.util.List<Object> display = new java.util.ArrayList<>();
        String[] dayKeys = {"today", "tomorrow", "later"};
        String[] dayLabels = {"☀️ 오늘 " + NoteStore.dateLabel(0),
                "🌅 내일 " + NoteStore.dateLabel(1), "🗓️ 이후"};
        for (int d = 0; d < dayKeys.length; d++) {
            java.util.List<JSONObject> group = new java.util.ArrayList<>();
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.optJSONObject(i);
                if (o == null) continue;
                String day = o.optString("day", "today");
                if (!day.equals("tomorrow") && !day.equals("later")) day = "today";
                if (day.equals(dayKeys[d])) group.add(o);
            }
            if (!group.isEmpty()) {
                display.add(dayLabels[d]);
                display.addAll(group);
            }
        }
        for (int id : ids) {
            Bundle opts = mgr.getAppWidgetOptions(id);
            int widthDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320);
            int heightDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (heightDp <= 0) heightDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160);
            if (widthDp <= 0) widthDp = 320;
            if (heightDp <= 0) heightDp = 160;

            // 항목 수·위젯 크기·사용자 글자 배율(fontScale)에 따라 글자 크기 자동 조정.
            // sp는 fontScale만큼 커지므로, 배율이 큰 폰에서는 기준 크기를 낮춰
            // 실제 표시 크기가 폭·높이를 넘지 않게 한다(접근성 배율은 일부 반영).
            float fontScale = ctx.getResources().getConfiguration().fontScale;
            if (fontScale <= 0) fontScale = 1f;
            fontScale = Math.max(0.85f, Math.min(1.4f, fontScale));
            float baseSp;
            if (widthDp < 220) baseSp = 11f;
            else if (widthDp < 260) baseSp = 12f;
            else if (items.length() <= 3 && widthDp >= 300) baseSp = 13.5f;
            else if (items.length() <= 5) baseSp = 12.5f;
            else baseSp = 12f;
            // 표시 크기 상한 = baseSp*1.15, 하한 = baseSp*0.9
            float effSp = Math.max(baseSp * 0.9f, Math.min(baseSp * 1.15f, baseSp * fontScale));
            float fontSp = effSp / fontScale;
            float dueSp = Math.max(10f, fontSp - 2f);
            float effDueSp = dueSp * fontScale;
            // 좁은 위젯에서는 마감 배지를 줄이거나 숨겨 제목 자리를 지킨다
            boolean hideDue = widthDp < 200;
            boolean shortDue = widthDp < 260;
            // 낮은 위젯에서는 하단 메모 바를 숨겨 항목 줄을 확보한다
            boolean hideQuickBar = heightDp < 170;
            int chromeDp = hideQuickBar ? 42 : 78;
            int rowH = Math.round(effSp * 1.32f) + 2;
            int fitRows = Math.max(1, (heightDp - chromeDp) / rowH);
            int showRows = Math.min(MAX_ROWS, fitRows);
            boolean overflow = display.size() > showRows;
            int itemRows = overflow ? showRows - 1 : Math.min(display.size(), showRows);

            int visibleRows = Math.max(1, itemRows + (overflow ? 1 : 0));
            int extraPerRow = 0;
            if (!overflow) {
                int spare = heightDp - chromeDp - visibleRows * rowH;
                if (spare > 0) extraPerRow = Math.min(16, spare / visibleRows);
            }
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_layout);
            String[] rowItemIds = new String[MAX_ROWS];
            rv.setTextViewText(R.id.widget_count,
                    items.length() == 0 ? "" : "남은 일 " + remaining + "개");

            for (int r = 0; r < MAX_ROWS; r++) {
                if (r < itemRows) {
                    Object entry = display.get(r);
                    if (entry instanceof String) {
                        rv.setViewVisibility(ROWS[r], View.VISIBLE);
                        if (Build.VERSION.SDK_INT >= 31) {
                            rv.setViewLayoutWidth(CHECKS[r], 0f, TypedValue.COMPLEX_UNIT_DIP);
                            rv.setViewLayoutHeight(ROWS[r], rowH + extraPerRow, TypedValue.COMPLEX_UNIT_DIP);
                        }
                        rv.setTextViewText(CHECKS[r], "");
                        rv.setTextViewText(ITEMS[r], (String) entry);
                        rv.setTextViewTextSize(ITEMS[r], TypedValue.COMPLEX_UNIT_SP, fontSp - 1);
                        rv.setTextColor(ITEMS[r], Color.parseColor("#2563EB"));
                        rv.setTextViewText(DUES[r], "");
                        continue;
                    }
                    JSONObject o = (JSONObject) entry;
                    rowItemIds[r] = o.optString("id", "");
                    boolean done = o.optBoolean("done", false);
                    String due = hideDue ? "" : NoteStore.dueShort(o);
                    if (shortDue && due.length() > 9) due = due.substring(0, 9);
                    if (!hideDue && o.optBoolean("delegable", false) && !done)
                        due = due.isEmpty() ? "🐾" : due + " 🐾";
                    // 한 줄에 들어갈 제목 글자수 계산:
                    // 위젯너비 - 좌우여백32 - 체크박스24 - 마감배지폭 - 간격8
                    float dueWidth = due.isEmpty() ? 0 : NoteStore.textWidthDp(due, effDueSp) + 8;
                    float budget = widthDp - 26 - 24 - dueWidth;
                    String title = NoteStore.fitText(NoteStore.shortTitle(o), budget, effSp);
                    rv.setViewVisibility(ROWS[r], View.VISIBLE);
                    if (Build.VERSION.SDK_INT >= 31) {
                        rv.setViewLayoutWidth(CHECKS[r], 24f, TypedValue.COMPLEX_UNIT_DIP);
                        rv.setViewLayoutHeight(ROWS[r], rowH + extraPerRow, TypedValue.COMPLEX_UNIT_DIP);
                    }
                    rv.setTextViewText(CHECKS[r], done ? "☑" : "☐");
                    rv.setTextViewTextSize(CHECKS[r], TypedValue.COMPLEX_UNIT_SP, fontSp + 1);
                    rv.setTextColor(CHECKS[r], Color.parseColor(done ? "#A8B8CC" : "#2563EB"));
                    if (done) {
                        SpannableString ss = new SpannableString(title);
                        ss.setSpan(new StrikethroughSpan(), 0, ss.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        rv.setTextViewText(ITEMS[r], ss);
                    } else {
                        rv.setTextViewText(ITEMS[r], title);
                    }
                    rv.setTextViewTextSize(ITEMS[r], TypedValue.COMPLEX_UNIT_SP, fontSp);
                    rv.setTextColor(ITEMS[r], Color.parseColor(done ? "#A8B8CC" : "#17233B"));
                    rv.setTextViewText(DUES[r], due);
                    rv.setTextViewTextSize(DUES[r], TypedValue.COMPLEX_UNIT_SP, dueSp);
                    rv.setTextColor(DUES[r], Color.parseColor(done ? "#B9C9DE" : "#2563EB"));
                } else if (overflow && r == itemRows) {
                    rv.setViewVisibility(ROWS[r], View.VISIBLE);
                    if (Build.VERSION.SDK_INT >= 31)
                        rv.setViewLayoutWidth(CHECKS[r], 0f, TypedValue.COMPLEX_UNIT_DIP);
                    rv.setTextViewText(CHECKS[r], "");
                    rv.setTextViewText(ITEMS[r], "… 외 " + (display.size() - itemRows) + "개");
                    rv.setTextViewTextSize(ITEMS[r], TypedValue.COMPLEX_UNIT_SP, fontSp);
                    rv.setTextColor(ITEMS[r], Color.parseColor("#7C93B8"));
                    rv.setTextViewText(DUES[r], "탭해서 전체 보기");
                    rv.setTextViewTextSize(DUES[r], TypedValue.COMPLEX_UNIT_SP, dueSp);
                    rv.setTextColor(DUES[r], Color.parseColor("#7C93B8"));
                } else if (items.length() == 0 && r == 0) {
                    rv.setViewVisibility(ROWS[r], View.VISIBLE);
                    rv.setTextViewText(CHECKS[r], "☐");
                    rv.setTextViewText(ITEMS[r], "탭해서 일정 적기");
                    rv.setTextViewTextSize(ITEMS[r], TypedValue.COMPLEX_UNIT_SP, fontSp);
                    rv.setTextColor(ITEMS[r], Color.parseColor("#7C93B8"));
                    rv.setTextViewText(DUES[r], "");
                } else {
                    rv.setViewVisibility(ROWS[r], View.GONE);
                }
            }
            // 하단 바는 홈 화면에서 바로 보이는 메모 자리다.
            rv.setViewVisibility(R.id.widget_quick_bar, hideQuickBar ? View.GONE : View.VISIBLE);
            rv.setTextViewText(R.id.widget_status, "✎ 일정을 자유롭게 메모하세요");
            // 위젯을 누르면 바로 쓰기(메인 철학): 어디를 눌러도 입력창 포커스+키보드 즉시 표시.
            // 단, 체크박스(☐/☑)만 완료 토글.
            Intent qi = new Intent(ctx, MainActivity.class);
            qi.putExtra("quick_capture", true);
            qi.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent qpi = PendingIntent.getActivity(ctx, 1, qi,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            rv.setOnClickPendingIntent(R.id.widget_root, qpi);
            rv.setOnClickPendingIntent(R.id.widget_quick_bar, qpi);
            for (int r = 0; r < MAX_ROWS; r++) {
                rv.setOnClickPendingIntent(ROWS[r], qpi);
                if (rowItemIds[r] != null && !rowItemIds[r].isEmpty()) {
                    Intent ti = new Intent(ctx, NoteWidgetProvider.class);
                    ti.setAction(ACTION_TOGGLE);
                    ti.putExtra("item_id", rowItemIds[r]);
                    PendingIntent tpi = PendingIntent.getBroadcast(ctx, 100 + r, ti,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    rv.setOnClickPendingIntent(CHECKS[r], tpi);
                }
            }
            mgr.updateAppWidget(id, rv);
        }
    }
}
