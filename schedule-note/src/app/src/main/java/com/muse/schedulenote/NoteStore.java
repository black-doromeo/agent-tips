package com.muse.schedulenote;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NoteStore {
    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("note", Context.MODE_PRIVATE);
    }

    public static JSONArray loadItems(Context c) {
        String s = prefs(c).getString("checklist_json", "[]");
        try { return new JSONArray(s); } catch (Exception e) { return new JSONArray(); }
    }

    public static void saveItems(Context c, JSONArray items) {
        prefs(c).edit().putString("checklist_json", items.toString()).apply();
        updateWidgets(c);
    }

    public static String line(JSONObject o) {
        StringBuilder sb = new StringBuilder();
        sb.append(o.optBoolean("done", false) ? "☑ " : "☐ ");
        sb.append(o.optString("title", ""));
        String due = o.optString("due", "");
        if (!due.isEmpty()) sb.append(" · ").append(due);
        String badge = o.optString("badge", "");
        if (!badge.isEmpty()) sb.append(" [").append(badge).append("]");
        String status = o.optString("status", "");
        if (!status.isEmpty()) sb.append(" (").append(status).append(")");
        return sb.toString();
    }


    /** 위젯용 짧은 제목: shortTitle 우선, 없으면 제목에서 구분자 뒤를 떼어 축약 */
    public static String shortTitle(JSONObject o) {
        if (o == null) return "";
        String st = o.optString("shortTitle", "").trim();
        if (!st.isEmpty()) return st;
        String t = o.optString("title", "").trim();
        for (String sep : new String[]{" — ", " – ", " - ", " · "}) {
            int i = t.indexOf(sep);
            if (i > 4) { t = t.substring(0, i); break; }
        }
        return t;
    }

    private static final String[] WEEKDAYS = {"일", "월", "화", "수", "목", "금", "토"};

    /** 오늘 기준 offset일 날짜를 "12/16(수)" 형식으로 */
    public static String dateLabel(int offsetDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, offsetDays);
        return (c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.DAY_OF_MONTH)
                + "(" + WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ")";
    }

    private static String monthDayLabel(int month, int day) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.MONTH, month - 1);
        c.set(Calendar.DAY_OF_MONTH, day);
        // 연말·연초 경계: 이미 지난 달이면 내년, 먼 미래 달이면 작년으로 보정
        Calendar now = Calendar.getInstance();
        long diffDays = (c.getTimeInMillis() - now.getTimeInMillis()) / 86400000L;
        if (diffDays < -180) c.add(Calendar.YEAR, 1);
        else if (diffDays > 180) c.add(Calendar.YEAR, -1);
        return month + "/" + day + "(" + WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ")";
    }

    /** 텍스트 속 "12-16" / "12/16" 날짜를 "12/16(수)"로 변환 (이미 요일 붙은 건 그대로) */
    public static String formatDates(String text) {
        if (text == null) return "";
        Matcher m = Pattern.compile("(?<!\\d)(\\d{1,2})[-/](\\d{1,2})(?!\\d)(?!\\()").matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int month = Integer.parseInt(m.group(1));
            int day = Integer.parseInt(m.group(2));
            String rep = (month >= 1 && month <= 12 && day >= 1 && day <= 31)
                    ? monthDayLabel(month, day) : m.group(0);
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** 앱 내 마감 표기: "오늘" -> "오늘 12/15(화)", "12-16 저녁" -> "12/16(수) 저녁" */
    public static String dueFull(String due) {
        if (due == null) return "";
        String d = formatDates(due.trim());
        if (d.equals("오늘")) return "오늘 " + dateLabel(0);
        if (d.startsWith("오늘 ")) return "오늘 " + dateLabel(0) + " " + d.substring(3);
        if (d.equals("내일")) return "내일 " + dateLabel(1);
        if (d.startsWith("내일 ")) return "내일 " + dateLabel(1) + " " + d.substring(3);
        return d;
    }

    /** 위젯 마감 배지용 짧은 표기: "오늘 14:00 전" -> "14:00 전", "12-16 저녁" -> "12/16(수) 저녁" */
    public static String dueShort(JSONObject o) {
        if (o == null) return "";
        String due = formatDates(o.optString("due", "").trim());
        if (due.startsWith("오늘 ")) due = due.substring(3);
        if (due.equals("오늘")) return ""; // 구분 라벨에 "오늘 12/15(화)"로 이미 표시
        if (due.startsWith("내일 ")) due = dateLabel(1) + " " + due.substring(3);
        if (due.equals("내일")) return dateLabel(1);
        if (due.equals("시간 미정")) return "미정";
        if (due.equals("완료 여부 미확인")) return "확인 필요";
        return due;
    }

    /** 글자 폭 추정(dp): 한글·전각=글자크기, 영문·숫자=0.55배, 공백=0.3배, 문장부호=0.35배 */
    public static float textWidthDp(String text, float fontSp) {
        float w = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ') w += fontSp * 0.30f;
            else if (c < 128) {
                if (Character.isLetterOrDigit(c)) w += fontSp * 0.55f;
                else w += fontSp * 0.35f;
            } else if (c >= 0x1100 && (c <= 0x11FF || (c >= 0x2E80 && c <= 0x9FFF)
                    || (c >= 0xA000 && c <= 0xAFFF) || (c >= 0xAC00 && c <= 0xD7AF)
                    || (c >= 0xF900 && c <= 0xFAFF) || (c >= 0xFE30 && c <= 0xFE6F)
                    || (c >= 0xFF00 && c <= 0xFF60))) {
                w += fontSp * 1.0f;
            } else {
                w += fontSp * 0.8f; // 이모지·기호 등
            }
        }
        return w;
    }

    /** 예산(dp) 안에 들어가게 자르고, 가능하면 공백·구분자 단위로 끊어 말줄임 */
    public static String fitText(String text, float budgetDp, float fontSp) {
        if (text == null) return "";
        if (budgetDp < fontSp * 3) budgetDp = fontSp * 3;
        if (textWidthDp(text, fontSp) <= budgetDp) return text;
        float ellipsis = fontSp * 0.8f;
        int cut = 0;
        float w = 0;
        while (cut < text.length()) {
            float cw = textWidthDp(text.substring(cut, cut + 1), fontSp);
            if (w + cw + ellipsis > budgetDp) break;
            w += cw; cut++;
        }
        // 숫자·날짜 중간에서 끊기지 않게: 끊긴 지점이 숫자 사이면 숫자 시작 전으로 후퇴
        while (cut > 0 && cut < text.length()
                && Character.isDigit(text.charAt(cut - 1)) && Character.isDigit(text.charAt(cut))) cut--;
        String head = text.substring(0, cut);
        // 마지막 공백/구분자가 충분히 뒤에 있으면 의미 단위로 끊기
        int br = Math.max(head.lastIndexOf(' '), Math.max(head.lastIndexOf('·'), head.lastIndexOf('—')));
        if (br >= cut * 0.6 && br > 3) head = head.substring(0, br);
        return head.trim() + "…";
    }

    public static boolean writeDownload(Context c, String name, String body) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
            cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            cv.put(MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/muse-schedule-note");
            cv.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) return false;
            try (OutputStream os = c.getContentResolver().openOutputStream(uri)) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            cv.clear(); cv.put(MediaStore.Downloads.IS_PENDING, 0);
            c.getContentResolver().update(uri, cv, null, null);
            return true;
        } catch (Exception e) { return false; }
    }

    public static void updateWidgets(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, NoteWidgetProvider.class));
        Intent i = new Intent(c, NoteWidgetProvider.class);
        i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        c.sendBroadcast(i);
    }
}
