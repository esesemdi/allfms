package io.github.esesemdi.allfms;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.SoundEffectConstants;
import android.view.WindowManager;

import io.github.esesemdi.allfms.core.Cdu;
import io.github.esesemdi.allfms.core.Fms;
import io.github.esesemdi.allfms.core.Lessons;
import io.github.esesemdi.allfms.core.NavDb;
import io.github.esesemdi.allfms.core.Ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity implements Ui.Host {
    private AppView view;
    private Ui ui;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        NavDb db = new NavDb();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open("navdata.tsv"), StandardCharsets.UTF_8))) {
            db.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("navigation database missing from the app", e);
        }
        final SharedPreferences prefs = getSharedPreferences("allfms", MODE_PRIVATE);
        Fms fms = new Fms(db, new Fms.Store() {
            @Override
            public String get(String key) {
                return prefs.getString(key, null);
            }

            @Override
            public void put(String key, String value) {
                prefs.edit().putString(key, value).apply();
            }
        });
        fms.clock = System.currentTimeMillis() / 1000.0;
        Cdu cdu = new Cdu(fms);
        Lessons lessons = new Lessons(fms, cdu);
        int start = lessons.firstNotDone();
        try {
            String saved = prefs.getString("lesson_current", null);
            if (saved != null) start = Integer.parseInt(saved);
        } catch (NumberFormatException e) {
            // keep the first lesson not yet done
        }
        if (start >= 0 && start < lessons.all.size()) lessons.start(start);
        ui = new Ui(fms, cdu, lessons, this);
        view = new AppView(this, ui);
        setContentView(view);
    }

    @Override
    public void click() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        view.playSoundEffect(SoundEffectConstants.CLICK);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!ui.back()) super.onBackPressed();
        else view.invalidate();
    }

    /** A hardware keyboard works too: letters, digits, Enter, Backspace, F1-F5 = 1L-5L, F6-F10 = 1R-5R, F12 = ON/OFF. */
    @Override
    public boolean onKeyDown(int code, KeyEvent event) {
        String k = null;
        if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) k = String.valueOf((char) ('A' + code - KeyEvent.KEYCODE_A));
        else if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) k = String.valueOf((char) ('0' + code - KeyEvent.KEYCODE_0));
        else if (code >= KeyEvent.KEYCODE_F1 && code <= KeyEvent.KEYCODE_F5) k = "L" + (code - KeyEvent.KEYCODE_F1 + 1);
        else if (code >= KeyEvent.KEYCODE_F6 && code <= KeyEvent.KEYCODE_F10) k = "R" + (code - KeyEvent.KEYCODE_F6 + 1);
        else if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) k = "ENTER";
        else if (code == KeyEvent.KEYCODE_DEL) k = "BACK";
        else if (code == KeyEvent.KEYCODE_PAGE_UP) k = "PREV";
        else if (code == KeyEvent.KEYCODE_PAGE_DOWN) k = "NEXT";
        else if (code == KeyEvent.KEYCODE_MINUS) k = "PM";
        else if (code == KeyEvent.KEYCODE_F12) k = "ONOFF";
        if (k == null) return super.onKeyDown(code, event);
        ui.key(k);
        view.invalidate();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.resume();
    }

    @Override
    protected void onPause() {
        view.pause();
        super.onPause();
    }
}
