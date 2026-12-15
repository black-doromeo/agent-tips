package com.muse.schedulenote;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText input;
    private TextView recentView;
    private TextView summaryView;
    private LinearLayout listBox;
    private SharedPreferences prefs;
    private boolean quickMode = false;

    private static final int INK = 0xFF1A1A2E;
    private static final int SUB = 0xFF666688;
    private static final int FAINT = 0xFF9999B8;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = NoteStore.prefs(this);

        // 전체 구조: 상단 스크롤(정리된 체크리스트) + 하단 고정 입력 바
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(Color.parseColor("#FFFDF5"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(16));

        TextView title = text("📝 툭!", 26, INK, true);
        root.addView(title);
        TextView sub = text("아래 입력창에 막 적어주세요. AI 비서가 읽고 캘린더·체크리스트에 정리할게요.", 14, SUB, false);
        sub.setPadding(0, dp(6), 0, dp(10));
        root.addView(sub);

        // 체크리스트 섹션 (상단)
        TextView listTitle = sectionHeader("✅ 체크리스트");
        listTitle.setPadding(0, dp(8), 0, dp(2));
        root.addView(listTitle);
        summaryView = text("", 14, SUB, false);
        summaryView.setPadding(0, 0, 0, dp(10));
        root.addView(summaryView);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        TextView recentTitle = sectionHeader("🕘 최근 맡긴 내용");
        recentTitle.setPadding(0, dp(26), 0, dp(8));
        root.addView(recentTitle);
        recentView = text("", 14, 0xFF444466, false);
        recentView.setLineSpacing(0, 1.35f);
        root.addView(recentView);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        screen.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 하단 고정 입력 바: 엄지 위치, 키보드가 올라오면 adjustResize로 키보드 바로 위에 붙음
        LinearLayout inputBar = new LinearLayout(this);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.BOTTOM);
        inputBar.setPadding(dp(12), dp(10), dp(12), dp(12));
        inputBar.setBackgroundColor(Color.WHITE);
        input = new EditText(this);
        input.setHint("일정을 자유롭게 메모하세요");
        input.setTextSize(17);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setMinLines(1);
        input.setMaxLines(4);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#FFF8E1"));
        inputBg.setCornerRadius(dp(14));
        inputBg.setStroke(dp(1), Color.parseColor("#EFE6CC"));
        input.setBackground(inputBg);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        String draft = prefs.getString("draft", "");
        if (!draft.isEmpty()) input.setText(draft);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable s) { prefs.edit().putString("draft", s.toString()).apply(); }
        });
        inputBar.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        Button save = new Button(this);
        save.setText("맡기기"); save.setTextSize(17);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(96), dp(56));
        slp.leftMargin = dp(10); save.setLayoutParams(slp);
        save.setOnClickListener(v -> saveEntry());
        inputBar.addView(save);
        screen.addView(inputBar, new LinearLayout.LayoutParams(-1, -2));

        setContentView(screen);
        refreshRecent(); refreshList();
        handleQuickIntent(getIntent());
        // 일반 진입(체크리스트 보기)에서는 키보드를 자동 표시하지 않는다.
        // 위젯 탭 진입(quick_capture)에서는 바로 적을 수 있게
        // 입력창 포커스 + 키보드를 즉시 띄운다.
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleQuickIntent(intent);
    }

    private void handleQuickIntent(Intent intent) {
        quickMode = intent != null && intent.getBooleanExtra("quick_capture", false);
        if (!quickMode || input == null) return;
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();
        input.setSelection(input.getText().length());
        input.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        }, 120);
    }
    @Override protected void onResume() { super.onResume(); if (listBox != null) { refreshList(); refreshRecent(); } }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private String stamp(long t) { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA).format(new Date(t)); }
    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private TextView sectionHeader(String s) {
        TextView t = text(s, 19, INK, true);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE); bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#EFE6CC"));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10); c.setLayoutParams(lp);
        return c;
    }

    private void refreshRecent() {
        String r = prefs.getString("recent", "");
        recentView.setText(r.isEmpty() ? "아직 맡긴 내용이 없어요." : NoteStore.formatDates(r));
    }

    /** 섹션 분류: 0 오늘, 1 내일, 2 이후, 3 시간 미정, 4 확인 필요, 5 완료 */
    private int sectionOf(JSONObject o) {
        if (o.optBoolean("done", false)) return 5;
        String due = o.optString("due", "");
        String badge = o.optString("badge", "");
        if (badge.contains("확인 필요") || due.contains("미확인")) return 4;
        String day = o.optString("day", "");
        if (day.equals("tomorrow")) return 1;
        if (day.equals("today")) return 0;
        if (day.equals("later")) return 2;
        if (due.contains("미정") || due.isEmpty()) return 3;
        return 0;
    }

    private void refreshList() {
        listBox.removeAllViews();
        JSONArray items = NoteStore.loadItems(this);
        if (items.length() == 0) {
            summaryView.setText("");
            listBox.addView(text("아직 체크리스트가 없어요. 아래 입력창에 막 적어 맡기면 정리해서 보여드릴게요.", 14, FAINT, false));
            return;
        }
        String[] names = {"☀️ 오늘 " + NoteStore.dateLabel(0), "🌅 내일 " + NoteStore.dateLabel(1), "🗓️ 이후", "🕐 시간 미정", "❓ 확인 필요", "✔ 완료"};
        List<List<Integer>> groups = new ArrayList<>();
        for (int g = 0; g < 6; g++) groups.add(new ArrayList<>());
        int remaining = 0, todayCount = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i); if (o == null) continue;
            int g = sectionOf(o);
            groups.get(g).add(i);
            if (g != 5) remaining++;
            if (g == 0) todayCount++;
        }
        summaryView.setText("남은 일 " + remaining + "개 · 오늘 " + NoteStore.dateLabel(0) + " " + todayCount + "개"
                + (groups.get(5).isEmpty() ? "" : " · 완료 " + groups.get(5).size() + "개"));
        for (int g = 0; g < 6; g++) {
            if (groups.get(g).isEmpty()) continue;
            TextView h = text(names[g] + "  " + groups.get(g).size() + "개", 15, SUB, true);
            h.setPadding(0, dp(g == 0 ? 2 : 14), 0, dp(8));
            listBox.addView(h);
            for (int idx : groups.get(g)) listBox.addView(itemCard(items.optJSONObject(idx), idx));
        }
    }

    private LinearLayout itemCard(JSONObject o, final int idx) {
        boolean done = o.optBoolean("done", false);
        LinearLayout row = card();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox cb = new CheckBox(this);
        cb.setChecked(done);
        cb.setMinWidth(dp(48)); cb.setMinHeight(dp(48));
        cb.setOnCheckedChangeListener((v, checked) -> toggleDone(idx, checked));
        top.addView(cb);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = text(NoteStore.formatDates(o.optString("title", "")), 17, done ? 0xFFAAAAAA : 0xFF222244, true);
        tv.setLineSpacing(0, 1.25f);
        if (done) tv.setPaintFlags(tv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(tv);
        StringBuilder meta = new StringBuilder();
        String due = o.optString("due", "");
        if (!due.isEmpty()) meta.append("⏰ ").append(NoteStore.dueFull(due));
        String badge = o.optString("badge", "");
        if (!badge.isEmpty()) { if (meta.length() > 0) meta.append("   "); meta.append("🏷 ").append(NoteStore.formatDates(badge)); }
        String status = o.optString("status", "");
        if (!status.isEmpty()) { if (meta.length() > 0) meta.append("   "); meta.append("상태: ").append(NoteStore.formatDates(status)); }
        if (meta.length() > 0) {
            TextView mv = text(meta.toString(), 13.5f, done ? 0xFFBBBBBB : SUB, false);
            mv.setPadding(0, dp(4), 0, 0);
            texts.addView(mv);
        }
        top.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(top);
        if (o.optBoolean("delegable", false) && !done) {
            Button btn = new Button(this);
            boolean asked = "맡김".equals(o.optString("status", ""));
            btn.setText(asked ? "맡김 ✓ 비서가 처리 중" : "🐾 비서에게 맡기기");
            btn.setTextSize(15);
            btn.setEnabled(!asked);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(48));
            blp.topMargin = dp(10); blp.leftMargin = dp(48);
            btn.setLayoutParams(blp);
            btn.setOnClickListener(v -> requestItem(idx));
            row.addView(btn);
        }
        return row;
    }

    private void toggleDone(int idx, boolean checked) {
        JSONArray items = NoteStore.loadItems(this);
        JSONObject o = items.optJSONObject(idx); if (o == null) return;
        try { o.put("done", checked); } catch (Exception ignored) {}
        NoteStore.saveItems(this, items);
        long now = System.currentTimeMillis();
        String body = "작성시각: " + stamp(now) + " ("+java.util.TimeZone.getDefault().getID()+")\n종류: done\nid: " + o.optString("id", "")
            + "\n제목: " + o.optString("title", "") + "\ndone: " + checked + "\n";
        NoteStore.writeDownload(this, "done-" + now + ".txt", body);
        refreshList();
    }
    private void requestItem(int idx) {
        JSONArray items = NoteStore.loadItems(this);
        JSONObject o = items.optJSONObject(idx); if (o == null) return;
        long now = System.currentTimeMillis();
        String body = "작성시각: " + stamp(now) + " ("+java.util.TimeZone.getDefault().getID()+")\n종류: request\nid: " + o.optString("id", "")
            + "\n제목: " + o.optString("title", "") + "\n마감: " + o.optString("due", "")
            + "\n배지: " + o.optString("badge", "") + "\n요청: 이 일을 비서가 대신 해주세요.\n";
        if (!NoteStore.writeDownload(this, "request-" + now + ".txt", body)) {
            Toast.makeText(this, "요청 저장 실패", Toast.LENGTH_LONG).show(); return;
        }
        try { o.put("status", "맡김"); } catch (Exception ignored) {}
        NoteStore.saveItems(this, items);
        Toast.makeText(this, "맡겼어요! 비서가 처리하고 알려드릴게요.", Toast.LENGTH_LONG).show();
        refreshList();
    }
    private void saveEntry() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) { Toast.makeText(this, "내용을 적어주세요", Toast.LENGTH_SHORT).show(); return; }
        long now = System.currentTimeMillis();
        String body = "작성시각: " + stamp(now) + " ("+java.util.TimeZone.getDefault().getID()+")\n\n" + text + "\n";
        if (!NoteStore.writeDownload(this, "entry-" + now + ".txt", body)) {
            Toast.makeText(this, "저장 실패", Toast.LENGTH_LONG).show(); return;
        }
        String first = text.split("\n")[0];
        if (first.length() > 40) first = first.substring(0, 40) + "…";
        String line = "· " + NoteStore.dateLabel(0) + " " + stamp(now).substring(11, 16) + "  " + first + "  (처리 대기)";
        String old = prefs.getString("recent", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(line);
        for (int i = 0; i < Math.min(lines.length, 4); i++) sb.append("\n").append(lines[i]);
        prefs.edit().putString("recent", sb.toString()).putString("draft", "")
            .putString("widget_status", stamp(now).substring(5, 16) + " 맡김 · 처리 대기").apply();
        input.setText(""); refreshRecent();
        Toast.makeText(this, "맡겼어요! 비서가 정리해서 체크리스트에 넣을게요.", Toast.LENGTH_LONG).show();
        NoteStore.updateWidgets(this);
        // 빠른 적기로 들어온 경우 맡긴 뒤 바로 홈으로 돌아간다(떠오른 생각만 던지고 끝).
        if (quickMode) finish();
    }
}
