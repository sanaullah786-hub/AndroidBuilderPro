package com.androidbuilderpro;

import android.app.Application;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Date;

/** Application class: initialises preferences and keeps a local crash log. */
public class App extends Application {

    private static App instance;

    public static App get() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Prefs.init(this);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    File f = new File(getFilesDir(), "crash.log");
                    FileUtil.writeText(f, new Date() + "\n" + sw.toString());
                } catch (Throwable ignored) {
                }
                if (previous != null) previous.uncaughtException(t, e);
            }
        });
    }
}
