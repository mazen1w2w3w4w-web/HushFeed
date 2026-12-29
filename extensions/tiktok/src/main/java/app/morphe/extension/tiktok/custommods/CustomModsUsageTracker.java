/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.custommods;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaFormat;
import android.net.TrafficStats;
import android.os.Process;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import app.morphe.extension.shared.Utils;
import app.morphe.extension.tiktok.blockauthor.Reflect;
import app.morphe.extension.tiktok.feedfilter.SoundIdentity;
import app.morphe.extension.tiktok.settings.Settings;

/**
 * Tracks videos played and data consumed for TODAY ONLY.
 *
 * <p>Whenever the local calendar date changes, every record from yesterday and earlier is wiped
 * immediately. Captures actual decoder format from {@code AJMediaCodec.configure(MediaFormat)}
 * alongside selected gear metadata and {@link TrafficStats#getUidRxBytes(int)} delta per session.
 */
public final class CustomModsUsageTracker {
    static final String PREFS_NAME = "hushfeed_custom_mods_usage";
    private static final String KEY_DAY = "day";
    private static final String KEY_TOTAL_BYTES = "total_bytes";
    private static final String KEY_TOTAL_VIDEOS = "total_videos";
    private static final String KEY_BLOCKED_TODAY = "blocked_today";
    private static final String KEY_RECORDS = "records";
    private static final int MAX_RECORDS = 300;

    /** Override hook for deterministic unit tests. */
    static volatile String dayOverrideForTests;
    static volatile long rxBytesOverrideForTests = -1L;

    private static final Object LOCK = new Object();
    private static boolean loaded;
    private static String activeDay = "";
    private static long totalBytes;
    private static int totalVideos;
    private static int blockedToday;
    private static final List<VideoRecord> records = new ArrayList<>();

    // Current playing session state
    private static VideoRecord currentSession;
    private static long sessionStartRxBytes = -1L;
    private static long sessionStartMs;

    // Most recently observed real MediaFormat & selected gear metadata
    private static volatile String lastVideoMime = "";
    private static volatile int lastVideoWidth;
    private static volatile int lastVideoHeight;
    private static volatile long lastVideoBitrateKbps;
    private static volatile String lastAudioMime = "";
    private static volatile long lastAudioBitrateKbps;
    private static volatile String lastGearCodec = "";
    private static volatile int lastGearWidth;
    private static volatile int lastGearHeight;
    private static volatile long lastGearBitrateKbps;
    private static volatile long lastGearSizeBytes;
    private static volatile String lastSelectedAudioCodec = "";
    private static volatile long lastSelectedAudioKbps;

    public static final class VideoRecord {
        public String awemeId = "";
        public String time = "";
        public String author = "";
        public String caption = "";
        public String song = "";
        public String videoCodec = "Unknown";
        public String codecSource = "";
        public String audioCodec = "Unknown";
        public String resolution = "?";
        public long bitrateKbps;
        public long audioBitrateKbps;
        public long wireBytes;
        public long gearBytes;
        public long durationSec;

        JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("id", awemeId);
            obj.put("t", time);
            obj.put("a", author);
            obj.put("c", caption);
            obj.put("s", song);
            obj.put("vc", videoCodec);
            obj.put("vs", codecSource);
            obj.put("ac", audioCodec);
            obj.put("r", resolution);
            obj.put("br", bitrateKbps);
            obj.put("abr", audioBitrateKbps);
            obj.put("wb", wireBytes);
            obj.put("gb", gearBytes);
            obj.put("d", durationSec);
            return obj;
        }

        static VideoRecord fromJson(JSONObject obj) {
            VideoRecord r = new VideoRecord();
            r.awemeId = obj.optString("id", "");
            r.time = obj.optString("t", "");
            r.author = obj.optString("a", "");
            r.caption = obj.optString("c", "");
            r.song = obj.optString("s", "");
            r.videoCodec = obj.optString("vc", "Unknown");
            r.codecSource = obj.optString("vs", "");
            r.audioCodec = obj.optString("ac", "Unknown");
            r.resolution = obj.optString("r", "?");
            r.bitrateKbps = obj.optLong("br", 0);
            r.audioBitrateKbps = obj.optLong("abr", 0);
            r.wireBytes = obj.optLong("wb", 0);
            r.gearBytes = obj.optLong("gb", 0);
            r.durationSec = obj.optLong("d", 0);
            return r;
        }
    }

    public static final class TodaySnapshot {
        public final String day;
        public final int videosPlayed;
        public final int blockedCount;
        public final long totalBytes;
        public final List<VideoRecord> records;

        TodaySnapshot(String day, int videosPlayed, int blockedCount, long totalBytes, List<VideoRecord> records) {
            this.day = day;
            this.videosPlayed = videosPlayed;
            this.blockedCount = blockedCount;
            this.totalBytes = totalBytes;
            this.records = records;
        }
    }

    private CustomModsUsageTracker() {}

    static String todayKey() {
        String override = dayOverrideForTests;
        if (override != null && !override.isEmpty()) return override;
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
    }

    private static String nowTime() {
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%02d:%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND));
    }

    private static long currentRxBytes() {
        long override = rxBytesOverrideForTests;
        if (override >= 0) return override;
        try {
            long bytes = TrafficStats.getUidRxBytes(Process.myUid());
            return bytes == TrafficStats.UNSUPPORTED ? -1L : bytes;
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static SharedPreferences prefs() {
        Context context = Utils.getContext();
        return context == null ? null : context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void ensureLoadedAndTodayLocked() {
        String today = todayKey();
        if (!loaded) {
            loaded = true;
            SharedPreferences p = prefs();
            if (p != null) {
                String savedDay = p.getString(KEY_DAY, "");
                if (today.equals(savedDay)) {
                    activeDay = savedDay;
                    totalBytes = Math.max(0L, p.getLong(KEY_TOTAL_BYTES, 0L));
                    totalVideos = Math.max(0, p.getInt(KEY_TOTAL_VIDEOS, 0));
                    blockedToday = Math.max(0, p.getInt(KEY_BLOCKED_TODAY, 0));
                    records.clear();
                    try {
                        JSONArray arr = new JSONArray(p.getString(KEY_RECORDS, "[]"));
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject obj = arr.optJSONObject(i);
                            if (obj != null) records.add(VideoRecord.fromJson(obj));
                        }
                    } catch (JSONException ignored) {
                        records.clear();
                    }
                    return;
                }
            }
            purgeLocked(today);
            return;
        }
        if (!today.equals(activeDay)) {
            purgeLocked(today);
        }
    }

    /** Immediately wipes yesterday's (and all earlier days') records and counters. */
    private static void purgeLocked(String today) {
        activeDay = today;
        totalBytes = 0L;
        totalVideos = 0;
        blockedToday = 0;
        records.clear();
        currentSession = null;
        sessionStartRxBytes = -1L;
        sessionStartMs = 0L;
        saveLocked();
    }

    private static void saveLocked() {
        SharedPreferences p = prefs();
        if (p == null) return;
        JSONArray arr = new JSONArray();
        for (VideoRecord r : records) {
            try {
                arr.put(r.toJson());
            } catch (JSONException ignored) {
                // Skip corrupt entry
            }
        }
        p.edit()
                .putString(KEY_DAY, activeDay)
                .putLong(KEY_TOTAL_BYTES, totalBytes)
                .putInt(KEY_TOTAL_VIDEOS, totalVideos)
                .putInt(KEY_BLOCKED_TODAY, blockedToday)
                .putString(KEY_RECORDS, arr.toString())
                .apply();
    }

    /** Called when AJMediaCodec.configure prepares either a video or audio decoder. */
    public static void onDecoderConfigured(MediaFormat format) {
        if (format == null) return;
        try {
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime == null || mime.isEmpty()) return;
            if (mime.startsWith("video/")) {
                lastVideoMime = mime;
                if (format.containsKey(MediaFormat.KEY_WIDTH)) lastVideoWidth = format.getInteger(MediaFormat.KEY_WIDTH);
                if (format.containsKey(MediaFormat.KEY_HEIGHT)) lastVideoHeight = format.getInteger(MediaFormat.KEY_HEIGHT);
                if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    lastVideoBitrateKbps = Math.max(0L, format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000L);
                }
                synchronized (LOCK) {
                    if (currentSession != null) {
                        currentSession.videoCodec = formatVideoMime(mime);
                        currentSession.codecSource = "Real decoder";
                        if (lastVideoWidth > 0 && lastVideoHeight > 0) {
                            currentSession.resolution = lastVideoWidth + "×" + lastVideoHeight;
                        }
                        if (lastVideoBitrateKbps > 0) currentSession.bitrateKbps = lastVideoBitrateKbps;
                    }
                }
            } else if (mime.startsWith("audio/")) {
                lastAudioMime = mime;
                if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    lastAudioBitrateKbps = Math.max(0L, format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000L);
                }
                synchronized (LOCK) {
                    if (currentSession != null) {
                        currentSession.audioCodec = formatAudioMime(mime);
                        if (lastAudioBitrateKbps > 0) currentSession.audioBitrateKbps = lastAudioBitrateKbps;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Never disrupt media playback for telemetry
        }
    }

    public static void onGearSelected(String codec, int width, int height, long bitrateKbps, long sizeBytes) {
        if (codec != null && !codec.isEmpty()) lastGearCodec = codec;
        if (width > 0) lastGearWidth = width;
        if (height > 0) lastGearHeight = height;
        if (bitrateKbps > 0) lastGearBitrateKbps = bitrateKbps;
        if (sizeBytes > 0) lastGearSizeBytes = sizeBytes;
    }

    public static void onAudioSelected(String codec, long bitrateKbps) {
        if (codec != null && !codec.isEmpty()) lastSelectedAudioCodec = codec;
        if (bitrateKbps > 0) lastSelectedAudioKbps = bitrateKbps;
    }

    public static void onVideoBlocked() {
        if (!Settings.CUSTOM_MODS_USAGE_TRACKING_ENABLED.get()) return;
        synchronized (LOCK) {
            ensureLoadedAndTodayLocked();
            blockedToday++;
            saveLocked();
        }
    }

    /** Called when a video begins playing or renders its first frame. */
    public static void onVideoStarted(String awemeId, Object aweme) {
        if (!Settings.CUSTOM_MODS_USAGE_TRACKING_ENABLED.get()) return;
        if (awemeId == null || awemeId.isEmpty()) return;
        synchronized (LOCK) {
            ensureLoadedAndTodayLocked();
            if (currentSession != null && awemeId.equals(currentSession.awemeId)) {
                if (aweme != null && currentSession.author.isEmpty() && currentSession.caption.isEmpty()) {
                    populateMetadata(currentSession, aweme);
                    saveLocked();
                }
                return;
            }
            flushActiveLocked();

            VideoRecord rec = new VideoRecord();
            rec.awemeId = awemeId;
            rec.time = nowTime();
            if (aweme != null) {
                populateMetadata(rec, aweme);
            }

            if (!lastVideoMime.isEmpty()) {
                rec.videoCodec = formatVideoMime(lastVideoMime);
                rec.codecSource = "Real decoder";
            } else if (!lastGearCodec.isEmpty()) {
                rec.videoCodec = lastGearCodec;
                rec.codecSource = "Selected gear";
            }

            if (lastVideoWidth > 0 && lastVideoHeight > 0) {
                rec.resolution = lastVideoWidth + "×" + lastVideoHeight;
            } else if (lastGearWidth > 0 && lastGearHeight > 0) {
                rec.resolution = lastGearWidth + "×" + lastGearHeight;
            } else if (lastGearHeight > 0) {
                rec.resolution = lastGearHeight + "p";
            }

            if (!lastAudioMime.isEmpty()) {
                rec.audioCodec = formatAudioMime(lastAudioMime);
            } else if (!lastSelectedAudioCodec.isEmpty()) {
                rec.audioCodec = lastSelectedAudioCodec;
            }

            rec.bitrateKbps = lastVideoBitrateKbps > 0 ? lastVideoBitrateKbps : lastGearBitrateKbps;
            rec.audioBitrateKbps = lastAudioBitrateKbps > 0 ? lastAudioBitrateKbps : lastSelectedAudioKbps;
            rec.gearBytes = lastGearSizeBytes;

            currentSession = rec;
            sessionStartRxBytes = currentRxBytes();
            sessionStartMs = System.currentTimeMillis();
            totalVideos++;

            records.add(0, rec);
            while (records.size() > MAX_RECORDS) {
                records.remove(records.size() - 1);
            }
            saveLocked();
        }
    }

    private static void populateMetadata(VideoRecord rec, Object aweme) {
        Object author = Reflect.property(aweme, "getAuthor", "author");
        String nick = Reflect.string(author, "getNickname", "nickname");
        String handle = Reflect.string(author, "getUniqueId", "uniqueId");
        rec.author = handle != null && !handle.isEmpty() ? "@" + handle
                : (nick != null ? nick : "");
        rec.caption = truncate(Reflect.string(aweme, "getDesc", "desc"), 60);
        Object music = Reflect.property(aweme, "getMusic", "music");
        rec.song = truncate(SoundIdentity.nameOf(music), 40);
    }

    public static void onVideoCompleted(String awemeId) {
        synchronized (LOCK) {
            if (currentSession != null && (awemeId == null || awemeId.equals(currentSession.awemeId))) {
                flushActiveLocked();
            }
        }
    }

    public static void flushActive() {
        synchronized (LOCK) {
            ensureLoadedAndTodayLocked();
            flushActiveLocked();
        }
    }

    private static void flushActiveLocked() {
        if (currentSession == null) return;
        long nowRx = currentRxBytes();
        if (sessionStartRxBytes >= 0 && nowRx >= sessionStartRxBytes) {
            long delta = nowRx - sessionStartRxBytes;
            if (delta > 0) {
                long prevWire = currentSession.wireBytes;
                currentSession.wireBytes = prevWire + delta;
                totalBytes += delta;
            }
            sessionStartRxBytes = nowRx;
        }
        long nowMs = System.currentTimeMillis();
        if (sessionStartMs > 0 && nowMs >= sessionStartMs) {
            currentSession.durationSec += (nowMs - sessionStartMs) / 1000L;
            sessionStartMs = nowMs;
        }
        saveLocked();
    }

    public static TodaySnapshot snapshot() {
        synchronized (LOCK) {
            ensureLoadedAndTodayLocked();
            flushActiveLocked();
            return new TodaySnapshot(activeDay, totalVideos, blockedToday, totalBytes,
                    new ArrayList<>(records));
        }
    }

    public static void clearToday() {
        synchronized (LOCK) {
            purgeLocked(todayKey());
        }
    }

    public static String formatVideoMime(String mime) {
        if (mime == null || mime.isEmpty()) return "Unknown";
        String m = mime.toLowerCase(Locale.ROOT);
        if (m.contains("av01") || m.contains("av1")) return "AV1";
        if (m.contains("vp9") || m.contains("vp09")) return "VP9";
        if (m.contains("vp8")) return "VP8";
        if (m.contains("hevc") || m.contains("bytevc1")) return "HEVC";
        if (m.contains("bvc2") || m.contains("bytevc2") || m.contains("vvc")) return "ByteVC2";
        if (m.contains("avc") || m.contains("h264")) return "H.264";
        return mime;
    }

    public static String formatAudioMime(String mime) {
        if (mime == null || mime.isEmpty()) return "Unknown";
        String m = mime.toLowerCase(Locale.ROOT);
        if (m.contains("opus")) return "Opus";
        if (m.contains("mp4a") || m.contains("aac")) return "AAC";
        if (m.contains("mpeg") || m.contains("mp3")) return "MP3";
        if (m.contains("vorbis")) return "Vorbis";
        return mime;
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        String clean = s.replace('\n', ' ').replace('\r', ' ').trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "…";
    }

    static void resetForTests() {
        synchronized (LOCK) {
            loaded = false;
            activeDay = "";
            totalBytes = 0L;
            totalVideos = 0;
            blockedToday = 0;
            records.clear();
            currentSession = null;
            sessionStartRxBytes = -1L;
            sessionStartMs = 0L;
            lastVideoMime = "";
            lastVideoWidth = lastVideoHeight = 0;
            lastVideoBitrateKbps = 0;
            lastAudioMime = "";
            lastAudioBitrateKbps = 0;
            lastGearCodec = "";
            lastGearWidth = lastGearHeight = 0;
            lastGearBitrateKbps = lastGearSizeBytes = 0;
            lastSelectedAudioCodec = "";
            lastSelectedAudioKbps = 0;
            dayOverrideForTests = null;
            rxBytesOverrideForTests = -1L;
        }
    }
}
