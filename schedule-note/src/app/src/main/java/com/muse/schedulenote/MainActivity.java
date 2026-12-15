package com.muse.schedulenote;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowInsetsController;
import android.animation.LayoutTransition;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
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
    private LinearLayout recentBox;
    private TextView summaryView;
    private LinearLayout listBox;
    private SharedPreferences prefs;
    private boolean quickMode = false;
    private TextView titleView;
    private TextView subView;
    private ScrollView scrollView;
    private int subFullHeight = -1;
    private int savedScrollY = 0;
    private LinearLayout pendingBox;
    private LinearLayout manageBox;
    private boolean manageMode = false;
    private String lastItemsJson = "";
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            // 처리 완료(SYNC)나 체크리스트 변경이 오면 앱을 다시 열지 않아도 바로 반영
            String cur = prefs.getString("checklist_json", "[]");
            if (!cur.equals(lastItemsJson)) { lastItemsJson = cur; refreshList(); if (manageMode) refreshManage(); }
            refreshPending();
            ticker.postDelayed(this, 1000);
        }
    };

    // 앱 아이콘(흰 배경 + 파란 툭! #2563EB) 테마
    private static final int INK = 0xFF17233B;
    private static final int SUB = 0xFF5B6B84;
    private static final int FAINT = 0xFF94A3B8;
    private static final int ACCENT = 0xFF2563EB;
    private static final int ACCENT_LIGHT = 0xFF60A5FA;
    private static final int BG = 0xFFF7FAFF;
    private static final int CARD_BORDER = 0xFFDBEAFE;
    private static final int INPUT_BG = 0xFFEFF6FF;
    private static final int INPUT_BORDER = 0xFFBFDBFE;
    private static final int WARN = 0xFFD97706;
    private static final int WARN_BG = 0xFFFFFBEB;
    private static final int WARN_BORDER = 0xFFFDE68A;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = NoteStore.prefs(this);

        // 전체 구조: 상단 스크롤(정리된 체크리스트) + 하단 고정 입력 바
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);

        LayoutTransition lt = new LayoutTransition();
        lt.setDuration(220);
        screen.setLayoutTransition(lt);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // 간격 리듬(4dp 배수): 페이지 좌우 14 · 섹션 앞 12 · 헤더 뒤 4 · 행 사이 4 · 그룹 사이 8
        root.setPadding(dp(14), dp(6), dp(14), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setMinimumHeight(dp(32));
        titleView = text("툭!", 16, ACCENT, true);
        titleRow.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1f));
        // 삭제는 실수 방지를 위해 이 버튼으로 여는 별도 정리 탭에서만 가능
        Button manageBtn = new Button(this);
        manageBtn.setText("🗑 정리");
        manageBtn.setTextSize(10.5f);
        manageBtn.setTextColor(SUB);
        GradientDrawable mbBg = new GradientDrawable();
        mbBg.setColor(Color.WHITE); mbBg.setCornerRadius(dp(999));
        mbBg.setStroke(dp(1), CARD_BORDER);
        manageBtn.setBackground(mbBg);
        manageBtn.setPadding(dp(10), 0, dp(10), 0);
        manageBtn.setMinHeight(dp(28));
        manageBtn.setStateListAnimator(null);
        manageBtn.setIncludeFontPadding(false);
        manageBtn.setMinWidth(0);
        manageBtn.setOnClickListener(v -> {
            manageMode = !manageMode;
            manageBtn.setText(manageMode ? "✕ 닫기" : "🗑 정리");
            refreshManage();
        });
        titleRow.addView(manageBtn, new LinearLayout.LayoutParams(-2, dp(28)));
        root.addView(titleRow, new LinearLayout.LayoutParams(-1, dp(32)));
        subView = text("아래 입력창에 막 적어주세요.\nAI 비서가 읽고 캘린더·체크리스트에 정리할게요.", 10.5f, SUB, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(4);
        root.addView(subView, subLp);

        // 처리 중 표식: 입력 직후부터 정리 완료까지 위에 떠서 무반응으로 보이지 않게
        pendingBox = new LinearLayout(this);
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(pendingBox);
        // 정리(삭제) 탭: 별도 버튼을 눌렀을 때만 열린다
        manageBox = new LinearLayout(this);
        manageBox.setOrientation(LinearLayout.VERTICAL);
        manageBox.setVisibility(View.GONE);
        root.addView(manageBox);

        // 체크리스트 섹션 (상단)
        TextView listTitle = sectionHeader("✅ 체크리스트");
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(-1, dp(20));
        ltLp.topMargin = dp(12);
        root.addView(listTitle, ltLp);
        summaryView = text("", 10.5f, SUB, false);
        summaryView.setGravity(Gravity.CENTER_VERTICAL);
        summaryView.setMaxLines(1);
        summaryView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(-1, dp(16));
        sumLp.topMargin = dp(2); sumLp.bottomMargin = dp(4);
        root.addView(summaryView, sumLp);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        TextView recentTitle = sectionHeader("🕘 최근 맡긴 내용");
        LinearLayout.LayoutParams rtLp = new LinearLayout.LayoutParams(-1, dp(20));
        rtLp.topMargin = dp(12); rtLp.bottomMargin = dp(4);
        root.addView(recentTitle, rtLp);
        recentBox = new LinearLayout(this);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(recentBox);

        scrollView = new ScrollView(this);
        scrollView.addView(root);
        screen.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 하단 고정 입력 바: 엄지 위치, 키보드가 올라오면 adjustResize로 키보드 바로 위에 붙음
        LinearLayout inputBar = new LinearLayout(this);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(dp(14), dp(8), dp(14), dp(10));
        inputBar.setBackgroundColor(Color.WHITE);
        input = new EditText(this);
        input.setHint("일정을 자유롭게 메모하세요");
        input.setTextSize(15);
        input.setTextColor(INK);
        input.setHintTextColor(FAINT);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setMinLines(1);
        input.setMaxLines(4);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(INPUT_BG);
        inputBg.setCornerRadius(dp(14));
        inputBg.setStroke(dp(1), INPUT_BORDER);
        input.setBackground(inputBg);
        input.setPadding(dp(12), 0, dp(12), 0);
        input.setIncludeFontPadding(false);
        input.setMinHeight(dp(48));
        String draft = prefs.getString("draft", "");
        if (!draft.isEmpty()) input.setText(draft);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable s) { prefs.edit().putString("draft", s.toString()).apply(); }
        });
        inputBar.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1f));
        Button save = new Button(this);
        save.setText("맡기기"); save.setTextSize(15);
        save.setTextColor(Color.WHITE); save.setTypeface(Typeface.DEFAULT_BOLD);
        save.setIncludeFontPadding(false); save.setMinWidth(0); save.setMinHeight(0);
        save.setPadding(0, 0, 0, 0); save.setStateListAnimator(null);
        GradientDrawable saveBg = new GradientDrawable();
        saveBg.setColor(ACCENT); saveBg.setCornerRadius(dp(14));
        save.setBackground(saveBg);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(84), dp(48));
        slp.leftMargin = dp(8); save.setLayoutParams(slp);
        save.setOnClickListener(v -> saveEntry());
        inputBar.addView(save);
        screen.addView(inputBar, new LinearLayout.LayoutParams(-1, -2));

        // 키보드 인셋 처리: targetSdk 35+ edge-to-edge에서는 adjustResize만으로
        // 입력 바가 키보드에 가려진다. IME 인셋만큼 화면 아래 패딩을 줘서
        // 입력 바가 키보드 바로 위에 붙고, 위 목록 영역이 그만큼 줄어들며
        // 자연스럽게 재배치되게 한다. 키보드 애니메이션 중에도 인셋이
        // 프레임마다 전달돼 함께 움직인다.
        if (Build.VERSION.SDK_INT >= 30) {
            screen.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(0, bars.top, 0, Math.max(ime.bottom, bars.bottom));
                applyImeFraction(ime.bottom);
                return insets;
            });
            // 키보드 애니메이션과 동기화: 인셋이 프레임마다 들어오는 동안
            // 헤더(설명문)를 부드럽게 접고 제목을 살짝 줄여, 키보드가 올라와도
            // 위 체크리스트 내용이 거의 그대로 보이게 한다. 스크롤 위치도 유지.
            screen.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
                    WindowInsetsAnimation.Callback.DISPATCH_MODE_STOP) {
                @Override public void onPrepare(WindowInsetsAnimation animation) {
                    savedScrollY = scrollView != null ? scrollView.getScrollY() : 0;
                    if (subView != null && subFullHeight < 0 && subView.getHeight() > 0)
                        subFullHeight = subView.getHeight();
                }
                @Override public WindowInsets onProgress(WindowInsets insets,
                        java.util.List<WindowInsetsAnimation> running) {
                    int imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                    int barsBottom = insets.getInsets(WindowInsets.Type.systemBars()).bottom;
                    screen.setPadding(0, screen.getPaddingTop(), 0, Math.max(imeBottom, barsBottom));
                    applyImeFraction(imeBottom);
                    if (scrollView != null && scrollView.getScrollY() != savedScrollY)
                        scrollView.scrollTo(0, savedScrollY);
                    return insets;
                }
                @Override public void onEnd(WindowInsetsAnimation animation) {
                    if (scrollView != null) scrollView.scrollTo(0, savedScrollY);
                }
            });
        }
        setContentView(screen);
        if (Build.VERSION.SDK_INT >= 30) {
            // getInsetsController()는 setContentView 전(DecorView 없음)에 부르면 NPE 크래시
            try {
                WindowInsetsController ctl = getWindow().getInsetsController();
                if (ctl != null) ctl.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            } catch (Exception ignored) {}
            getWindow().setStatusBarColor(BG);
        }
        if (Build.VERSION.SDK_INT >= 30) screen.requestApplyInsets();
        lastItemsJson = prefs.getString("checklist_json", "[]");
        refreshRecent(); refreshList(); refreshPending();
        handleQuickIntent(getIntent());
        // 진입 시(위젯 탭 포함) 키보드를 자동으로 띄우지 않는다.
        // 체크리스트가 먼저 보이고, 하단 입력창을 눌렀을 때만 키보드가 올라온다.
    }

    /** 키보드 높이 비율(0~1)에 따라 헤더를 부드럽게 접어 목록 공간을 확보한다. */
    private void applyImeFraction(int imeBottom) {
        float f = Math.max(0f, Math.min(1f, imeBottom / (float) dp(280)));
        if (titleView != null) titleView.setTextSize(16f - 2f * f);
        if (subView != null) {
            if (subFullHeight < 0 && subView.getHeight() > 0) subFullHeight = subView.getHeight();
            subView.setAlpha(1f - f);
            if (subFullHeight > 0) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) subView.getLayoutParams();
                int h = Math.round(subFullHeight * (1f - f));
                if (lp.height != h) { lp.height = h; subView.setLayoutParams(lp); }
            }
            subView.setVisibility(f >= 0.98f ? View.GONE : View.VISIBLE);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleQuickIntent(intent);
    }

    private void handleQuickIntent(Intent intent) {
        // 위젯에서 들어와도 키보드는 자동으로 띄우지 않는다(체크리스트 먼저).
        // 입력 후에도 앱에 머문다(바탕화면으로 나가지 않음).
        quickMode = intent != null && intent.getBooleanExtra("quick_capture", false);
    }
    @Override protected void onResume() {
        super.onResume();
        if (listBox != null) { refreshList(); refreshRecent(); refreshPending(); if (manageMode) refreshManage(); }
        ticker.removeCallbacks(tick); ticker.post(tick);
    }
    @Override protected void onPause() { super.onPause(); ticker.removeCallbacks(tick); }

    // ---------- 처리 중 표식 ----------
    private JSONArray loadPending() {
        try { return new JSONArray(prefs.getString("pending_json", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    private void savePending(JSONArray a) { prefs.edit().putString("pending_json", a.toString()).apply(); }

    private void refreshPending() {
        if (pendingBox == null) return;
        pendingBox.removeAllViews();
        long now = System.currentTimeMillis();
        JSONArray pending = loadPending();
        for (int i = 0; i < pending.length(); i++) {
            JSONObject o = pending.optJSONObject(i); if (o == null) continue;
            long ts = o.optLong("ts", now);
            long sec = Math.max(0, (now - ts) / 1000);
            String elapsed = sec < 60 ? sec + "초" : (sec / 60) + "분 " + (sec % 60) + "초";
            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(INPUT_BG); bg.setCornerRadius(dp(10));
            bg.setStroke(dp(1), INPUT_BORDER);
            banner.setBackground(bg);
            banner.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.topMargin = dp(12); blp.bottomMargin = 0;
            banner.setLayoutParams(blp);
            ProgressBar spinner = new ProgressBar(this);
            spinner.setIndeterminate(true);
            banner.addView(spinner, new LinearLayout.LayoutParams(dp(22), dp(22)));
            String guide = sec > 180
                    ? "조금 오래 걸리고 있어요. 계속 이러면 채팅으로 알려주세요."
                    : "보통 1분 안팎이면 아래 체크리스트에 정리돼요.";
            TextView tv = text("⏳ 처리 중 · " + elapsed + "\n" + o.optString("text", "") + "\n" + guide,
                    12f, ACCENT, true);
            tv.setPadding(dp(8), 0, 0, 0);
            banner.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
            pendingBox.addView(banner);
        }
        // 정리 완료 배너(최근 1분 이내) — 처리 중 표식이 사라지는 것과 함께 완료를 알린다
        long doneTs = prefs.getLong("done_banner_ts", 0);
        String doneMsg = prefs.getString("done_banner_msg", "");
        if (doneTs > 0 && now - doneTs < 60000 && !doneMsg.isEmpty()) {
            TextView dv = text("✅ 정리 완료 — 아래 체크리스트에 반영됐어요.", 12f, 0xFF15803D, true);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setColor(0xFFF0FDF4); dbg.setCornerRadius(dp(10));
            dbg.setStroke(dp(1), 0xFFBBF7D0);
            dv.setBackground(dbg);
            dv.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = dp(12); dlp.bottomMargin = 0;
            dv.setLayoutParams(dlp);
            pendingBox.addView(dv);
        }
        pendingBox.setVisibility(pendingBox.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    // ---------- 정리(삭제) 탭 ----------
    private void refreshManage() {
        if (manageBox == null) return;
        manageBox.setVisibility(manageMode ? View.VISIBLE : View.GONE);
        if (!manageMode) return;
        manageBox.removeAllViews();
        TextView head = text("🗑 정리 탭 — 삭제할 항목을 고르세요. 삭제하면 비서 목록에서도 지워져요.", 12.5f, WARN, true);
        head.setPadding(0, dp(12), 0, dp(4));
        manageBox.addView(head);
        JSONArray items = NoteStore.loadItems(this);
        if (items.length() == 0) manageBox.addView(text("삭제할 체크리스트 항목이 없어요.", 12f, FAINT, false));
        for (int i = 0; i < items.length(); i++) {
            final int idx = i;
            JSONObject o = items.optJSONObject(i); if (o == null) continue;
            LinearLayout row = card();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView tv = text(NoteStore.formatDates(o.optString("title", "")), 13f, INK, false);
            tv.setMaxLines(2);
            row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
            Button del = deleteButton();
            del.setOnClickListener(v -> confirmDeleteItem(idx));
            row.addView(del);
            manageBox.addView(row);
        }
        JSONArray pending = loadPending();
        if (pending.length() > 0) {
            TextView ph = text("처리 중인 입력", 12.5f, ACCENT, true);
            ph.setPadding(0, dp(12), 0, dp(4));
            manageBox.addView(ph);
            for (int i = 0; i < pending.length(); i++) {
                final int pi = i;
                JSONObject o = pending.optJSONObject(i); if (o == null) continue;
                LinearLayout row = card();
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView tv = text("⏳ " + o.optString("text", ""), 13f, INK, false);
                tv.setMaxLines(2);
                row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
                Button del = deleteButton();
                del.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("처리 중인 입력을 지울까요?")
                        .setMessage(o.optString("text", ""))
                        .setNegativeButton("취소", null)
                        .setPositiveButton("삭제", (d, w) -> deletePending(pi))
                        .show());
                row.addView(del);
                manageBox.addView(row);
            }
        }
    }
    private Button deleteButton() {
        Button del = new Button(this);
        del.setText("삭제");
        del.setTextSize(12.5f);
        del.setTextColor(Color.WHITE);
        del.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFDC2626); bg.setCornerRadius(dp(8));
        del.setBackground(bg);
        del.setIncludeFontPadding(false); del.setMinWidth(0); del.setMinHeight(0);
        del.setPadding(0, 0, 0, 0); del.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(38));
        lp.leftMargin = dp(8);
        del.setLayoutParams(lp);
        return del;
    }
    private void confirmDeleteItem(int idx) {
        JSONArray items = NoteStore.loadItems(this);
        JSONObject o = items.optJSONObject(idx); if (o == null) return;
        new AlertDialog.Builder(this)
                .setTitle("이 항목을 삭제할까요?")
                .setMessage(NoteStore.formatDates(o.optString("title", "")) + "\n비서 목록·체크리스트에서 함께 지워집니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("삭제", (d, w) -> deleteItem(idx))
                .show();
    }
    private void deleteItem(int idx) {
        JSONArray items = NoteStore.loadItems(this);
        JSONObject o = items.optJSONObject(idx); if (o == null) return;
        JSONArray kept = new JSONArray();
        for (int i = 0; i < items.length(); i++) if (i != idx) kept.put(items.optJSONObject(i));
        NoteStore.saveItems(this, kept);
        lastItemsJson = kept.toString();
        long now = System.currentTimeMillis();
        String body = "작성시각: " + stamp(now) + " (" + java.util.TimeZone.getDefault().getID()
                + ")\n종류: delete\nid: " + o.optString("id", "")
                + "\n제목: " + o.optString("title", "") + "\n요청: 이 항목을 목록에서 삭제해주세요.\n";
        NoteStore.writeDownload(this, "delete-" + now + ".txt", body);
        Toast.makeText(this, "삭제했어요.", Toast.LENGTH_SHORT).show();
        refreshList(); refreshManage();
    }
    private void deletePending(int pi) {
        JSONArray pending = loadPending();
        JSONObject o = pending.optJSONObject(pi); if (o == null) return;
        JSONArray kept = new JSONArray();
        for (int i = 0; i < pending.length(); i++) if (i != pi) kept.put(pending.optJSONObject(i));
        savePending(kept);
        long now = System.currentTimeMillis();
        String body = "작성시각: " + stamp(now) + " (" + java.util.TimeZone.getDefault().getID()
                + ")\n종류: delete\nentryTs: " + o.optLong("ts", 0)
                + "\n제목: " + o.optString("text", "") + "\n요청: 이 입력은 취소/삭제해주세요. 아직 처리 전이면 처리하지 마세요.\n";
        NoteStore.writeDownload(this, "delete-" + now + ".txt", body);
        Toast.makeText(this, "삭제했어요.", Toast.LENGTH_SHORT).show();
        refreshPending(); refreshManage();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private String stamp(long t) { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA).format(new Date(t)); }
    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(false);
        // 이모지·글자 종류마다 달라지는 폰트 패딩/줄높이가 간격을 불균일하게
        // 만들지 않도록, 모든 텍스트의 줄높이를 글자 크기의 1.4배로 고정한다.
        if (Build.VERSION.SDK_INT >= 28)
            t.setLineHeight(Math.round(size * 1.4f * getResources().getDisplayMetrics().scaledDensity));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private TextView sectionHeader(String s) {
        TextView t = text(s, 13f, ACCENT, true);
        t.setPadding(0, 0, 0, 0);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMaxLines(1);
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE); bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), CARD_BORDER);
        c.setBackground(bg);
        c.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(4); c.setLayoutParams(lp);
        return c;
    }

    private void refreshRecent() {
        if (recentBox == null) return;
        recentBox.removeAllViews();
        String r = prefs.getString("recent", "");
        String[] lines = r.isEmpty() ? new String[]{"아직 맡긴 내용이 없어요."}
                : NoteStore.formatDates(r).split("\n");
        for (int i = 0; i < lines.length; i++) {
            TextView tv = text(lines[i], 10.5f, 0xFF334155, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) lp.topMargin = dp(4); // 항목 사이만 4dp, 줄바꿈 줄은 고정 줄높이
            recentBox.addView(tv, lp);
        }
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
            listBox.addView(text("아직 체크리스트가 없어요. 아래 입력창에 막 적어 맡기면 정리해서 보여드릴게요.", 12.5f, FAINT, false));
            return;
        }
        // 섹션 헤더 줄·날짜 칩은 없앤다. 구분은 오른쪽 마감 배지와 오늘/확인 강조로.
        List<List<Integer>> groups = new ArrayList<>();
        for (int g = 0; g < 6; g++) groups.add(new ArrayList<>());
        int remaining = 0, todayCount = 0, confirmCount = 0, delegableCount = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i); if (o == null) continue;
            int g = sectionOf(o);
            groups.get(g).add(i);
            if (g != 5) remaining++;
            if (g == 0) todayCount++;
            if (g == 4) confirmCount++;
            if (g != 5 && o.optBoolean("delegable", false)) delegableCount++;
        }
        StringBuilder sum = new StringBuilder("남은 일 " + remaining + "개 · 오늘 " + NoteStore.dateLabel(0) + " " + todayCount + "개");
        if (confirmCount > 0) sum.append(" · ⚠️ 확인 필요 ").append(confirmCount).append("개");
        if (delegableCount > 0) sum.append(" · 🐾 맡길 수 있음 ").append(delegableCount).append("개");
        if (!groups.get(5).isEmpty()) sum.append(" · 완료 ").append(groups.get(5).size()).append("개");
        summaryView.setText(sum.toString());
        // 그룹이 바뀌어도 행 사이 간격은 똑같이 4dp. 예전에는 그룹 첫 행에
        // topMargin 4dp가 더해져 그 간격만 두 배(스크린샷 실측 22px vs 11px)였다.
        for (int g = 0; g < 6; g++) {
            for (int idx : groups.get(g)) listBox.addView(itemCard(items.optJSONObject(idx), idx, g));
        }
    }

    private LinearLayout itemCard(JSONObject o, final int idx, int section) {
        boolean done = o.optBoolean("done", false);
        // 처음엔 한 줄짜리 체크박스 리스트로 전반이 한눈에 보이게.
        // 항목을 누르면 디테일(마감·상태·배지·맡기기)이 펼쳐진다.
        LinearLayout row = card();
        row.setPadding(dp(6), 0, dp(8), 0);
        // 놓치지 않게: 오늘은 파란 테두리, 확인 필요는 주황 테두리+연한 배경으로 강조
        if (!done && (section == 0 || section == 4)) {
            GradientDrawable emph = new GradientDrawable();
            emph.setColor(section == 4 ? WARN_BG : Color.WHITE);
            emph.setCornerRadius(dp(10));
            emph.setStroke(dp(section == 4 ? 2 : 1), section == 4 ? WARN_BORDER : ACCENT_LIGHT);
            row.setBackground(emph);
        }
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox cb = new CheckBox(this);
        cb.setChecked(done);
        cb.setMinWidth(dp(30)); cb.setMinHeight(dp(30));
        cb.setButtonTintList(ColorStateList.valueOf(done ? FAINT : ACCENT));
        cb.setPadding(0, 0, 0, 0);
        cb.setOnCheckedChangeListener((v, checked) -> toggleDone(idx, checked));
        top.addView(cb, new LinearLayout.LayoutParams(dp(30), dp(36)));
        final String fullTitle = NoteStore.formatDates(o.optString("title", ""));
        final String shortTitle = NoteStore.formatDates(NoteStore.shortTitle(o));
        TextView tv = text(shortTitle, 13f, done ? 0xFFAAAAAA : INK, true);
        tv.setMaxLines(1);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setPadding(dp(2), 0, 0, 0);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        if (done) tv.setPaintFlags(tv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        // 제목이 남은 폭만 차지하게 해 오른쪽 마감 배지 자리를 항상 확보
        top.addView(tv, new LinearLayout.LayoutParams(0, dp(36), 1f));
        // 맡길 수 있는 일은 🐾, 하부계획 진행률은 n/m으로 한 줄에서 바로 보이게
        JSONArray stepsArr = o.optJSONArray("steps");
        if (!done && stepsArr != null && stepsArr.length() > 0) {
            int sd = 0;
            for (int i = 0; i < stepsArr.length(); i++) {
                JSONObject so = stepsArr.optJSONObject(i);
                if (so != null && so.optBoolean("done", false)) sd++;
            }
            TextView prog = text(sd + "/" + stepsArr.length(), 9f, FAINT, true);
            prog.setPadding(dp(4), 0, 0, 0); prog.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(prog);
        }
        if (!done && o.optBoolean("delegable", false)) {
            TextView paw = text("🐾", 9.5f, ACCENT, false);
            paw.setPadding(dp(3), 0, 0, 0); paw.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(paw);
        }
        String dueBadge = dueBadgeText(o);
        TextView dueView = null;
        if (!dueBadge.isEmpty()) {
            dueView = text(dueBadge, 9.5f, done ? FAINT : (section == 4 ? WARN : ACCENT), true);
            dueView.setMaxLines(1);
            dueView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(INPUT_BG); pill.setCornerRadius(dp(999));
            pill.setStroke(dp(1), CARD_BORDER);
            dueView.setBackground(pill);
            dueView.setPadding(dp(5), 0, dp(5), 0); dueView.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, dp(18));
            dlp.leftMargin = dp(6);
            top.addView(dueView, dlp);
        }
        TextView chevron = text("▾", 10, ACCENT_LIGHT, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setPadding(dp(2), 0, 0, 0);
        top.addView(chevron, new LinearLayout.LayoutParams(dp(13), dp(36)));
        row.addView(top, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout detail = new LinearLayout(this);
        detail.setOrientation(LinearLayout.VERTICAL);
        detail.setPadding(dp(32), dp(2), 0, dp(8));
        detail.setVisibility(View.GONE);
        // 펼침 시에도 상단 행은 짧은 제목 한 줄 그대로 유지한다(행 높이 고정이라
        // 긴 전체 제목으로 바꾸면 줄바꿈이 넘쳐 체크박스·배지 정렬이 깨진다).
        // 전체 제목은 디테일 첫 줄에 자연스럽게 줄바꿈해 보여준다.
        if (!fullTitle.equals(shortTitle)) {
            TextView ft = text(fullTitle, 12.5f, done ? 0xFFAAAAAA : INK, true);
            LinearLayout.LayoutParams ftp = new LinearLayout.LayoutParams(-1, -2);
            ftp.bottomMargin = dp(4);
            detail.addView(ft, ftp);
        }
        StringBuilder meta = new StringBuilder();
        String due = o.optString("due", "");
        if (!due.isEmpty()) meta.append("⏰ ").append(NoteStore.dueFull(due));
        String badge = o.optString("badge", "");
        if (!badge.isEmpty()) { if (meta.length() > 0) meta.append("\n"); meta.append("🏷 ").append(NoteStore.formatDates(badge)); }
        String status = o.optString("status", "");
        if (!status.isEmpty()) { if (meta.length() > 0) meta.append("\n"); meta.append("상태: ").append(NoteStore.formatDates(status)); }
        if (meta.length() > 0) {
            TextView mv = text(meta.toString(), 11.5f, done ? 0xFFBBBBBB : SUB, false);
            detail.addView(mv);
        }
        if (section == 4 && !done) {
            TextView warn = text("⚠️ 확인이 필요해요. 눌러서 비서에게 맡기거나 채팅으로 알려주세요.", 11.5f, WARN, true);
            warn.setPadding(0, dp(6), 0, 0);
            detail.addView(warn);
        }
        String next = o.optString("next", "");
        if (!next.isEmpty() && !done) {
            TextView nv = text("👉 지금 할 것: " + NoteStore.formatDates(next), 12f, ACCENT, true);
            nv.setPadding(0, dp(6), 0, 0);
            detail.addView(nv);
        }
        // 하부계획: 에이전트가 쪼개준 하위 단계를 체크리스트로. 각 단계 체크 가능.
        if (stepsArr != null && stepsArr.length() > 0) {
            final TextView stepsHead = text("", 11.5f, INK, true);
            stepsHead.setPadding(0, dp(6), 0, dp(2));
            detail.addView(stepsHead);
            final Runnable[] updHead = new Runnable[1];
            updHead[0] = () -> {
                JSONArray cur = NoteStore.loadItems(this).optJSONObject(idx) == null ? stepsArr
                        : NoteStore.loadItems(this).optJSONObject(idx).optJSONArray("steps");
                int sd = 0, tot = cur == null ? 0 : cur.length();
                if (cur != null) for (int i = 0; i < tot; i++) {
                    JSONObject so = cur.optJSONObject(i);
                    if (so != null && so.optBoolean("done", false)) sd++;
                }
                stepsHead.setText("🪜 하부계획 " + sd + "/" + tot);
            };
            updHead[0].run();
            for (int i = 0; i < stepsArr.length(); i++) {
                final int si = i;
                JSONObject so = stepsArr.optJSONObject(i);
                String stitle = so != null ? so.optString("title", so.optString("t", ""))
                        : stepsArr.optString(i, "");
                boolean sdone = so != null && so.optBoolean("done", false);
                LinearLayout srow = new LinearLayout(this);
                srow.setOrientation(LinearLayout.HORIZONTAL);
                srow.setGravity(Gravity.CENTER_VERTICAL);
                CheckBox scb = new CheckBox(this);
                scb.setChecked(sdone);
                scb.setMinWidth(dp(28)); scb.setMinHeight(dp(28));
                scb.setButtonTintList(ColorStateList.valueOf(sdone ? FAINT : ACCENT));
                scb.setPadding(0, 0, 0, 0);
                TextView stv = text(NoteStore.formatDates(stitle), 12f, sdone ? 0xFFAAAAAA : INK, false);
                if (sdone) stv.setPaintFlags(stv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                scb.setOnCheckedChangeListener((v, checked) -> {
                    toggleSubstep(idx, si, checked);
                    stv.setTextColor(checked ? 0xFFAAAAAA : INK);
                    if (checked) stv.setPaintFlags(stv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                    else stv.setPaintFlags(stv.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
                    updHead[0].run();
                });
                stv.setGravity(Gravity.CENTER_VERTICAL);
                srow.addView(scb, new LinearLayout.LayoutParams(dp(28), dp(28)));
                srow.addView(stv, new LinearLayout.LayoutParams(0, -2, 1f));
                detail.addView(srow, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        String tip = o.optString("tip", o.optString("advice", ""));
        if (!tip.isEmpty()) {
            LinearLayout tipBox = new LinearLayout(this);
            tipBox.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable tipBg = new GradientDrawable();
            tipBg.setColor(INPUT_BG); tipBg.setCornerRadius(dp(8));
            tipBox.setBackground(tipBg);
            tipBox.setPadding(dp(8), dp(6), dp(8), dp(6));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
            tlp.topMargin = dp(6); tipBox.setLayoutParams(tlp);
            TextView tv2 = text("💡 " + NoteStore.formatDates(tip), 11.5f, SUB, false);
            tipBox.addView(tv2);
            detail.addView(tipBox);
        }
        if (o.optBoolean("delegable", false) && !done) {
            Button btn = new Button(this);
            boolean asked = "맡김".equals(o.optString("status", ""));
            btn.setText(asked ? "맡김 ✓ 비서가 처리 중" : "🐾 이건 비서가 대신 해줄게요 · 맡기기");
            btn.setTextSize(13.5f);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setTextColor(asked ? FAINT : Color.WHITE);
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(asked ? INPUT_BG : ACCENT); btnBg.setCornerRadius(dp(10));
            if (asked) btnBg.setStroke(dp(1), INPUT_BORDER);
            btn.setBackground(btnBg);
            btn.setEnabled(!asked);
            btn.setIncludeFontPadding(false); btn.setMinWidth(0); btn.setMinHeight(0);
            btn.setPadding(0, 0, 0, 0); btn.setStateListAnimator(null);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(38));
            blp.topMargin = dp(8);
            btn.setLayoutParams(blp);
            btn.setOnClickListener(v -> requestItem(idx));
            detail.addView(btn);
        }
        row.addView(detail);
        View.OnClickListener toggle = v -> {
            boolean open = detail.getVisibility() != View.VISIBLE;
            detail.setVisibility(open ? View.VISIBLE : View.GONE);
            // 상단 행(체크박스·짧은 제목·진행률·배지)은 펼침 여부와 무관하게 고정
            chevron.setText(open ? "▴" : "▾");
        };
        top.setOnClickListener(toggle);
        tv.setOnClickListener(toggle);
        chevron.setOnClickListener(toggle);
        if (dueView != null) dueView.setOnClickListener(toggle);
        return row;
    }

    /** 행 오른쪽 마감 배지: 길면 요일 괄호부터 떼고, 그래도 길면 말줄임으로 축약 */
    private String dueBadgeText(JSONObject o) {
        String d = NoteStore.dueShort(o);
        if (d.isEmpty()) return "";
        float budget = Math.min(118f, getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density * 0.36f);
        if (NoteStore.textWidthDp(d, 9.5f) <= budget) return d;
        String noWeekday = d.replaceAll("\\([일월화수목금토]\\)", "");
        if (NoteStore.textWidthDp(noWeekday, 9.5f) <= budget) return noWeekday;
        return NoteStore.fitText(noWeekday, budget, 9.5f);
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
    private void toggleSubstep(int idx, int stepIdx, boolean checked) {
        JSONArray items = NoteStore.loadItems(this);
        JSONObject o = items.optJSONObject(idx); if (o == null) return;
        JSONArray steps = o.optJSONArray("steps"); if (steps == null) return;
        try {
            JSONObject so = steps.optJSONObject(stepIdx);
            if (so == null) {
                so = new JSONObject();
                so.put("title", steps.optString(stepIdx, ""));
                steps.put(stepIdx, so);
            }
            so.put("done", checked);
        } catch (Exception ignored) {}
        NoteStore.saveItems(this, items);
        long now = System.currentTimeMillis();
        JSONObject so2 = steps.optJSONObject(stepIdx);
        String body = "작성시각: " + stamp(now) + " ("+java.util.TimeZone.getDefault().getID()+")\n종류: substep\nid: "
            + o.optString("id", "") + "\n제목: " + o.optString("title", "")
            + "\n단계: " + (so2 == null ? "" : so2.optString("title", ""))
            + "\nstepIndex: " + stepIdx + "\ndone: " + checked + "\n";
        NoteStore.writeDownload(this, "substep-" + now + ".txt", body);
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
        // 처리 중 표식을 즉시 띄운다(완료 SYNC가 오면 사라지고 완료 배너가 뜬다)
        try {
            JSONArray pending = loadPending();
            JSONObject po = new JSONObject();
            po.put("ts", now);
            po.put("text", first);
            pending.put(po);
            savePending(pending);
        } catch (Exception ignored) {}
        input.setText(""); refreshRecent(); refreshPending();
        if (scrollView != null) scrollView.post(() -> scrollView.smoothScrollTo(0, 0));
        Toast.makeText(this, "맡겼어요! 처리 중 표시가 위에 떴어요. 보통 1분 안팎이면 정리돼요.", Toast.LENGTH_LONG).show();
        NoteStore.updateWidgets(this);
        // 입력 후에도 앱에 머문다. 바탕화면으로 나가지 않고 처리 과정을 보여준다.
    }
}
