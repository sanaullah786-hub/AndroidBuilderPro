package com.androidbuilderpro;

import android.app.Application;

import java.io.File;
import com.androidbuilderpro.logging.CrashReporter;
import com.androidbuilderpro.logging.Logger;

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
        File logs = new File(getFilesDir(), "logs");
        Logger.init(logs, true);
        CrashReporter.install(logs, "App " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ") | Android "
                + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ") | "
                + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
        Logger.i("app", "Started");
    }
}
