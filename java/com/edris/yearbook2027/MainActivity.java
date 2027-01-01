package com.edris.yearbook2027;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Surface;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.bloodlang.ui.BloodView;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_PICK_PHOTO = 4201;
    private static final int REQ_TAKE_PHOTO = 4202;
    private static final int REQ_POST_NOTIF = 4203;
    private static final int REQ_IMPORT_DB = 4204;
    private static final int EV_PHOTO_LOADED = 1001;
    private static final int EV_ADD_GOAL = 1002;
    private static final int EV_EDIT_GOAL = 1003;
    private static final int EV_DELETE_GOAL = 1004;
    private static final int EV_HOLIDAYS_LOADED = 1005;
    private static final int EV_SETTINGS = 1006;
    private static final int EV_SAVE_MEMORY = 1007;
    private static final int EV_DELETE_MEMORY = 1008;
    private static final int EV_TODAY = 1009;
    private static final int EV_PHOTO_DATES = 1010;
    private static final int EV_ADD_TIMELAPSE = 1011;
    private static final int EV_EDIT_TIMELAPSE = 1012;
    private static final int EV_DELETE_TIMELAPSE = 1013;
    private static final int EV_TL_ONBOARD_STATE = 1014;
    private static final int EV_TIMELAPSES_LOADED = 1015;
    private static final int EV_IMPORT_SNAPSHOT = 1016;
    private static final String KEY_TL_ONBOARD_DONE = "tl_onboard_done";
    private static final String KEY_TIMELAPSES = "custom_timelapses";

    private static final String[] MONTH_NAMES = {
        "", "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    };
    private static final String[] MONTH_SHORT = {
        "", "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
    };

    private static final Set<String> FRI_SAT_COUNTRIES = new HashSet<>(Arrays.asList(
        "EG", "SA", "QA", "KW", "BH", "OM", "JO", "IQ", "DZ", "LY", "SD", "YE", "SY", "PS", "MR", "AF", "BD"
    ));
    private static final Set<String> SUN_START_COUNTRIES = new HashSet<>(Arrays.asList(
        "EG", "SA", "AE", "QA", "KW", "BH", "OM", "JO", "IQ", "US", "CA", "MX", "BR", "JP", "KR", "TW", "PH", "IN", "ID", "TH", "ZA"
    ));
    private static final int MAX_W = 240;
    private static final int MAX_H = 180;
    private static final int FULL_MAX = 1080;
    private static final String SNAPSHOT_FILE = "state.p27v5";
    private static final int MAX_SNAPSHOT_BYTES = 1024 * 1024;
    private static final Object SNAPSHOT_LOCK = new Object();

    private static WeakReference<MainActivity> sInstance = new WeakReference<>(null);
    private static volatile android.content.Context sAppContext = null;
    private static volatile boolean sDarkMode = false;
    private BloodView mView;

    private static android.content.Context appContext() {
        MainActivity act = sInstance.get();
        return act != null ? act : sAppContext;
    }

    public static void saveSnapshot(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_SNAPSHOT_BYTES) return;
        android.content.Context ctx = appContext();
        if (ctx == null) return;
        synchronized (SNAPSHOT_LOCK) {
            File dst = new File(ctx.getFilesDir(), SNAPSHOT_FILE);
            File tmp = new File(ctx.getFilesDir(), SNAPSHOT_FILE + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.flush();
            } catch (Throwable ignored) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return;
            }
            if (!tmp.renameTo(dst)) {
                try (FileOutputStream fos = new FileOutputStream(dst)) {
                    fos.write(data);
                    fos.flush();
                } catch (Throwable ignored) {
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    public static byte[] loadSnapshot() {
        android.content.Context ctx = appContext();
        if (ctx == null) return null;
        synchronized (SNAPSHOT_LOCK) {
            File src = new File(ctx.getFilesDir(), SNAPSHOT_FILE);
            if (!src.isFile()) return null;
            long len = src.length();
            if (len <= 0 || len > MAX_SNAPSHOT_BYTES) return null;
            try (InputStream is = new java.io.FileInputStream(src);
                 java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream((int) len)) {
                BackupManager.copyStream(is, baos, MAX_SNAPSHOT_BYTES);
                byte[] bytes = baos.toByteArray();
                if (!BackupManager.isSnapshotHeader(new String(bytes, StandardCharsets.UTF_8))) {
                    return null;
                }
                return bytes;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private static int dialogTheme() {
        return sDarkMode
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private static android.content.Context dialogCtx(MainActivity act) {
        return new android.view.ContextThemeWrapper(act, dialogTheme());
    }
    private int mPendingTlId = 0;
    private int mPendingMonth = 1;
    private int mPendingDay = 1;
    private Uri mPendingCameraUri = null;

    static {
        System.loadLibrary("app");
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("pending_tl_id", mPendingTlId);
        outState.putInt("pending_month", mPendingMonth);
        outState.putInt("pending_day", mPendingDay);
        if (mPendingCameraUri != null) {
            outState.putString("pending_camera_uri", mPendingCameraUri.toString());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sAppContext = getApplicationContext();
        sInstance = new WeakReference<>(this);
        if (savedInstanceState != null) {
            mPendingTlId = savedInstanceState.getInt("pending_tl_id", 0);
            mPendingMonth = savedInstanceState.getInt("pending_month", 1);
            mPendingDay = savedInstanceState.getInt("pending_day", 1);
            String savedUri = savedInstanceState.getString("pending_camera_uri");
            if (savedUri != null && !savedUri.isEmpty()) {
                mPendingCameraUri = Uri.parse(savedUri);
            }
        }

        boolean initialDark = false;
        String initialCountry = null;
        byte[] savedSnap = loadSnapshot();
        final boolean hadSnapshot = savedSnap != null && savedSnap.length > 0;
        if (hadSnapshot) {
            BackupManager.SnapshotMeta meta = BackupManager.parseSnapshotHeader(
                new String(savedSnap, StandardCharsets.UTF_8));
            initialDark = meta.darkMode;
            initialCountry = meta.countryCode;
        }
        sDarkMode = initialDark;
        applySystemBars(initialDark);

        mView = new BloodView(this);
        mView.setId(0x20270001);
        mView.setDarkStatusBarIcons(!initialDark);
        setContentView(mView);

        final String bootCountry = initialCountry;
        // Schedule initial sync once BloodView is attached/laid out.
        mView.post(() -> {
            postTodayDate();
            if (hadSnapshot) {
                if (bootCountry != null && !bootCountry.isEmpty()) {
                    fetchOrLoadHolidays(bootCountry);
                }
            } else {
                boolean obDone = getSharedPreferences("yearbook2027", MODE_PRIVATE)
                    .getBoolean(KEY_TL_ONBOARD_DONE, false);
                mView.postEvent(EV_TL_ONBOARD_STATE, new byte[] { (byte) (obDone ? 1 : 0) });
                String savedTls = getSharedPreferences("yearbook2027", MODE_PRIVATE)
                    .getString(KEY_TIMELAPSES, "");
                if (savedTls != null && !savedTls.isEmpty()) {
                    mView.postEvent(EV_TIMELAPSES_LOADED, savedTls.getBytes(StandardCharsets.UTF_8));
                } else {
                    new Thread(() -> loadPhotoDates(0), "yearbook-photo-dates").start();
                }
                new Thread(this::loadSavedSettings, "yearbook-settings").start();
            }
        });

        // Ensure daily selfie reminders are scheduled (default: 3 times a day).
        SelfieReminderScheduler.scheduleAll(this);
        maybeRequestNotificationPermissionOnce();
        handleReminderIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleReminderIntent(intent);
    }

    private void handleReminderIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(SelfieReminderScheduler.EXTRA_OPEN_SELFIE, false)) {
            return;
        }
        intent.removeExtra(SelfieReminderScheduler.EXTRA_OPEN_SELFIE);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        if (cal.get(java.util.Calendar.YEAR) != 2027) {
            return;
        }
        int m = cal.get(java.util.Calendar.MONTH) + 1;
        int d = cal.get(java.util.Calendar.DAY_OF_MONTH);
        mView.postDelayed(() -> openPhotoPicker(0, m, d, true, "Daily Selfie"), 250);
    }

    private void maybeRequestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (!SelfieReminderScheduler.isEnabled(this)) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences sp = getSharedPreferences(SelfieReminderScheduler.PREFS_NAME, MODE_PRIVATE);
        if (sp.getBoolean(SelfieReminderScheduler.KEY_PERM_ASKED, false)) return;
        sp.edit().putBoolean(SelfieReminderScheduler.KEY_PERM_ASKED, true).apply();
        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_POST_NOTIF);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIF) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                SelfieReminderScheduler.scheduleAll(this);
            } else {
                Toast.makeText(this, "Enable notification permission to receive daily selfie reminders.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        postTodayDate();
    }

    private void applySystemBars(boolean dark) {
        Window win = getWindow();
        int bg = Color.parseColor(dark ? "#0D1117" : "#F2F4F7");
        win.setStatusBarColor(bg);
        win.setNavigationBarColor(bg);
        View decor = win.getDecorView();
        if (dark) {
            decor.setSystemUiVisibility(0);
        } else {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    public static void setThemeDark(boolean dark) {
        sDarkMode = dark;
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            act.applySystemBars(dark);
            if (act.mView != null) {
                act.mView.setDarkStatusBarIcons(!dark);
            }
        });
    }

    private void postTodayDate() {
        if (mView == null) return;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int y = cal.get(java.util.Calendar.YEAR);
        int m = cal.get(java.util.Calendar.MONTH) + 1;
        int d = cal.get(java.util.Calendar.DAY_OF_MONTH);
        byte[] payload = new byte[] {
            (byte) (y & 0xFF),
            (byte) ((y >> 8) & 0xFF),
            (byte) (m & 0xFF),
            (byte) (d & 0xFF)
        };
        mView.postEvent(EV_TODAY, payload);
    }

    private void loadSavedSettings() {
        android.content.SharedPreferences sp = getSharedPreferences("yearbook2027", MODE_PRIVATE);
        if (!sp.contains("country")) return;
        String code = sp.getString("country", "EG");
        int wk = sp.getInt("weekend", 0);
        int ws = sp.getInt("weekStart", 0);
        String name = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
        postSettings(code, name, wk, ws);
        fetchOrLoadHolidays(code);
    }

    private void postSettings(String code, String name, int wk, int ws) {
        if (mView == null) return;
        String payload = code + "|" + wk + "|" + ws + "|" + name;
        mView.postEvent(EV_SETTINGS, payload.getBytes(StandardCharsets.UTF_8));
    }

    private File holidayCacheFile(String code) {
        File dir = new File(getFilesDir(), "holidays");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return new File(dir, "2027-" + code.toUpperCase(Locale.US) + ".txt");
    }

    private void fetchOrLoadHolidays(String code) {
        if ("EG".equalsIgnoreCase(code)) return;
        new Thread(() -> {
            String cc = code.toUpperCase(Locale.US);
            File cache = holidayCacheFile(cc);
            String lines = null;
            if (cache.exists()) {
                try (InputStream is = new java.io.FileInputStream(cache);
                     java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        baos.write(buf, 0, n);
                    }
                    if (baos.size() > 0) {
                        lines = baos.toString(StandardCharsets.UTF_8.name());
                    }
                } catch (Throwable ignored) {
                }
            }
            if (lines == null || lines.trim().isEmpty()) {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://date.nager.at/api/v3/PublicHolidays/2027/" + cc);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(6000);
                    conn.setRequestMethod("GET");
                    if (conn.getResponseCode() == 200) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                        StringBuilder sb = new StringBuilder();
                        String ln;
                        while ((ln = br.readLine()) != null) sb.append(ln);
                        br.close();
                        JSONArray arr = new JSONArray(sb.toString());
                        StringBuilder out = new StringBuilder();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject obj = arr.optJSONObject(i);
                            if (obj == null) continue;
                            String date = obj.optString("date", "");
                            String name = obj.optString("name", obj.optString("localName", ""));
                            if (date.length() >= 10 && !name.isEmpty()) {
                                int m = Integer.parseInt(date.substring(5, 7));
                                int d = Integer.parseInt(date.substring(8, 10));
                                String cleanName = name.replace("|", "/").replace("\n", " ");
                                out.append(m).append("|").append(d).append("|").append(cleanName).append("\n");
                            }
                        }
                        lines = out.toString();
                        if (!lines.isEmpty()) {
                            try (FileOutputStream fos = new FileOutputStream(cache)) {
                                fos.write(lines.getBytes(StandardCharsets.UTF_8));
                            }
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
            if (lines != null && !lines.isEmpty() && mView != null) {
                String payload = cc + "\n" + lines;
                mView.postEvent(EV_HOLIDAYS_LOADED, payload.getBytes(StandardCharsets.UTF_8));
            }
        }, "yearbook-holidays-" + code).start();
    }

    public static void openSettingsDialog(String currentCode, int currentWeekend, int currentWeekStart, String snapshot) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            String[] isoCodes = Locale.getISOCountries();
            List<String[]> countries = new ArrayList<>();
            for (String code : isoCodes) {
                if ("IL".equalsIgnoreCase(code)) continue;
                String name = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
                if (name != null && !name.trim().isEmpty()) {
                    countries.add(new String[] { code, name });
                }
            }
            Collections.sort(countries, (a, b) -> a[1].compareToIgnoreCase(b[1]));

            String[] labels = new String[countries.size()];
            int selectedCountryIdx = 0;
            String want = (currentCode == null || currentCode.isEmpty()) ? "EG" : currentCode.toUpperCase(Locale.US);
            for (int i = 0; i < countries.size(); i++) {
                labels[i] = countries.get(i)[1] + " (" + countries.get(i)[0] + ")";
                if (countries.get(i)[0].equalsIgnoreCase(want)) selectedCountryIdx = i;
            }

            float density = act.getResources().getDisplayMetrics().density;
            int padH = Math.round(20 * density);
            int padV = Math.round(10 * density);

            android.content.Context dctx = dialogCtx(act);
            LinearLayout container = new LinearLayout(dctx);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(padH, padV, padH, padV);

            TextView cLabel = new TextView(dctx);
            cLabel.setText("Country / Holidays");
            cLabel.setPadding(0, 0, 0, Math.round(4 * density));
            container.addView(cLabel);

            Spinner countrySpinner = new Spinner(dctx);
            countrySpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, labels));
            countrySpinner.setSelection(selectedCountryIdx);
            container.addView(countrySpinner);

            TextView wLabel = new TextView(dctx);
            wLabel.setText("Weekend");
            wLabel.setPadding(0, Math.round(14 * density), 0, Math.round(4 * density));
            container.addView(wLabel);

            String[] weekendOptions = new String[] { "Fri & Sat", "Sat & Sun", "Sun only" };
            Spinner weekendSpinner = new Spinner(dctx);
            weekendSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, weekendOptions));
            weekendSpinner.setSelection(Math.max(0, Math.min(2, currentWeekend)));
            container.addView(weekendSpinner);

            TextView wsLabel = new TextView(dctx);
            wsLabel.setText("Week starts on");
            wsLabel.setPadding(0, Math.round(14 * density), 0, Math.round(4 * density));
            container.addView(wsLabel);

            String[] weekStartOptions = new String[] { "Sunday", "Monday" };
            Spinner weekStartSpinner = new Spinner(dctx);
            weekStartSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, weekStartOptions));
            weekStartSpinner.setSelection(Math.max(0, Math.min(1, currentWeekStart)));
            container.addView(weekStartSpinner);

            // ── Daily Selfie Reminders ────────────────────────────────────────
            View divider = new View(dctx);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * density)));
            divLp.setMargins(0, Math.round(16 * density), 0, Math.round(10 * density));
            divider.setLayoutParams(divLp);
            divider.setBackgroundColor(sDarkMode ? Color.parseColor("#2D333B") : Color.parseColor("#D8DEE4"));
            container.addView(divider);

            final boolean curNotifEnabled = SelfieReminderScheduler.isEnabled(act);
            final List<int[]> curTimes = SelfieReminderScheduler.getTimes(act);
            final List<int[]> slotTimes = new ArrayList<>();
            for (int i = 0; i < SelfieReminderScheduler.MAX_SLOTS; i++) {
                if (i < curTimes.size()) {
                    slotTimes.add(new int[] { curTimes.get(i)[0], curTimes.get(i)[1] });
                } else {
                    slotTimes.add(SelfieReminderScheduler.fallbackTimeForSlot(i));
                }
            }

            CheckBox notifCheck = new CheckBox(dctx);
            notifCheck.setText("Daily selfie reminders");
            notifCheck.setChecked(curNotifEnabled);
            container.addView(notifCheck);

            LinearLayout notifDetails = new LinearLayout(dctx);
            notifDetails.setOrientation(LinearLayout.VERTICAL);
            notifDetails.setVisibility(curNotifEnabled ? View.VISIBLE : View.GONE);
            notifDetails.setPadding(0, Math.round(6 * density), 0, 0);
            container.addView(notifDetails);

            TextView cntLabel = new TextView(dctx);
            cntLabel.setText("Reminders per day");
            cntLabel.setPadding(0, 0, 0, Math.round(4 * density));
            notifDetails.addView(cntLabel);

            String[] countOptions = new String[] { "1 time a day", "2 times a day", "3 times a day (default)", "4 times a day", "5 times a day" };
            Spinner countSpinner = new Spinner(dctx);
            countSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, countOptions));
            int initialCountIdx = Math.max(0, Math.min(SelfieReminderScheduler.MAX_SLOTS - 1, curTimes.size() - 1));
            countSpinner.setSelection(initialCountIdx);
            notifDetails.addView(countSpinner);

            LinearLayout timesList = new LinearLayout(dctx);
            timesList.setOrientation(LinearLayout.VERTICAL);
            timesList.setPadding(0, Math.round(8 * density), 0, 0);
            notifDetails.addView(timesList);

            final Runnable rebuildTimeRows = () -> {
                timesList.removeAllViews();
                int count = countSpinner.getSelectedItemPosition() + 1;
                for (int i = 0; i < count; i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(dctx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    row.setPadding(0, Math.round(2 * density), 0, Math.round(2 * density));

                    TextView lbl = new TextView(dctx);
                    lbl.setText("Reminder " + (idx + 1));
                    LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    lbl.setLayoutParams(lblLp);
                    row.addView(lbl);

                    Button timeBtn = new Button(dctx);
                    timeBtn.setAllCaps(false);
                    timeBtn.setText(SelfieReminderScheduler.formatTime(act, slotTimes.get(idx)[0], slotTimes.get(idx)[1]));
                    timeBtn.setOnClickListener(v -> {
                        int[] cur = slotTimes.get(idx);
                        boolean is24 = DateFormat.is24HourFormat(act);
                        new TimePickerDialog(dctx, (picker, hourOfDay, minute) -> {
                            slotTimes.set(idx, new int[] { hourOfDay, minute });
                            timeBtn.setText(SelfieReminderScheduler.formatTime(act, hourOfDay, minute));
                        }, cur[0], cur[1], is24).show();
                    });
                    row.addView(timeBtn);
                    timesList.addView(row);
                }
            };

            notifCheck.setOnCheckedChangeListener((btn, checked) ->
                notifDetails.setVisibility(checked ? View.VISIBLE : View.GONE));
            countSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    rebuildTimeRows.run();
                }
                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
            rebuildTimeRows.run();

            // ── Data & Backup ─────────────────────────────────────────────────
            View exportDivider = new View(dctx);
            LinearLayout.LayoutParams expDivLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(1 * density)));
            expDivLp.setMargins(0, Math.round(16 * density), 0, Math.round(10 * density));
            exportDivider.setLayoutParams(expDivLp);
            exportDivider.setBackgroundColor(sDarkMode ? Color.parseColor("#2D333B") : Color.parseColor("#D8DEE4"));
            container.addView(exportDivider);

            TextView exportLabel = new TextView(dctx);
            exportLabel.setText("Data & Backup");
            exportLabel.setPadding(0, 0, 0, Math.round(6 * density));
            container.addView(exportLabel);

            Button exportBtn = new Button(dctx);
            exportBtn.setAllCaps(false);
            exportBtn.setText("Export database...");
            exportBtn.setOnClickListener(v -> act.openExportDatabaseDialog(snapshot == null ? "" : snapshot));
            container.addView(exportBtn);

            final AlertDialog[] settingsDialogRef = new AlertDialog[1];
            Button importBtn = new Button(dctx);
            importBtn.setAllCaps(false);
            importBtn.setText("Import backup...");
            importBtn.setOnClickListener(v -> act.openImportDatabaseDialog(() -> {
                if (settingsDialogRef[0] != null && settingsDialogRef[0].isShowing()) {
                    settingsDialogRef[0].dismiss();
                }
            }));
            container.addView(importBtn);

            ScrollView scroll = new ScrollView(dctx);
            scroll.addView(container);

            final boolean[] userInitDone = new boolean[] { false };
            countrySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (!userInitDone[0]) {
                        userInitDone[0] = true;
                        return;
                    }
                    String code = countries.get(position)[0];
                    weekendSpinner.setSelection(FRI_SAT_COUNTRIES.contains(code) ? 0 : 1);
                    weekStartSpinner.setSelection(SUN_START_COUNTRIES.contains(code) ? 0 : 1);
                }
                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });

            settingsDialogRef[0] = new AlertDialog.Builder(dctx)
                .setTitle("Settings")
                .setView(scroll)
                .setPositiveButton("Apply", (d, which) -> {
                    int idx = countrySpinner.getSelectedItemPosition();
                    String code = countries.get(idx)[0];
                    String name = countries.get(idx)[1];
                    int wk = weekendSpinner.getSelectedItemPosition();
                    int ws = weekStartSpinner.getSelectedItemPosition();
                    act.getSharedPreferences("yearbook2027", MODE_PRIVATE).edit()
                        .putString("country", code)
                        .putInt("weekend", wk)
                        .putInt("weekStart", ws)
                        .apply();
                    act.postSettings(code, name, wk, ws);
                    act.fetchOrLoadHolidays(code);

                    boolean notifOn = notifCheck.isChecked();
                    int count = countSpinner.getSelectedItemPosition() + 1;
                    List<int[]> selectedTimes = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        selectedTimes.add(slotTimes.get(i));
                    }
                    SelfieReminderScheduler.saveConfig(act, notifOn, selectedTimes);
                    if (notifOn && Build.VERSION.SDK_INT >= 33
                            && act.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED) {
                        act.getSharedPreferences(SelfieReminderScheduler.PREFS_NAME, MODE_PRIVATE).edit()
                            .putBoolean(SelfieReminderScheduler.KEY_PERM_ASKED, true).apply();
                        act.requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_POST_NOTIF);
                    }
                    Toast.makeText(act,
                        "Selfie reminders: " + SelfieReminderScheduler.summarize(act, notifOn, selectedTimes),
                        Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        MainActivity cur = sInstance.get();
        if (cur == this) {
            sInstance.clear();
        }
    }

    public static void openMemoryDialog(String title, int month, int day, int mood, String prefill) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            float density = act.getResources().getDisplayMetrics().density;
            int padH = Math.round(20 * density);
            int padV = Math.round(10 * density);

            android.content.Context dctx = dialogCtx(act);
            LinearLayout container = new LinearLayout(dctx);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(padH, padV, padH, 0);

            TextView moodLabel = new TextView(dctx);
            moodLabel.setText("Mood");
            moodLabel.setPadding(0, 0, 0, Math.round(4 * density));
            container.addView(moodLabel);

            String[] moodItems = new String[] { "1 / 5", "2 / 5", "3 / 5", "4 / 5", "5 / 5" };
            final Spinner moodSpinner = new Spinner(dctx);
            moodSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, moodItems));
            int mIdx = Math.max(0, Math.min(4, mood - 1));
            moodSpinner.setSelection(mIdx);
            container.addView(moodSpinner);

            TextView noteLabel = new TextView(dctx);
            noteLabel.setText("Memory");
            noteLabel.setPadding(0, Math.round(12 * density), 0, Math.round(4 * density));
            container.addView(noteLabel);

            final EditText input = new EditText(dctx);
            input.setHint("Write what happened today...");
            input.setInputType(
                InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            );
            input.setMinLines(3);
            input.setMaxLines(6);
            if (prefill != null && !prefill.isEmpty()) {
                input.setText(prefill);
                input.setSelection(prefill.length());
            }
            container.addView(input);

            AlertDialog dialog = new AlertDialog.Builder(dctx)
                .setTitle(title == null || title.isEmpty() ? "Daily Memory" : title)
                .setView(container)
                .setPositiveButton("Save", (d, which) -> {
                    String text = input.getText().toString().trim();
                    if (!text.isEmpty() && act.mView != null) {
                        int selMood = moodSpinner.getSelectedItemPosition() + 1;
                        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
                        byte[] payload = new byte[3 + utf8.length];
                        payload[0] = (byte) (month & 0xFF);
                        payload[1] = (byte) (day & 0xFF);
                        payload[2] = (byte) (selMood & 0xFF);
                        System.arraycopy(utf8, 0, payload, 3, utf8.length);
                        act.mView.postEvent(EV_SAVE_MEMORY, payload);
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();

            Window w = dialog.getWindow();
            if (w != null) {
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            dialog.show();
            input.requestFocus();
        });
    }

    public static void confirmDeleteMemory(int month, int day, String label) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            String msg = (label == null || label.isEmpty())
                ? "Delete this memory?"
                : "Delete memory for " + label + "?";
            new AlertDialog.Builder(dialogCtx(act))
                .setTitle("Delete Memory")
                .setMessage(msg)
                .setPositiveButton("Delete", (d, which) -> {
                    if (act.mView != null) {
                        byte[] payload = new byte[] { (byte) (month & 0xFF), (byte) (day & 0xFF) };
                        act.mView.postEvent(EV_DELETE_MEMORY, payload);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    public static void openPhotoPicker(int tlId, int month, int day, boolean frontCam, String tlName) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            act.mPendingTlId = tlId;
            act.mPendingMonth = month;
            act.mPendingDay = day;
            String camLabel = frontCam ? "Take selfie (front camera)" : "Take photo (rear camera)";
            CharSequence[] options = new CharSequence[] {
                camLabel,
                "Choose from gallery"
            };
            String safeName = (tlName == null || tlName.isEmpty()) ? "Daily Selfie" : tlName;
            new AlertDialog.Builder(dialogCtx(act))
                .setTitle(safeName + " · " + MONTH_SHORT[Math.max(1, Math.min(12, month))] + " " + day)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        act.launchCamera(frontCam);
                    } else {
                        act.launchGallery();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    private void launchCamera(boolean frontCam) {
        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (frontCam) {
            cam.putExtra("android.intent.extras.CAMERA_FACING", 1);
            cam.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
            cam.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        } else {
            cam.putExtra("android.intent.extras.CAMERA_FACING", 0);
            cam.putExtra("android.intent.extras.LENS_FACING_FRONT", 0);
            cam.putExtra("android.intent.extra.USE_FRONT_CAMERA", false);
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, "p2027_pending_" + System.currentTimeMillis() + ".jpg");
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Yearbook2027");
                mPendingCameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (mPendingCameraUri != null) {
                    cam.putExtra(MediaStore.EXTRA_OUTPUT, mPendingCameraUri);
                    cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
            startActivityForResult(cam, REQ_TAKE_PHOTO);
        } catch (Throwable ignored) {
            cleanupPendingCameraUri();
            launchGallery();
        }
    }

    private void cleanupPendingCameraUri() {
        if (mPendingCameraUri != null) {
            try {
                getContentResolver().delete(mPendingCameraUri, null, null);
            } catch (Throwable ignored) {
            }
            mPendingCameraUri = null;
        }
    }

    private void launchGallery() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(intent, "Choose from gallery"), REQ_PICK_PHOTO);
    }

    public static void deletePhoto(int tlId, int month, int day) {
        android.content.Context ctx = appContext();
        if (ctx == null) return;
        String name = String.format(Locale.US, "2027-%02d-%02d.jpg", month, day);
        File filesDir = ctx.getFilesDir();
        File full = tlId <= 0
            ? new File(new File(filesDir, "selfies/full"), name)
            : new File(new File(filesDir, "timelapses/" + tlId + "/full"), name);
        File thumb = tlId <= 0
            ? new File(new File(filesDir, "selfies/thumb"), name)
            : new File(new File(filesDir, "timelapses/" + tlId + "/thumb"), name);
        if (full.exists()) { //noinspection ResultOfMethodCallIgnored
            full.delete();
        }
        if (thumb.exists()) { //noinspection ResultOfMethodCallIgnored
            thumb.delete();
        }
        if (tlId <= 0) {
            File legacy = new File(new File(filesDir, "photos"), name);
            if (legacy.exists()) { //noinspection ResultOfMethodCallIgnored
                legacy.delete();
            }
        }
    }

    public static void setTlOnboardDone(boolean done) {
        android.content.Context ctx = appContext();
        if (ctx == null) return;
        ctx.getSharedPreferences("yearbook2027", MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TL_ONBOARD_DONE, done)
            .apply();
    }

    public static void saveTimelapses(String data) {
        android.content.Context ctx = appContext();
        if (ctx == null) return;
        ctx.getSharedPreferences("yearbook2027", MODE_PRIVATE)
            .edit()
            .putString(KEY_TIMELAPSES, data == null ? "" : data)
            .apply();
    }

    public static void openTimelapseDialog() {
        openTextDialog("New Timelapse", "e.g. Gym Progress, Plant Growth...", "Create", "", text -> {
            MainActivity act = sInstance.get();
            if (act == null || act.mView == null) return;
            act.mView.postEvent(EV_ADD_TIMELAPSE, text.getBytes(StandardCharsets.UTF_8));
        });
    }

    public static void openEditTimelapseDialog(int tlId, String currentName) {
        openTextDialog("Rename Timelapse", "Timelapse name", "Save", currentName, text -> {
            MainActivity act = sInstance.get();
            if (act == null || act.mView == null) return;
            byte[] tb = text.getBytes(StandardCharsets.UTF_8);
            byte[] payload = new byte[2 + tb.length];
            payload[0] = (byte) (tlId & 0xFF);
            payload[1] = (byte) ((tlId >> 8) & 0xFF);
            System.arraycopy(tb, 0, payload, 2, tb.length);
            act.mView.postEvent(EV_EDIT_TIMELAPSE, payload);
        });
    }

    public static void confirmDeleteTimelapse(int tlId, String name) {
        MainActivity act = sInstance.get();
        if (act == null || act.mView == null) return;
        act.runOnUiThread(() -> new AlertDialog.Builder(dialogCtx(act))
            .setTitle("Delete timelapse?")
            .setMessage("Delete \"" + name + "\" and all its saved photos?")
            .setPositiveButton("Delete", (d, w) -> {
                if (tlId > 0) {
                    final File tlDir = new File(new File(act.getFilesDir(), "timelapses"), String.valueOf(tlId));
                    new Thread(() -> act.deleteDirRecursive(tlDir), "yearbook-tl-delete").start();
                }
                byte[] payload = new byte[] { (byte) (tlId & 0xFF), (byte) ((tlId >> 8) & 0xFF) };
                if (act.mView != null) {
                    act.mView.postEvent(EV_DELETE_TIMELAPSE, payload);
                }
            })
            .setNegativeButton("Cancel", null)
            .show());
    }

    private static void putLongLe(byte[] dst, int offset, long val) {
        for (int i = 0; i < 8; i++) {
            dst[offset + i] = (byte) ((val >> (8 * i)) & 0xFFL);
        }
    }

    private static void openTextDialog(
        String title, String hint, String positiveLabel, String initial,
        java.util.function.Consumer<String> onSubmit
    ) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        act.runOnUiThread(() -> {
            android.content.Context dctx = dialogCtx(act);
            final EditText input = new EditText(dctx);
            input.setHint(hint);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setSingleLine(true);
            if (initial != null && !initial.isEmpty()) {
                input.setText(initial);
                input.setSelection(initial.length());
            }

            FrameLayout wrap = new FrameLayout(dctx);
            int padH = Math.round(20 * act.getResources().getDisplayMetrics().density);
            int padV = Math.round(8 * act.getResources().getDisplayMetrics().density);
            wrap.setPadding(padH, padV, padH, 0);
            wrap.addView(input);

            AlertDialog dialog = new AlertDialog.Builder(dctx)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton(positiveLabel, (d, which) -> {
                    String text = input.getText().toString().trim();
                    if (!text.isEmpty() && act.mView != null) {
                        onSubmit.accept(text);
                    }
                })
                .setNegativeButton("Cancel", null)
                .create();

            Window w = dialog.getWindow();
            if (w != null) {
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            dialog.show();
            input.requestFocus();
        });
    }

    public static void openGoalDialog(boolean isIck, String prefill) {
        String title = isIck ? "New 2027 Ick" : "New 2027 Goal";
        String hint = isIck ? "Write a habit to leave behind..." : "Write your 2027 goal...";
        openTextDialog(title, hint, "Add", prefill, text -> {
            MainActivity act = sInstance.get();
            if (act == null || act.mView == null) return;
            byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
            byte[] payload = new byte[1 + utf8.length];
            payload[0] = (byte) (isIck ? 1 : 0);
            System.arraycopy(utf8, 0, payload, 1, utf8.length);
            act.mView.postEvent(EV_ADD_GOAL, payload);
        });
    }

    public static void openEditGoalDialog(boolean isIck, long id, String currentTitle) {
        String title = isIck ? "Edit Ick" : "Edit Goal";
        String hint = isIck ? "Update your ick..." : "Update your goal...";
        openTextDialog(title, hint, "Save", currentTitle, text -> {
            MainActivity act = sInstance.get();
            if (act == null || act.mView == null) return;
            byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
            byte[] payload = new byte[9 + utf8.length];
            payload[0] = (byte) (isIck ? 1 : 0);
            putLongLe(payload, 1, id);
            System.arraycopy(utf8, 0, payload, 9, utf8.length);
            act.mView.postEvent(EV_EDIT_GOAL, payload);
        });
    }

    public static void confirmDeleteGoal(boolean isIck, long id, String title) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        String noun = isIck ? "Ick" : "Goal";
        String nounLower = isIck ? "ick" : "goal";
        act.runOnUiThread(() -> {
            String msg = (title == null || title.isEmpty())
                ? "Are you sure you want to delete this " + nounLower + "?"
                : "Delete \"" + title + "\"?";
            new AlertDialog.Builder(dialogCtx(act))
                .setTitle("Delete " + noun)
                .setMessage(msg)
                .setPositiveButton("Delete", (d, which) -> {
                    if (act.mView != null) {
                        byte[] payload = new byte[9];
                        payload[0] = (byte) (isIck ? 1 : 0);
                        putLongLe(payload, 1, id);
                        act.mView.postEvent(EV_DELETE_GOAL, payload);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    private File photoDir() {
        File dir = new File(getFilesDir(), "photos");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File photoFile(int month, int day) {
        String name = String.format(Locale.US, "2027-%02d-%02d.jpg", month, day);
        return new File(photoDir(), name);
    }

    private File selfieFullDir() {
        File dir = new File(new File(getFilesDir(), "selfies"), "full");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File selfieThumbDir() {
        File dir = new File(new File(getFilesDir(), "selfies"), "thumb");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File tlRootDir(int tlId) {
        File base = new File(getFilesDir(), "timelapses");
        File dir = new File(base, String.valueOf(tlId));
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File tlFullDir(int tlId) {
        if (tlId <= 0) return selfieFullDir();
        File dir = new File(tlRootDir(tlId), "full");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File tlThumbDir(int tlId) {
        if (tlId <= 0) return selfieThumbDir();
        File dir = new File(tlRootDir(tlId), "thumb");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private File tlFullFile(int tlId, int month, int day) {
        return new File(tlFullDir(tlId), String.format(Locale.US, "2027-%02d-%02d.jpg", month, day));
    }

    private File tlThumbFile(int tlId, int month, int day) {
        return new File(tlThumbDir(tlId), String.format(Locale.US, "2027-%02d-%02d.jpg", month, day));
    }

    private void deleteDirRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteDirRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private List<File> listAllPhotoFullFiles(int tlId, int monthFilter) {
        List<File> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        File[] fulls = tlFullDir(tlId).listFiles();
        if (fulls != null) {
            for (File f : fulls) {
                if (matchesSelfieName(f.getName(), monthFilter)) {
                    out.add(f);
                    seen.add(f.getName());
                }
            }
        }
        if (tlId <= 0) {
            File[] legacy = photoDir().listFiles();
            if (legacy != null) {
                for (File f : legacy) {
                    if (matchesSelfieName(f.getName(), monthFilter) && !seen.contains(f.getName())) {
                        out.add(f);
                    }
                }
            }
        }
        Collections.sort(out, (a, b) -> a.getName().compareTo(b.getName()));
        return out;
    }

    private static boolean matchesSelfieName(String name, int monthFilter) {
        if (!name.startsWith("2027-") || !name.endsWith(".jpg") || name.length() != 14) return false;
        if (monthFilter <= 0) return true;
        try {
            int m = Integer.parseInt(name.substring(5, 7));
            return m == monthFilter;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) {
            if (requestCode == REQ_TAKE_PHOTO) cleanupPendingCameraUri();
            return;
        }
        if (requestCode == REQ_IMPORT_DB && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            handleImportUri(uri);
            return;
        }
        final int tlId = mPendingTlId;
        final int month = mPendingMonth;
        final int day = mPendingDay;
        if (requestCode == REQ_PICK_PHOTO && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            new Thread(() -> handlePickedUri(uri, tlId, month, day), "yearbook-photo-import").start();
        } else if (requestCode == REQ_TAKE_PHOTO) {
            if (mPendingCameraUri != null) {
                final Uri camUri = mPendingCameraUri;
                mPendingCameraUri = null;
                new Thread(() -> {
                    handlePickedUri(camUri, tlId, month, day);
                    try {
                        getContentResolver().delete(camUri, null, null);
                    } catch (Throwable ignored) {
                    }
                }, "yearbook-photo-capture").start();
            } else if (data != null && data.getExtras() != null) {
                Object obj = data.getExtras().get("data");
                if (obj instanceof Bitmap) {
                    Bitmap bmp = (Bitmap) obj;
                    new Thread(() -> handleCapturedBitmap(bmp, tlId, month, day), "yearbook-photo-capture").start();
                }
            }
        }
    }

    private static boolean writeJpegAtomic(File dst, Bitmap bmp, int quality) {
        File tmp = new File(dst.getParentFile(), dst.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            if (!bmp.compress(Bitmap.CompressFormat.JPEG, quality, fos)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            fos.flush();
        } catch (Throwable ignored) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (tmp.renameTo(dst)) return true;
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        return false;
    }

    private void saveSelfieDual(Bitmap raw, int tlId, int month, int day) {
        Bitmap full = scaleDown(raw, FULL_MAX, FULL_MAX);
        Bitmap thumb = scaleDown(full, MAX_W, MAX_H);
        boolean ok = writeJpegAtomic(tlFullFile(tlId, month, day), full, 86)
            && writeJpegAtomic(tlThumbFile(tlId, month, day), thumb, 82);
        if (ok) {
            postBitmapToBlood(tlId, month, day, thumb);
        } else {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, "Could not save photo to storage", Toast.LENGTH_LONG).show();
                }
            });
        }
        if (thumb != full) thumb.recycle();
        if (full != raw) full.recycle();
    }

    private void handleCapturedBitmap(Bitmap raw, int tlId, int month, int day) {
        try {
            saveSelfieDual(raw, tlId, month, day);
        } catch (Throwable ignored) {
        }
    }

    private void handlePickedUri(Uri uri, int tlId, int month, int day) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;

            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > FULL_MAX * 2) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) return;

            Bitmap oriented = applyExifOrientation(uri, decoded);
            saveSelfieDual(oriented, tlId, month, day);
            if (oriented != decoded) oriented.recycle();
            decoded.recycle();
        } catch (Throwable e) {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, "Could not load photo: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private Bitmap applyExifOrientation(Uri uri, Bitmap src) {
        int rotation = 0;
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is != null) {
                ExifInterface exif = new ExifInterface(is);
                int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                switch (orientation) {
                    case ExifInterface.ORIENTATION_ROTATE_90:  rotation = 90;  break;
                    case ExifInterface.ORIENTATION_ROTATE_180: rotation = 180; break;
                    case ExifInterface.ORIENTATION_ROTATE_270: rotation = 270; break;
                    default: break;
                }
            }
        } catch (Throwable ignored) {
        }
        if (rotation == 0) return src;
        Matrix m = new Matrix();
        m.postRotate(rotation);
        return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
    }

    public static void requestPhotoDates(int tlId) {
        MainActivity act = sInstance.get();
        if (act == null || act.mView == null) return;
        new Thread(() -> act.loadPhotoDates(tlId), "yearbook-photo-dates").start();
    }

    private void loadPhotoDates(int tlId) {
        if (mView == null) return;
        Set<Integer> keys = new HashSet<>();
        collectPhotoDates(tlThumbDir(tlId), keys);
        collectPhotoDates(tlFullDir(tlId), keys);
        if (tlId <= 0) {
            collectPhotoDates(photoDir(), keys);
        }
        byte[] payload = new byte[2 + keys.size() * 2];
        payload[0] = (byte) (tlId & 0xFF);
        payload[1] = (byte) ((tlId >> 8) & 0xFF);
        int idx = 2;
        for (int key : keys) {
            payload[idx++] = (byte) ((key / 100) & 0xFF);
            payload[idx++] = (byte) ((key % 100) & 0xFF);
        }
        mView.postEvent(EV_PHOTO_DATES, payload);
    }

    private static void collectPhotoDates(File dir, Set<Integer> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if (!matchesSelfieName(name, 0) || f.length() <= 0) continue;
            try {
                int month = Integer.parseInt(name.substring(5, 7));
                int day = Integer.parseInt(name.substring(8, 10));
                out.add(month * 100 + day);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void requestPhoto(int tlId, int month, int day) {
        MainActivity act = sInstance.get();
        if (act == null || act.mView == null) return;
        new Thread(() -> {
            File thumb = act.tlThumbFile(tlId, month, day);
            if (!act.loadThumbFile(tlId, thumb)
                    && !act.loadThumbFile(tlId, act.tlFullFile(tlId, month, day))
                    && tlId <= 0) {
                act.loadThumbFile(tlId, act.photoFile(month, day));
            }
        }, "yearbook-photo-load").start();
    }

    private boolean loadThumbFile(int tlId, File f) {
        String name = f.getName();
        if (!matchesSelfieName(name, 0)) return false;
        try {
            int month = Integer.parseInt(name.substring(5, 7));
            int day = Integer.parseInt(name.substring(8, 10));
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bmp == null) return false;
            Bitmap scaled = scaleDown(bmp, MAX_W, MAX_H);
            if (scaled != bmp) bmp.recycle();
            postBitmapToBlood(tlId, month, day, scaled);
            scaled.recycle();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void shareUri(Uri uri, String mime, String chooserTitle) {
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType(mime);
        share.putExtra(Intent.EXTRA_STREAM, uri);
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(share, chooserTitle));
    }

    // ── Data & Backup (delegated to BackupManager) ────────────────────────────

    private void openImportDatabaseDialog(Runnable onStartPicker) {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(dialogCtx(this))
            .setTitle("Import backup")
            .setMessage("Choose a Yearbook 2027 backup file (.zip, .json, or .p27v5). This will replace your current goals, icks, memories, timelapses, and settings.")
            .setPositiveButton("Choose file", (d, w) -> {
                if (onStartPicker != null) onStartPicker.run();
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/json",
                    "text/plain",
                    "application/octet-stream"
                });
                startActivityForResult(intent, REQ_IMPORT_DB);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void handleImportUri(Uri uri) {
        AlertDialog prog = new AlertDialog.Builder(dialogCtx(this))
            .setTitle("Importing backup")
            .setMessage("Restoring your data and photos...")
            .setCancelable(false)
            .create();
        prog.show();

        new Thread(() -> {
            try {
                BackupManager.ImportResult res = BackupManager.importBackup(this, uri);
                BackupManager.SnapshotMeta meta = res.meta;
                saveSnapshot(res.snapshot.getBytes(StandardCharsets.UTF_8));
                getSharedPreferences("yearbook2027", MODE_PRIVATE).edit()
                    .putString("country", meta.countryCode)
                    .putInt("weekend", meta.weekendIndex())
                    .putInt("weekStart", meta.weekStartIndex())
                    .putBoolean(KEY_TL_ONBOARD_DONE, meta.onboardDone)
                    .putString(KEY_TIMELAPSES, meta.timelapsesPayload())
                    .apply();

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    if (mView != null) {
                        // Blood sets pending_request_tl_dates = true, so photo dates reload once.
                        mView.postEvent(EV_IMPORT_SNAPSHOT, res.snapshot.getBytes(StandardCharsets.UTF_8));
                    }
                    fetchOrLoadHolidays(meta.countryCode);

                    StringBuilder summary = new StringBuilder();
                    summary.append("Goals: ").append(meta.goalCount).append("\n");
                    summary.append("Icks: ").append(meta.ickCount).append("\n");
                    summary.append("Memories: ").append(meta.memCount).append("\n");
                    summary.append("Timelapses: ").append(meta.tlCount);
                    if (res.photosRestored > 0) summary.append("\nPhotos restored: ").append(res.photosRestored);
                    if (res.holidaysRestored > 0) summary.append("\nHoliday caches: ").append(res.holidaysRestored);
                    if (res.remindersRestored) summary.append("\nReminders: restored");

                    new AlertDialog.Builder(dialogCtx(this))
                        .setTitle("Import complete!")
                        .setMessage(summary.toString())
                        .setPositiveButton("Done", null)
                        .show();
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }, "yearbook-db-import").start();
    }

    private void openExportDatabaseDialog(String snapshot) {
        if (isFinishing() || isDestroyed()) return;
        String[] options = new String[] {
            "JSON (goals, icks, memories, settings)",
            "Snapshot (.p27v5 raw format)",
            "Full backup ZIP (data + all photos)"
        };
        new AlertDialog.Builder(dialogCtx(this))
            .setTitle("Export database")
            .setItems(options, (d, which) -> exportDatabase(which, snapshot == null ? "" : snapshot))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void exportDatabase(int mode, String snapshot) {
        AlertDialog prog = new AlertDialog.Builder(dialogCtx(this))
            .setTitle("Exporting database")
            .setMessage(mode == 2 ? "Bundling data and photos..." : "Preparing export file...")
            .setCancelable(false)
            .create();
        prog.show();

        new Thread(() -> {
            try {
                BackupManager.ExportResult res = BackupManager.exportDatabase(this, mode, snapshot);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    if (res.savedUri != null) {
                        new AlertDialog.Builder(dialogCtx(this))
                            .setTitle("Export ready!")
                            .setMessage("Saved to Downloads/Yearbook2027/" + res.fileName)
                            .setPositiveButton("Share", (d, w) -> shareUri(res.savedUri, res.mime, "Share Yearbook 2027 export"))
                            .setNegativeButton("Done", null)
                            .show();
                    } else if (res.fallbackPath != null) {
                        new AlertDialog.Builder(dialogCtx(this))
                            .setTitle("Export ready!")
                            .setMessage("Saved to " + res.fallbackPath)
                            .setPositiveButton("Done", null)
                            .show();
                    } else {
                        Toast.makeText(this, "Could not save export file", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }, "yearbook-db-export").start();
    }

    static Uri saveToMediaStore(android.content.Context ctx, Uri collection, String relPath, File src, String fileName, String mime) {
        if (collection == null) return null;
        Uri uri = null;
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            if (Build.VERSION.SDK_INT >= 29) {
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, relPath);
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            }
            uri = ctx.getContentResolver().insert(collection, cv);
            if (uri == null) return null;
            try (java.io.FileInputStream fis = new java.io.FileInputStream(src);
                 java.io.OutputStream os = ctx.getContentResolver().openOutputStream(uri)) {
                if (os == null) {
                    try { ctx.getContentResolver().delete(uri, null, null); } catch (Throwable ignored) {}
                    return null;
                }
                BackupManager.copyStream(fis, os, 0);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                cv.clear();
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
                ctx.getContentResolver().update(uri, cv, null, null);
            }
            return uri;
        } catch (Throwable ignored) {
            if (uri != null) {
                try { ctx.getContentResolver().delete(uri, null, null); } catch (Throwable ignored2) {}
            }
            return null;
        }
    }

    // ── Year-End & Monthly Selfie Video Exporter (MediaCodec H.264 MP4) ───────

    public static void openVideoExportDialog(int tlId, int monthFilter, String tlName) {
        MainActivity act = sInstance.get();
        if (act == null) return;
        final String safeName = (tlName == null || tlName.trim().isEmpty()) ? "Daily Selfie" : tlName.trim();
        final List<File> frames = act.listAllPhotoFullFiles(tlId, monthFilter);
        if (frames.isEmpty()) {
            act.runOnUiThread(() -> Toast.makeText(act,
                "No photos saved in " + safeName + " yet.",
                Toast.LENGTH_LONG).show());
            return;
        }
        act.runOnUiThread(() -> {
            android.content.Context dctx = dialogCtx(act);
            float density = act.getResources().getDisplayMetrics().density;
            int padH = Math.round(20 * density);
            int padV = Math.round(10 * density);

            LinearLayout box = new LinearLayout(dctx);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(padH, padV, padH, padV);

            String unit = (tlId <= 0) ? "selfie" : "photo";
            TextView info = new TextView(dctx);
            info.setText(frames.size() + " " + unit + (frames.size() == 1 ? "" : "s") + " ready to render");
            info.setPadding(0, 0, 0, Math.round(10 * density));
            box.addView(info);

            TextView aspectLbl = new TextView(dctx);
            aspectLbl.setText("Format");
            box.addView(aspectLbl);

            String[] aspectOpts = new String[] { "1:1 Square (1080×1080)", "9:16 Vertical (1080×1920)" };
            Spinner aspectSpinner = new Spinner(dctx);
            aspectSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, aspectOpts));
            box.addView(aspectSpinner);

            TextView speedLbl = new TextView(dctx);
            speedLbl.setText("Pacing");
            speedLbl.setPadding(0, Math.round(10 * density), 0, 0);
            box.addView(speedLbl);

            String[] speedOpts = new String[] { "Balanced (6 fps)", "Fast (10 fps)", "Slow (3 fps)" };
            int[] fpsVals = new int[] { 6, 10, 3 };
            Spinner speedSpinner = new Spinner(dctx);
            speedSpinner.setAdapter(new ArrayAdapter<>(dctx, android.R.layout.simple_spinner_dropdown_item, speedOpts));
            box.addView(speedSpinner);

            CheckBox stampBox = new CheckBox(dctx);
            stampBox.setText("Stamp date on each frame");
            stampBox.setChecked(true);
            box.addView(stampBox);

            CheckBox titleBox = new CheckBox(dctx);
            titleBox.setText("Include title card (1 sec)");
            titleBox.setChecked(true);
            box.addView(titleBox);

            String title = monthFilter > 0 ? (MONTH_NAMES[monthFilter] + " · " + safeName) : (safeName + " Video");
            new AlertDialog.Builder(dctx)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Export MP4", (d, w) -> {
                    boolean vertical = aspectSpinner.getSelectedItemPosition() == 1;
                    int fps = fpsVals[speedSpinner.getSelectedItemPosition()];
                    boolean stamp = stampBox.isChecked();
                    boolean titleCard = titleBox.isChecked();
                    act.startVideoExport(frames, tlId, safeName, monthFilter, vertical, fps, stamp, titleCard);
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    private void startVideoExport(List<File> frames, int tlId, String tlName, int monthFilter, boolean vertical, int fps, boolean stampDate, boolean includeTitle) {
        final AlertDialog prog = new AlertDialog.Builder(dialogCtx(this))
            .setTitle("Rendering video...")
            .setMessage("Encoding " + frames.size() + " frames (" + (vertical ? "9:16" : "1:1") + ")...")
            .setCancelable(false)
            .create();
        prog.show();

        new Thread(() -> {
            final int W = 1080;
            final int H = vertical ? 1920 : 1080;
            File tmpMp4 = new File(getCacheDir(), "p2027_export_" + System.currentTimeMillis() + ".mp4");
            MediaCodec encoder = null;
            MediaMuxer muxer = null;
            Surface inputSurface = null;
            try {
                MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                format.setInteger(MediaFormat.KEY_BIT_RATE, vertical ? 6_000_000 : 4_500_000);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);

                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                inputSurface = encoder.createInputSurface();
                encoder.start();

                muxer = new MediaMuxer(tmpMp4.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                MediaCodec.BufferInfo bufInfo = new MediaCodec.BufferInfo();
                int trackIdx = -1;
                boolean muxerStarted = false;
                long outPtsUs = 0L;
                long frameDurUs = 1_000_000L / Math.max(1, fps);

                Paint bmpP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                Paint bgP = new Paint(Paint.ANTI_ALIAS_FLAG);
                Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
                textP.setColor(Color.WHITE);
                textP.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

                if (includeTitle) {
                    String titleTxt = tlId <= 0
                        ? (monthFilter > 0 ? (MONTH_NAMES[monthFilter].toUpperCase(Locale.US) + " 2027") : "MY 2027")
                        : tlName.toUpperCase(Locale.US);
                    String subUnit = tlId <= 0 ? "daily selfies" : "photos";
                    for (int k = 0; k < fps; k++) {
                        Canvas c = inputSurface.lockCanvas(null);
                        c.drawColor(Color.parseColor("#0D1117"));
                        textP.setTextAlign(Paint.Align.CENTER);
                        float titleSize = vertical ? 104f : 92f;
                        textP.setTextSize(titleSize);
                        while (titleSize > 36f && textP.measureText(titleTxt) > W - 120f) {
                            titleSize -= 4f;
                            textP.setTextSize(titleSize);
                        }
                        c.drawText(titleTxt, W / 2f, H / 2f - 10f, textP);
                        textP.setTextSize(38f);
                        textP.setColor(Color.parseColor("#9AA5B1"));
                        c.drawText(frames.size() + " " + subUnit, W / 2f, H / 2f + 56f, textP);
                        textP.setColor(Color.WHITE);
                        textP.setTextAlign(Paint.Align.LEFT);
                        inputSurface.unlockCanvasAndPost(c);
                        long[] res = drainEncoder(encoder, muxer, bufInfo, trackIdx, muxerStarted, false, outPtsUs, frameDurUs);
                        trackIdx = (int) res[0];
                        muxerStarted = res[1] == 1L;
                        outPtsUs = res[2];
                    }
                }

                for (File f : frames) {
                    Bitmap img = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (img == null) continue;
                    Canvas c = inputSurface.lockCanvas(null);
                    c.drawColor(Color.BLACK);
                    drawCenterCrop(c, img, new RectF(0, 0, W, H), bmpP);
                    img.recycle();

                    if (stampDate && f.getName().length() == 14) {
                        int m = Integer.parseInt(f.getName().substring(5, 7));
                        int d = Integer.parseInt(f.getName().substring(8, 10));
                        String label = MONTH_SHORT[Math.max(1, Math.min(12, m))] + " " + d;
                        textP.setTextSize(36f);
                        float pillW = textP.measureText(label) + 56f;
                        bgP.setColor(Color.argb(145, 13, 17, 23));
                        float bx = 44f;
                        float by = H - (vertical ? 180f : 112f);
                        c.drawRoundRect(new RectF(bx, by, bx + pillW, by + 68f), 18f, 18f, bgP);
                        textP.setColor(Color.WHITE);
                        c.drawText(label, bx + 28f, by + 47f, textP);
                    }
                    inputSurface.unlockCanvasAndPost(c);
                    long[] res = drainEncoder(encoder, muxer, bufInfo, trackIdx, muxerStarted, false, outPtsUs, frameDurUs);
                    trackIdx = (int) res[0];
                    muxerStarted = res[1] == 1L;
                    outPtsUs = res[2];
                }

                encoder.signalEndOfInputStream();
                long[] res = drainEncoder(encoder, muxer, bufInfo, trackIdx, muxerStarted, true, outPtsUs, frameDurUs);
                muxerStarted = res[1] == 1L;

                if (muxerStarted) muxer.stop();
                muxer.release();
                muxer = null;
                encoder.stop();
                encoder.release();
                encoder = null;
                if (inputSurface != null) { inputSurface.release(); inputSurface = null; }

                String suffix = vertical ? "9x16" : "1x1";
                String safeSlug = tlName.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
                String safePrefix = tlId <= 0
                    ? "Yearbook2027"
                    : ("Yearbook2027_" + (safeSlug.isEmpty() ? ("TL" + tlId) : safeSlug));
                String outName = (monthFilter > 0
                    ? String.format(Locale.US, "%s_%s_%s_%d.mp4", safePrefix, MONTH_SHORT[monthFilter], suffix, System.currentTimeMillis())
                    : String.format(Locale.US, "%s_Year_%s_%d.mp4", safePrefix, suffix, System.currentTimeMillis()));
                Uri videoUri = saveMp4ToGallery(tmpMp4, outName);
                //noinspection ResultOfMethodCallIgnored
                tmpMp4.delete();

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    if (videoUri != null) {
                        new AlertDialog.Builder(dialogCtx(this))
                            .setTitle("Video ready!")
                            .setMessage("Saved to Movies/Yearbook2027/" + outName)
                            .setPositiveButton("Play", (d, w) -> {
                                Intent view = new Intent(Intent.ACTION_VIEW);
                                view.setDataAndType(videoUri, "video/mp4");
                                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(view);
                            })
                            .setNeutralButton("Share", (d, w) -> shareUri(videoUri, "video/mp4", "Share 2027 video"))
                            .setNegativeButton("Done", null)
                            .show();
                    } else {
                        Toast.makeText(this, "Could not save video to gallery", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Throwable e) {
                try { if (muxer != null) muxer.release(); } catch (Throwable ignored) {}
                try { if (encoder != null) encoder.release(); } catch (Throwable ignored) {}
                try { if (inputSurface != null) inputSurface.release(); } catch (Throwable ignored) {}
                //noinspection ResultOfMethodCallIgnored
                tmpMp4.delete();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (prog.isShowing()) prog.dismiss();
                    Toast.makeText(this, "Video export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }, "yearbook-video-export").start();
    }

    private static long[] drainEncoder(
        MediaCodec encoder, MediaMuxer muxer, MediaCodec.BufferInfo info,
        int trackIdx, boolean muxerStarted, boolean eos, long outPtsUs, long frameDurUs
    ) {
        final int TIMEOUT = 10_000;
        final int MAX_EOS_RETRIES = 100;
        int eosRetries = 0;
        while (true) {
            int status = encoder.dequeueOutputBuffer(info, TIMEOUT);
            if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!eos) break;
                if (++eosRetries >= MAX_EOS_RETRIES) break;
            } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                trackIdx = muxer.addTrack(encoder.getOutputFormat());
                muxer.start();
                muxerStarted = true;
            } else if (status >= 0) {
                eosRetries = 0;
                ByteBuffer buf = encoder.getOutputBuffer(status);
                if (buf != null && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                    info.presentationTimeUs = outPtsUs;
                    outPtsUs += frameDurUs;
                    buf.position(info.offset);
                    buf.limit(info.offset + info.size);
                    muxer.writeSampleData(trackIdx, buf, info);
                }
                encoder.releaseOutputBuffer(status, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        }
        return new long[] { trackIdx, muxerStarted ? 1L : 0L, outPtsUs };
    }

    private Uri saveMp4ToGallery(File mp4, String fileName) {
        return saveToMediaStore(
            this,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            Environment.DIRECTORY_MOVIES + "/Yearbook2027",
            mp4,
            fileName,
            "video/mp4"
        );
    }

    private static void drawCenterCrop(Canvas c, Bitmap src, RectF dst, Paint paint) {
        float srcRatio = (float) src.getWidth() / Math.max(1, src.getHeight());
        float dstRatio = dst.width() / Math.max(1f, dst.height());
        Rect srcRect;
        if (srcRatio > dstRatio) {
            int cropW = Math.round(src.getHeight() * dstRatio);
            int left = (src.getWidth() - cropW) / 2;
            srcRect = new Rect(left, 0, left + cropW, src.getHeight());
        } else {
            int cropH = Math.round(src.getWidth() / dstRatio);
            int top = (src.getHeight() - cropH) / 2;
            srcRect = new Rect(0, top, src.getWidth(), top + cropH);
        }
        c.drawBitmap(src, srcRect, dst, paint);
    }

    static Bitmap scaleDown(Bitmap src, int maxW, int maxH) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxW && h <= maxH) {
            return src.getConfig() == Bitmap.Config.ARGB_8888
                    ? src : src.copy(Bitmap.Config.ARGB_8888, false);
        }
        float ratio = Math.min((float) maxW / w, (float) maxH / h);
        int nw = Math.max(1, Math.round(w * ratio));
        int nh = Math.max(1, Math.round(h * ratio));
        Bitmap resized = Bitmap.createScaledBitmap(src, nw, nh, true);
        if (resized.getConfig() == Bitmap.Config.ARGB_8888) return resized;
        Bitmap argb = resized.copy(Bitmap.Config.ARGB_8888, false);
        resized.recycle();
        return argb;
    }

    private void postBitmapToBlood(int tlId, int month, int day, Bitmap bmp) {
        if (mView == null) return;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        ByteBuffer pxBuf = ByteBuffer.allocate(w * h * 4);
        bmp.copyPixelsToBuffer(pxBuf);
        byte[] rgba = pxBuf.array();

        byte[] payload = new byte[8 + rgba.length];
        payload[0] = (byte) (tlId & 0xFF);
        payload[1] = (byte) ((tlId >> 8) & 0xFF);
        payload[2] = (byte) (month & 0xFF);
        payload[3] = (byte) (day & 0xFF);
        payload[4] = (byte) (w & 0xFF);
        payload[5] = (byte) ((w >> 8) & 0xFF);
        payload[6] = (byte) (h & 0xFF);
        payload[7] = (byte) ((h >> 8) & 0xFF);
        System.arraycopy(rgba, 0, payload, 8, rgba.length);
        mView.postEvent(EV_PHOTO_LOADED, payload);
    }
}
