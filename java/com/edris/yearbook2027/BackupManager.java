package com.edris.yearbook2027;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class BackupManager {
    private static final long MAX_SNAPSHOT_BYTES = 1L * 1024L * 1024L;
    private static final long MAX_JSON_BYTES = 2L * 1024L * 1024L;
    private static final long MAX_PHOTO_BYTES = 15L * 1024L * 1024L;
    private static final long MAX_HOLIDAY_BYTES = 256L * 1024L;
    private static final int THUMB_MAX_W = 240;
    private static final int THUMB_MAX_H = 180;

    static final class SnapshotMeta {
        int selMonth = 1;
        int selDay = 1;
        boolean darkMode = false;
        int nextGoalId = 1;
        String countryCode = "EG";
        String countryName = "";
        String weekendMode = "FS";
        boolean weekStartMonday = false;
        int nextIckId = 1;
        int activeTlId = 0;
        int nextTlId = 1;
        boolean onboardDone = false;
        int goalCount = 0;
        int ickCount = 0;
        int memCount = 0;
        int tlCount = 0;
        final StringBuilder tlLines = new StringBuilder();

        int weekendIndex() {
            return "SS".equals(weekendMode) ? 1 : ("S".equals(weekendMode) ? 2 : 0);
        }

        int weekStartIndex() {
            return weekStartMonday ? 1 : 0;
        }

        String timelapsesPayload() {
            return activeTlId + "," + nextTlId + "\n" + tlLines.toString();
        }
    }

    static final class ExportResult {
        final String fileName;
        final String mime;
        final Uri savedUri;
        final String fallbackPath;

        ExportResult(String fileName, String mime, Uri savedUri, String fallbackPath) {
            this.fileName = fileName;
            this.mime = mime;
            this.savedUri = savedUri;
            this.fallbackPath = fallbackPath;
        }
    }

    static final class ImportResult {
        final String snapshot;
        final SnapshotMeta meta;
        final int photosRestored;
        final int holidaysRestored;
        final boolean remindersRestored;

        ImportResult(String snapshot, SnapshotMeta meta, int photosRestored, int holidaysRestored, boolean remindersRestored) {
            this.snapshot = snapshot;
            this.meta = meta;
            this.photosRestored = photosRestored;
            this.holidaysRestored = holidaysRestored;
            this.remindersRestored = remindersRestored;
        }
    }

    private BackupManager() {}

    static long copyStream(InputStream is, OutputStream os, long maxBytes) throws IOException {
        byte[] buf = new byte[16384];
        long total = 0;
        int n;
        while ((n = is.read(buf)) > 0) {
            total += n;
            if (maxBytes > 0 && total > maxBytes) {
                throw new IOException("Backup file entry exceeds maximum allowed size.");
            }
            os.write(buf, 0, n);
        }
        return total;
    }

    static void copyStreamToFile(InputStream is, File dst, long maxBytes) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        try (FileOutputStream fos = new FileOutputStream(dst)) {
            copyStream(is, fos, maxBytes);
        }
    }

    static ExportResult exportDatabase(Context ctx, int mode, String snapshot) throws Exception {
        String safeSnap = snapshot == null ? "" : snapshot;
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        Map<String, File> photos = collectExportPhotos(ctx);
        List<File> holidayFiles = collectHolidayCacheFiles(ctx);
        String jsonText = buildExportJson(ctx, safeSnap, photos, holidayFiles);

        String fileName;
        String mime;
        File tmpFile;
        if (mode == 0) {
            fileName = "Yearbook2027_Export_" + stamp + ".json";
            mime = "application/json";
            tmpFile = new File(ctx.getCacheDir(), fileName);
            try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                fos.write(jsonText.getBytes(StandardCharsets.UTF_8));
            }
        } else if (mode == 1) {
            fileName = "Yearbook2027_Snapshot_" + stamp + ".p27v5";
            mime = "text/plain";
            tmpFile = new File(ctx.getCacheDir(), fileName);
            try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                fos.write(safeSnap.getBytes(StandardCharsets.UTF_8));
            }
        } else {
            fileName = "Yearbook2027_Backup_" + stamp + ".zip";
            mime = "application/zip";
            tmpFile = new File(ctx.getCacheDir(), fileName);
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmpFile))) {
                writeZipBytes(zos, "database.json", jsonText.getBytes(StandardCharsets.UTF_8));
                writeZipBytes(zos, "snapshot.p27v5", safeSnap.getBytes(StandardCharsets.UTF_8));
                for (Map.Entry<String, File> entry : photos.entrySet()) {
                    writeZipFile(zos, entry.getKey(), entry.getValue());
                }
                for (File hf : holidayFiles) {
                    writeZipFile(zos, "holidays/" + hf.getName(), hf);
                }
            }
        }

        try {
            Uri savedUri = MainActivity.saveToMediaStore(
                ctx,
                Build.VERSION.SDK_INT >= 29 ? MediaStore.Downloads.EXTERNAL_CONTENT_URI : null,
                Environment.DIRECTORY_DOWNLOADS + "/Yearbook2027",
                tmpFile,
                fileName,
                mime
            );
            String fallbackPath = null;
            if (savedUri == null && Build.VERSION.SDK_INT < 29) {
                File extBase = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (extBase != null) {
                    File dst = new File(new File(extBase, "Yearbook2027"), fileName);
                    try (FileInputStream fis = new FileInputStream(tmpFile)) {
                        copyStreamToFile(fis, dst, 0);
                    }
                    fallbackPath = dst.getAbsolutePath();
                }
            }
            return new ExportResult(fileName, mime, savedUri, fallbackPath);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
        }
    }

    static ImportResult importBackup(Context ctx, Uri uri) throws Exception {
        byte[] magic = new byte[4];
        int magicLen = 0;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IllegalStateException("Could not open selected file");
            while (magicLen < 4) {
                int n = is.read(magic, magicLen, 4 - magicLen);
                if (n <= 0) break;
                magicLen += n;
            }
        }
        boolean isZip = magicLen == 4
            && magic[0] == 'P' && magic[1] == 'K' && magic[2] == 3 && magic[3] == 4;

        String snapshotText = null;
        String jsonText = null;
        int photosRestored = 0;
        int holidaysRestored = 0;
        File stageDir = null;

        try {
            if (isZip) {
                // Stage all extracted entries first so invalid/corrupt backups never touch live photos.
                stageDir = new File(ctx.getCacheDir(), "import_stage_" + System.currentTimeMillis());
                List<String[]> stagedPhotos = new ArrayList<>();
                List<String> stagedHolidays = new ArrayList<>();

                try (InputStream rawIn = ctx.getContentResolver().openInputStream(uri);
                     ZipInputStream zis = new ZipInputStream(rawIn)) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.isDirectory()) continue;
                        String name = entry.getName();
                        if (!isSafeZipPath(name)) continue;

                        if ("snapshot.p27v5".equals(name)) {
                            snapshotText = readStreamUtf8(zis, MAX_SNAPSHOT_BYTES);
                        } else if ("database.json".equals(name)) {
                            jsonText = readStreamUtf8(zis, MAX_JSON_BYTES);
                        } else if (name.startsWith("photos/daily_selfie/") && name.endsWith(".jpg")) {
                            String base = name.substring("photos/daily_selfie/".length());
                            if (isValidPhotoFilename(base)) {
                                File staged = new File(stageDir, name);
                                copyStreamToFile(zis, staged, MAX_PHOTO_BYTES);
                                stagedPhotos.add(new String[] { "daily", "", base, staged.getAbsolutePath() });
                            }
                        } else if (name.startsWith("photos/legacy/") && name.endsWith(".jpg")) {
                            String base = name.substring("photos/legacy/".length());
                            if (isValidPhotoFilename(base)) {
                                File staged = new File(stageDir, name);
                                copyStreamToFile(zis, staged, MAX_PHOTO_BYTES);
                                stagedPhotos.add(new String[] { "legacy", "", base, staged.getAbsolutePath() });
                            }
                        } else if (name.startsWith("photos/timelapses/") && name.endsWith(".jpg")) {
                            String rest = name.substring("photos/timelapses/".length());
                            int slash = rest.indexOf('/');
                            if (slash > 0 && slash == rest.lastIndexOf('/')) {
                                String idStr = rest.substring(0, slash);
                                String base = rest.substring(slash + 1);
                                int tlId = parseIntSafe(idStr, -1);
                                if (tlId > 0 && isValidPhotoFilename(base)) {
                                    File staged = new File(stageDir, name);
                                    copyStreamToFile(zis, staged, MAX_PHOTO_BYTES);
                                    stagedPhotos.add(new String[] { "tl", String.valueOf(tlId), base, staged.getAbsolutePath() });
                                }
                            }
                        } else if (name.startsWith("holidays/") && name.endsWith(".txt")) {
                            String base = name.substring("holidays/".length());
                            if (base.matches("2027-[A-Z]{2}\\.txt")) {
                                File staged = new File(stageDir, name);
                                copyStreamToFile(zis, staged, MAX_HOLIDAY_BYTES);
                                stagedHolidays.add(base);
                            }
                        }
                        zis.closeEntry();
                    }
                }

                // Validate metadata BEFORE committing any staged files to app storage.
                snapshotText = resolveSnapshot(snapshotText, jsonText);

                File filesDir = ctx.getFilesDir();
                for (String[] item : stagedPhotos) {
                    String kind = item[0];
                    String base = item[2];
                    File staged = new File(item[3]);
                    File fullDst;
                    File thumbDst;
                    if ("daily".equals(kind)) {
                        fullDst = new File(new File(filesDir, "selfies/full"), base);
                        thumbDst = new File(new File(filesDir, "selfies/thumb"), base);
                    } else if ("legacy".equals(kind)) {
                        fullDst = new File(new File(filesDir, "photos"), base);
                        thumbDst = new File(new File(filesDir, "selfies/thumb"), base);
                    } else {
                        String tlId = item[1];
                        fullDst = new File(new File(filesDir, "timelapses/" + tlId + "/full"), base);
                        thumbDst = new File(new File(filesDir, "timelapses/" + tlId + "/thumb"), base);
                    }
                    try (FileInputStream fis = new FileInputStream(staged)) {
                        copyStreamToFile(fis, fullDst, MAX_PHOTO_BYTES);
                    }
                    if (!"legacy".equals(kind) || !thumbDst.exists()) {
                        regenThumbnail(fullDst, thumbDst);
                    }
                    photosRestored++;
                }

                for (String base : stagedHolidays) {
                    File staged = new File(stageDir, "holidays/" + base);
                    File dst = new File(new File(filesDir, "holidays"), base);
                    try (FileInputStream fis = new FileInputStream(staged)) {
                        copyStreamToFile(fis, dst, MAX_HOLIDAY_BYTES);
                    }
                    holidaysRestored++;
                }
            } else {
                String content;
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is == null) throw new IllegalStateException("Could not open selected file");
                    content = readStreamUtf8(is, MAX_JSON_BYTES);
                }
                String trimmed = content.trim();
                if (trimmed.startsWith("{")) {
                    jsonText = trimmed;
                } else if (isSnapshotHeader(trimmed)) {
                    snapshotText = trimmed;
                } else {
                    throw new IllegalArgumentException("Unrecognized backup file format.");
                }
                snapshotText = resolveSnapshot(snapshotText, jsonText);
            }
        } finally {
            deleteRecursive(stageDir);
        }

        boolean remindersRestored = jsonText != null && restoreRemindersFromJson(ctx, jsonText);
        SnapshotMeta meta = parseSnapshotHeader(snapshotText);
        return new ImportResult(snapshotText, meta, photosRestored, holidaysRestored, remindersRestored);
    }

    static SnapshotMeta parseSnapshotHeader(String snapshot) {
        SnapshotMeta m = new SnapshotMeta();
        String[] lines = (snapshot == null ? "" : snapshot).split("\n");
        for (String line : lines) {
            if (isSnapshotHeader(line)) {
                String[] hdr = line.split("\\|", -1);
                if (hdr.length >= 2) {
                    String[] parts = hdr[1].split(",", -1);
                    if (parts.length >= 4) {
                        m.selMonth = parseIntSafe(parts[0], 1);
                        m.selDay = parseIntSafe(parts[1], 1);
                        m.darkMode = "1".equals(parts[2]);
                        m.nextGoalId = parseIntSafe(parts[3], 1);
                    }
                    if (parts.length >= 7) {
                        m.countryCode = parts[4].isEmpty() ? "EG" : parts[4];
                        m.weekendMode = ("SS".equals(parts[5]) || "S".equals(parts[5])) ? parts[5] : "FS";
                        m.weekStartMonday = "1".equals(parts[6]);
                    }
                    if (parts.length >= 8) {
                        m.nextIckId = parseIntSafe(parts[7], 1);
                    }
                    if (parts.length >= 10) {
                        m.activeTlId = Math.max(0, parseIntSafe(parts[8], 0));
                        m.nextTlId = Math.max(1, parseIntSafe(parts[9], 1));
                    }
                    if (parts.length >= 11) {
                        m.onboardDone = "1".equals(parts[10]);
                    }
                }
            } else if (line.startsWith("C|")) {
                String[] parts = line.split("\\|", 3);
                if (parts.length >= 3) {
                    if (!parts[1].isEmpty()) m.countryCode = parts[1];
                    m.countryName = parts[2];
                }
            } else if (line.startsWith("T|")) {
                m.tlLines.append(line).append("\n");
                m.tlCount++;
            } else if (line.startsWith("G|")) {
                m.goalCount++;
            } else if (line.startsWith("I|")) {
                m.ickCount++;
            } else if (line.startsWith("M|")) {
                m.memCount++;
            }
        }
        return m;
    }

    private static String resolveSnapshot(String snapshotText, String jsonText) throws Exception {
        if ((snapshotText == null || !isSnapshotHeader(snapshotText.trim())) && jsonText != null) {
            snapshotText = snapshotFromJson(jsonText);
        }
        if (snapshotText == null || !isSnapshotHeader(snapshotText.trim())) {
            throw new IllegalArgumentException("Backup does not contain valid Yearbook 2027 data.");
        }
        return snapshotText.trim();
    }

    private static Map<String, File> collectExportPhotos(Context ctx) {
        Map<String, File> out = new LinkedHashMap<>();
        File filesDir = ctx.getFilesDir();
        addPhotoFiles(new File(filesDir, "selfies/full"), "photos/daily_selfie/", out);
        addPhotoFiles(new File(filesDir, "photos"), "photos/legacy/", out);
        File[] tlDirs = new File(filesDir, "timelapses").listFiles();
        if (tlDirs != null) {
            Arrays.sort(tlDirs, (a, b) -> a.getName().compareTo(b.getName()));
            for (File d : tlDirs) {
                if (d.isDirectory()) {
                    addPhotoFiles(new File(d, "full"), "photos/timelapses/" + d.getName() + "/", out);
                }
            }
        }
        return out;
    }

    private static void addPhotoFiles(File dir, String prefix, Map<String, File> out) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".jpg")) {
                out.put(prefix + f.getName(), f);
            }
        }
    }

    private static List<File> collectHolidayCacheFiles(Context ctx) {
        List<File> out = new ArrayList<>();
        File[] files = new File(ctx.getFilesDir(), "holidays").listFiles();
        if (files == null) return out;
        Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".txt")) out.add(f);
        }
        return out;
    }

    static String buildExportJson(Context ctx, String snapshot, Map<String, File> photos, List<File> holidayFiles) throws Exception {
        SnapshotMeta meta = parseSnapshotHeader(snapshot);
        JSONObject root = new JSONObject();
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        root.put("format", "yearbook2027-export-v1");
        root.put("snapshot_version", "P27V5");
        root.put("exported_at", iso.format(new Date()));

        JSONObject settings = new JSONObject();
        settings.put("selected_month", meta.selMonth);
        settings.put("selected_day", meta.selDay);
        settings.put("dark_mode", meta.darkMode);
        settings.put("next_goal_id", meta.nextGoalId);
        settings.put("country_code", meta.countryCode);
        settings.put("country_name", meta.countryName);
        settings.put("weekend_mode", meta.weekendMode);
        settings.put("week_start_monday", meta.weekStartMonday);
        settings.put("next_ick_id", meta.nextIckId);
        settings.put("active_timelapse_id", meta.activeTlId);
        settings.put("next_timelapse_id", meta.nextTlId);
        settings.put("timelapse_onboarding_done", meta.onboardDone);

        JSONArray timelapses = new JSONArray();
        JSONArray goals = new JSONArray();
        JSONArray icks = new JSONArray();
        JSONArray memories = new JSONArray();

        String[] lines = (snapshot == null ? "" : snapshot).split("\n");
        for (String line : lines) {
            if (line.startsWith("T|")) {
                String[] parts = line.split("\\|", 4);
                if (parts.length >= 4) {
                    timelapses.put(new JSONObject()
                        .put("id", parseIntSafe(parts[1], 0))
                        .put("front_cam", "1".equals(parts[2]))
                        .put("name", parts[3]));
                }
            } else if (line.startsWith("G|")) {
                String[] parts = line.split("\\|", 4);
                if (parts.length >= 4) {
                    goals.put(new JSONObject()
                        .put("id", parseIntSafe(parts[1], 0))
                        .put("done", "1".equals(parts[2]))
                        .put("title", parts[3]));
                }
            } else if (line.startsWith("I|")) {
                String[] parts = line.split("\\|", 4);
                if (parts.length >= 4) {
                    icks.put(new JSONObject()
                        .put("id", parseIntSafe(parts[1], 0))
                        .put("done", "1".equals(parts[2]))
                        .put("title", parts[3]));
                }
            } else if (line.startsWith("M|")) {
                String[] parts = line.split("\\|", 5);
                if (parts.length >= 5) {
                    int m = parseIntSafe(parts[1], 1);
                    int d = parseIntSafe(parts[2], 1);
                    memories.put(new JSONObject()
                        .put("date", String.format(Locale.US, "2027-%02d-%02d", m, d))
                        .put("month", m)
                        .put("day", d)
                        .put("mood", parseIntSafe(parts[3], 3))
                        .put("text", parts[4]));
                }
            }
        }

        JSONObject reminders = new JSONObject();
        reminders.put("enabled", SelfieReminderScheduler.isEnabled(ctx));
        JSONArray remTimes = new JSONArray();
        for (int[] t : SelfieReminderScheduler.getTimes(ctx)) {
            remTimes.put(String.format(Locale.US, "%02d:%02d", t[0], t[1]));
        }
        reminders.put("times", remTimes);

        JSONArray photoList = new JSONArray();
        for (String key : photos.keySet()) photoList.put(key);

        JSONArray holidayList = new JSONArray();
        for (File hf : holidayFiles) holidayList.put("holidays/" + hf.getName());

        root.put("settings", settings);
        root.put("reminders", reminders);
        root.put("timelapses", timelapses);
        root.put("goals", goals);
        root.put("icks", icks);
        root.put("memories", memories);
        root.put("photo_count", photos.size());
        root.put("photos", photoList);
        root.put("holiday_cache_files", holidayList);
        return root.toString(2);
    }

    static String snapshotFromJson(String jsonText) throws Exception {
        JSONObject root = new JSONObject(jsonText);
        JSONObject settings = root.optJSONObject("settings");
        if (settings == null) settings = new JSONObject();

        int selMonth = Math.max(1, Math.min(12, settings.optInt("selected_month", 1)));
        int selDay = Math.max(1, Math.min(31, settings.optInt("selected_day", 1)));
        boolean dark = settings.optBoolean("dark_mode", false);
        int nextGoalId = Math.max(1, settings.optInt("next_goal_id", 1));
        String cc = sanitizePipeField(settings.optString("country_code", "EG")).replace(",", "");
        String cn = sanitizePipeField(settings.optString("country_name", ""));
        String wk = settings.optString("weekend_mode", "FS");
        if (!"SS".equals(wk) && !"S".equals(wk)) wk = "FS";
        boolean wsMon = settings.optBoolean("week_start_monday", false);
        int nextIckId = Math.max(1, settings.optInt("next_ick_id", 1));
        int activeTlId = Math.max(0, settings.optInt("active_timelapse_id", 0));
        int nextTlId = Math.max(1, settings.optInt("next_timelapse_id", 1));
        boolean obDone = settings.optBoolean("timelapse_onboarding_done", false);

        StringBuilder out = new StringBuilder();
        out.append("P27V5|")
            .append(selMonth).append(",")
            .append(selDay).append(",")
            .append(dark ? "1" : "0").append(",")
            .append(nextGoalId).append(",")
            .append(cc).append(",")
            .append(wk).append(",")
            .append(wsMon ? "1" : "0").append(",")
            .append(nextIckId).append(",")
            .append(activeTlId).append(",")
            .append(nextTlId).append(",")
            .append(obDone ? "1" : "0")
            .append("\n");
        out.append("C|").append(cc).append("|").append(cn).append("\n");

        JSONArray tls = root.optJSONArray("timelapses");
        if (tls != null) {
            for (int i = 0; i < tls.length(); i++) {
                JSONObject o = tls.optJSONObject(i);
                if (o == null) continue;
                out.append("T|")
                    .append(o.optInt("id", 0)).append("|")
                    .append(o.optBoolean("front_cam", true) ? "1" : "0").append("|")
                    .append(sanitizePipeField(o.optString("name", "")))
                    .append("\n");
            }
        }
        appendGoalArray(out, "G", root.optJSONArray("goals"));
        appendGoalArray(out, "I", root.optJSONArray("icks"));
        JSONArray memories = root.optJSONArray("memories");
        if (memories != null) {
            for (int i = 0; i < memories.length(); i++) {
                JSONObject o = memories.optJSONObject(i);
                if (o == null) continue;
                out.append("M|")
                    .append(o.optInt("month", 1)).append("|")
                    .append(o.optInt("day", 1)).append("|")
                    .append(o.optInt("mood", 3)).append("|")
                    .append(sanitizePipeField(o.optString("text", "")))
                    .append("\n");
            }
        }
        return out.toString();
    }

    private static void appendGoalArray(StringBuilder out, String prefix, JSONArray arr) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.append(prefix).append("|")
                .append(o.optInt("id", 0)).append("|")
                .append(o.optBoolean("done", false) ? "1" : "0").append("|")
                .append(sanitizePipeField(o.optString("title", "")))
                .append("\n");
        }
    }

    private static boolean restoreRemindersFromJson(Context ctx, String jsonText) {
        try {
            JSONObject root = new JSONObject(jsonText);
            JSONObject rem = root.optJSONObject("reminders");
            if (rem == null) return false;
            boolean enabled = rem.optBoolean("enabled", true);
            JSONArray timesArr = rem.optJSONArray("times");
            List<int[]> times = new ArrayList<>();
            if (timesArr != null) {
                for (int i = 0; i < timesArr.length() && i < SelfieReminderScheduler.MAX_SLOTS; i++) {
                    String t = timesArr.optString(i, "");
                    int colon = t.indexOf(':');
                    if (colon > 0) {
                        int h = Math.max(0, Math.min(23, parseIntSafe(t.substring(0, colon), 9)));
                        int m = Math.max(0, Math.min(59, parseIntSafe(t.substring(colon + 1), 0)));
                        times.add(new int[] { h, m });
                    }
                }
            }
            if (!times.isEmpty()) {
                SelfieReminderScheduler.saveConfig(ctx, enabled, times);
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isSnapshotHeader(String s) {
        return s != null && (s.startsWith("P27V5|") || s.startsWith("P27V4|") || s.startsWith("P27V3|") || s.startsWith("P27V2|"));
    }

    private static boolean isSafeZipPath(String name) {
        return name != null && !name.isEmpty() && !name.startsWith("/") && !name.contains("..") && !name.contains("\\");
    }

    private static boolean isValidPhotoFilename(String base) {
        return base != null && base.matches("2027-\\d{2}-\\d{2}\\.jpg");
    }

    private static String readStreamUtf8(InputStream is, long maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        copyStream(is, baos, maxBytes);
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private static void writeZipBytes(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private static void writeZipFile(ZipOutputStream zos, String name, File file) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        try (FileInputStream fis = new FileInputStream(file)) {
            copyStream(fis, zos, 0);
        }
        zos.closeEntry();
    }

    private static void regenThumbnail(File fullFile, File thumbFile) {
        try {
            File parent = thumbFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            Bitmap full = BitmapFactory.decodeFile(fullFile.getAbsolutePath());
            if (full == null) return;
            Bitmap thumb = MainActivity.scaleDown(full, THUMB_MAX_W, THUMB_MAX_H);
            try (FileOutputStream fos = new FileOutputStream(thumbFile)) {
                thumb.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            }
            if (thumb != full) thumb.recycle();
            full.recycle();
        } catch (Throwable ignored) {
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static String sanitizePipeField(String s) {
        if (s == null) return "";
        return s.replace("\r", "").replace("\n", " ").replace("|", "/");
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
