package com.muse.schedulenote;
import android.app.Application;
import java.io.PrintWriter;
import java.io.StringWriter;

/** 크래시 시 스택트레이스를 Download/muse-schedule-note/crash-*.txt로 남긴다(원인 파악용). */
public class TukApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                NoteStore.writeDownload(this, "crash-" + System.currentTimeMillis() + ".txt",
                        "thread: " + t.getName() + "\n" + sw);
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
}
