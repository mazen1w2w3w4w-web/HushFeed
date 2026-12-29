/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.custommods;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.morphe.extension.tiktok.blockauthor.Reflect;
import app.morphe.extension.tiktok.download.QualitySelector;
import app.morphe.extension.tiktok.settings.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Data-saving codec, resolution, fallback-direction, audio-codec, and preload policy
 * for the "Your modifications" section.
 *
 * <p>Eco video codec order (most data-saving to widest compatibility):
 * AV1 -> VP9 -> ByteVC2 -> HEVC (ByteVC1/H.265) -> H.264 (AVC).
 * AV1 is kept first even when the device lacks a hardware AV1 decoder so software decoding runs.
 *
 * <p>Eco audio codec order:
 * Opus -> HE-AAC -> AAC-LC -> MP3.
 */
public final class CustomModsMediaPolicy {
    public static final String[] VIDEO_CODEC_LABELS = {
            "Eco (AV1 → VP9 → ByteVC2 → HEVC → H.264)",
            "AV1 first (software fallback allowed)",
            "VP9 first",
            "ByteVC2 first",
            "HEVC / H.265 (ByteVC1) first",
            "H.264 (AVC) first",
            "Automatic (TikTok default)"
    };
    public static final String[] VIDEO_CODEC_VALUES = {
            "eco", "av1", "vp9", "bytevc2", "hevc", "h264", "auto"
    };

    public static final String[] RESOLUTION_LABELS = {
            "Automatic", "Lowest", "240p", "288p", "320p", "360p", "432p", "480p",
            "540p", "576p", "640p", "720p", "960p", "1080p", "1440p", "2160p", "Highest"
    };
    public static final String[] RESOLUTION_VALUES = {
            "auto", "lowest", "240", "288", "320", "360", "432", "480",
            "540", "576", "640", "720", "960", "1080", "1440", "2160", "highest"
    };

    public static final String[] FALLBACK_LABELS = {
            "Choose lower resolution",
            "Choose higher resolution"
    };
    public static final String[] FALLBACK_VALUES = {
            "lower", "higher"
    };

    public static final String[] AUDIO_CODEC_LABELS = {
            "Eco (Opus → HE-AAC → AAC → MP3)",
            "Opus first",
            "HE-AAC first",
            "AAC first",
            "MP3 first",
            "Automatic (TikTok default)"
    };
    public static final String[] AUDIO_CODEC_VALUES = {
            "eco", "opus", "heaac", "aac", "mp3", "auto"
    };

    private static final String[] ORDER_ECO = {"av1", "vp9", "bytevc2", "hevc", "h264"};
    private static final String[] ORDER_AV1 = {"av1", "vp9", "hevc", "bytevc2", "h264"};
    private static final String[] ORDER_VP9 = {"vp9", "av1", "hevc", "bytevc2", "h264"};
    private static final String[] ORDER_BYTEVC2 = {"bytevc2", "av1", "vp9", "hevc", "h264"};
    private static final String[] ORDER_HEVC = {"hevc", "av1", "vp9", "bytevc2", "h264"};
    private static final String[] ORDER_H264 = {"h264", "hevc", "vp9", "av1", "bytevc2"};

    private static final String[] AUDIO_ECO = {"opus", "heaac", "aac", "mp3"};
    private static final String[] AUDIO_OPUS = {"opus", "heaac", "aac", "mp3"};
    private static final String[] AUDIO_HEAAC = {"heaac", "opus", "aac", "mp3"};
    private static final String[] AUDIO_AAC = {"aac", "heaac", "opus", "mp3"};
    private static final String[] AUDIO_MP3 = {"mp3", "aac", "heaac", "opus"};

    private CustomModsMediaPolicy() {}

    private static boolean paused() {
        return app.morphe.extension.shared.settings.BaseSettings.PAUSED.savedValue();
    }

    public static String videoCodecMode() {
        if (paused()) return "auto";
        String mode = Settings.CUSTOM_MODS_VIDEO_CODEC.get();
        return mode == null || mode.isEmpty() ? "eco" : mode;
    }

    public static String resolutionMode() {
        if (paused()) return "auto";
        String mode = Settings.CUSTOM_MODS_RESOLUTION.get();
        return mode == null || mode.isEmpty() ? "320" : mode;
    }

    public static String fallbackMode() {
        String mode = Settings.CUSTOM_MODS_RESOLUTION_FALLBACK.get();
        return "higher".equals(mode) ? "higher" : "lower";
    }

    public static String audioCodecMode() {
        if (paused()) return "auto";
        String mode = Settings.CUSTOM_MODS_AUDIO_CODEC.get();
        return mode == null || mode.isEmpty() ? "eco" : mode;
    }

    public static boolean forceAv1Software() {
        return !paused() && Settings.CUSTOM_MODS_FORCE_AV1_SOFTWARE.get();
    }

    /** Returns >= 0 when custom preload cap is enabled, or -1 to defer to HushFeed default. */
    public static int effectivePreloadCount() {
        if (paused() || !Settings.CUSTOM_MODS_PRELOAD_ENABLED.get()) return -1;
        return Math.max(0, Math.min(10, Settings.CUSTOM_MODS_PRELOAD_COUNT.get()));
    }

    /** True when any custom video codec, resolution, or audio codec override is active. */
    public static boolean isMediaOverrideActive() {
        return !"auto".equals(videoCodecMode())
                || !"auto".equals(resolutionMode())
                || !"auto".equals(audioCodecMode());
    }

    /** True when startup software decoder override must stay off so AV1 software decode works. */
    public static boolean shouldAllowSoftwareAv1() {
        String mode = videoCodecMode();
        return forceAv1Software() && ("eco".equals(mode) || "av1".equals(mode));
    }

    /** Lower rank means higher preference; unknown codecs rank after known codecs. */
    public static int videoCodecRank(String codec, String mode) {
        String[] order = videoOrder(mode);
        if (order == null) return 0;
        String normalized = normalizeCodecName(codec);
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(normalized)) return i;
        }
        return order.length + 1;
    }

    private static String[] videoOrder(String mode) {
        if (mode == null || "auto".equals(mode)) return null;
        switch (mode) {
            case "eco": return ORDER_ECO;
            case "av1": return ORDER_AV1;
            case "vp9": return ORDER_VP9;
            case "bytevc2": return ORDER_BYTEVC2;
            case "hevc": return ORDER_HEVC;
            case "h264": return ORDER_H264;
            default: return ORDER_ECO;
        }
    }

    public static int audioCodecRank(String codec, String mode) {
        String[] order = audioOrder(mode);
        if (order == null) return 0;
        String normalized = normalizeAudioName(codec);
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(normalized)) return i;
        }
        return order.length + 1;
    }

    private static String[] audioOrder(String mode) {
        if (mode == null || "auto".equals(mode)) return null;
        switch (mode) {
            case "eco": return AUDIO_ECO;
            case "opus": return AUDIO_OPUS;
            case "heaac": return AUDIO_HEAAC;
            case "aac": return AUDIO_AAC;
            case "mp3": return AUDIO_MP3;
            default: return AUDIO_ECO;
        }
    }

    public static String normalizeCodecName(String raw) {
        if (raw == null) return "unknown";
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.contains("av01") || s.contains("av1") || s.contains("dav1d") || s.contains("libaom")) return "av1";
        if (s.contains("vp09") || s.contains("vp9") || s.contains("vp8")) return "vp9";
        if (s.contains("bytevc2") || s.contains("bvc2") || s.contains("h266") || s.contains("vvc")) return "bytevc2";
        if (s.contains("bytevc1") || s.contains("bvc1") || s.contains("hevc") || s.contains("h265")
                || s.contains("hvc1") || s.contains("hev1")) return "hevc";
        if (s.contains("h264") || s.contains("avc1") || s.contains("avc")) return "h264";
        return "unknown";
    }

    public static String displayVideoCodec(String normalized) {
        if (normalized == null) return "Unknown";
        switch (normalizeCodecName(normalized)) {
            case "av1": return "AV1";
            case "vp9": return "VP9";
            case "bytevc2": return "ByteVC2";
            case "hevc": return "HEVC (ByteVC1)";
            case "h264": return "H.264";
            default: return normalized.isEmpty() ? "Unknown" : normalized;
        }
    }

    public static String normalizeAudioName(String raw) {
        if (raw == null) return "unknown";
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.contains("opus")) return "opus";
        if (s.contains("heaac") || s.contains("he-aac") || s.contains("he_aac")
                || s.contains("aac-he") || s.contains("mp4a.40.5") || s.contains("mp4a.40.29")
                || s.contains("aacv2")) return "heaac";
        if (s.contains("aac") || s.contains("mp4a") || s.contains("m4a")) return "aac";
        if (s.contains("mp3") || s.contains("mpeg")) return "mp3";
        return "unknown";
    }

    public static String displayAudioCodec(String normalized) {
        if (normalized == null) return "Unknown";
        switch (normalizeAudioName(normalized)) {
            case "opus": return "Opus";
            case "heaac": return "HE-AAC";
            case "aac": return "AAC";
            case "mp3": return "MP3";
            default: return normalized.isEmpty() ? "Unknown" : normalized;
        }
    }

    /** Detects video codec from a TikTok BitRate, SimBitRate, or PlaybackQuality.Variant object. */
    public static String detectGearCodec(Object gear) {
        if (gear == null) return "unknown";
        String name = Reflect.string(gear, "getGearName", "gearName");
        String fromName = normalizeCodecName(name);
        if (!"unknown".equals(fromName)) return fromName;

        Object extra = Reflect.property(gear, "getVideoExtra", "videoExtra");
        if (extra instanceof String) {
            String fromExtra = detectCodecFromExtra((String) extra);
            if (!"unknown".equals(fromExtra)) return fromExtra;
        }
        Object format = Reflect.property(gear, "getFormat", "format");
        if (format instanceof String) {
            String fromFormat = normalizeCodecName((String) format);
            if (!"unknown".equals(fromFormat)) return fromFormat;
        }
        Object codecType = Reflect.invoke(gear, "getCodecType");
        if (!(codecType instanceof Number)) {
            codecType = Reflect.property(gear, "isBytevc1", "isBytevc1");
        }
        if (codecType instanceof Number) {
            int code = ((Number) codecType).intValue();
            if (code == 3) return "av1";
            if (code == 2) return "bytevc2";
            if (code == 1) return "hevc";
            if (code == 0) return "h264";
        }
        if (name != null) {
            if (name.endsWith("_2")) return "bytevc2";
            if (name.endsWith("_1")) return "hevc";
            if (name.endsWith("_0")) return "h264";
        }
        Object playAddr = Reflect.property(gear, "getPlayAddr", "playAddr");
        String urlKey = Reflect.string(playAddr, "getUrlKey", "urlKey");
        String fromKey = normalizeCodecName(urlKey);
        if (!"unknown".equals(fromKey)) return fromKey;
        return "unknown";
    }

    /** Detects video codec from a DASH dynamic_video_list JSON/Map entry. */
    public static String detectVariantCodec(Object entry) {
        if (entry == null) return "unknown";
        for (String key : new String[]{"codec_type", "codec", "vtype", "format", "gear_name", "quality_desc", "video_extra", "url_key", "main_url"}) {
            Object val = value(entry, key);
            if (val instanceof String) {
                String c = "video_extra".equals(key)
                        ? detectCodecFromExtra((String) val)
                        : normalizeCodecName((String) val);
                if (!"unknown".equals(c)) return c;
            }
        }
        Object bytevc1 = value(entry, "is_bytevc1");
        if (bytevc1 instanceof Number) {
            int code = ((Number) bytevc1).intValue();
            if (code == 3) return "av1";
            if (code == 2) return "bytevc2";
            if (code == 1) return "hevc";
            if (code == 0) return "h264";
        }
        String gearName = stringValue(entry, "gear_name");
        if (gearName != null) {
            if (gearName.endsWith("_2")) return "bytevc2";
            if (gearName.endsWith("_1")) return "hevc";
            if (gearName.endsWith("_0")) return "h264";
        }
        return "unknown";
    }

    private static String detectCodecFromExtra(String extra) {
        if (extra == null || extra.isEmpty()) return "unknown";
        String direct = normalizeCodecName(extra);
        if (!"unknown".equals(direct)) return direct;
        return "unknown";
    }

    /** Detects audio codec from a DASH dynamic_audio_list / audio_list JSON/Map entry. */
    public static String detectAudioCodec(Object entry) {
        if (entry == null) return "unknown";
        for (String key : new String[]{"codec_type", "audio_codec", "codec", "format", "quality_desc", "gear_name", "meta", "main_url", "file_id"}) {
            Object val = value(entry, key);
            if (val instanceof String) {
                String a = normalizeAudioName((String) val);
                if (!"unknown".equals(a)) return a;
            }
        }
        return "unknown";
    }

    /**
     * Picks the single best video gear honoring resolution, fallback direction (lower/higher),
     * and video codec preference order. Never excludes AV1 for lacking hardware decoding.
     */
    public static Object chooseGear(List<?> gears, String resMode, String codecMode, String fallback) {
        if (gears == null || gears.isEmpty()) return null;
        if ("auto".equals(resMode) && "auto".equals(codecMode)) return null;

        boolean ecoTieBreak = "eco".equals(codecMode) || "lowest".equals(resMode);
        boolean lowest = "lowest".equals(resMode);
        boolean highest = "highest".equals(resMode);
        int target = 0;
        if (!"auto".equals(resMode) && !lowest && !highest) {
            try {
                target = Integer.parseInt(resMode);
            } catch (NumberFormatException ignored) {
                target = 0;
            }
        }
        boolean preferHigherFallback = "higher".equals(fallback);

        Object best = null;
        int bestHeight = 0;
        int bestCodecRank = Integer.MAX_VALUE;
        long bestRate = Long.MAX_VALUE;
        long bestSize = Long.MAX_VALUE;
        boolean foundPlayable = false;

        for (Object gear : gears) {
            if (!QualitySelector.hasUsableAddress(gear)) continue;
            foundPlayable = true;
            int height = QualitySelector.heightOf(gear);
            int codecRank = videoCodecRank(detectGearCodec(gear), codecMode);
            long rate = QualitySelector.bitRateOf(gear);
            long size = sizeOf(gear);

            if (best == null || isBetter(height, codecRank, rate, size,
                    bestHeight, bestCodecRank, bestRate, bestSize,
                    target, lowest, highest, preferHigherFallback, ecoTieBreak,
                    !"auto".equals(codecMode))) {
                best = gear;
                bestHeight = height;
                bestCodecRank = codecRank;
                bestRate = rate;
                bestSize = size;
            }
        }
        return foundPlayable ? best : null;
    }

    private static boolean isBetter(
            int aH, int aRank, long aRate, long aSize,
            int bH, int bRank, long bRate, long bSize,
            int target, boolean lowest, boolean highest,
            boolean preferHigherFallback, boolean ecoTieBreak, boolean rankCodec) {

        if (target > 0) {
            if ((aH > 0) != (bH > 0)) return aH > 0;
            if (aH > 0 && bH > 0 && aH != bH) {
                int aBucket = bucket(aH, target, preferHigherFallback);
                int bBucket = bucket(bH, target, preferHigherFallback);
                if (aBucket != bBucket) return aBucket < bBucket;
                // Same bucket:
                // exact (0) already equal;
                // if below target, pick largest (closest below target);
                // if above target, pick smallest (closest above target).
                return aH < target ? aH > bH : aH < bH;
            }
        } else if (lowest && aH != bH && (aH > 0 || bH > 0)) {
            if ((aH > 0) != (bH > 0)) return aH > 0;
            return aH < bH;
        } else if (highest && aH != bH && (aH > 0 || bH > 0)) {
            if ((aH > 0) != (bH > 0)) return aH > 0;
            return aH > bH;
        }

        // Same resolution (or auto resolution): prefer chosen codec order!
        if (rankCodec && aRank != bRank) return aRank < bRank;

        // Tie-break by bitrate (preferring lower bitrate for Eco/lowest, higher for highest)
        if (aRate != bRate && (aRate > 0 || bRate > 0)) {
            if ((aRate > 0) != (bRate > 0)) return aRate > 0;
            return (ecoTieBreak || !highest) ? aRate < bRate : aRate > bRate;
        }
        if (aSize != bSize && (aSize > 0 || bSize > 0)) {
            if ((aSize > 0) != (bSize > 0)) return aSize > 0;
            return (ecoTieBreak || !highest) ? aSize < bSize : aSize > bSize;
        }
        return false;
    }

    /** Bucket 0 = exact match, 1 = preferred fallback side, 2 = opposite fallback side. */
    private static int bucket(int height, int target, boolean preferHigher) {
        if (height == target) return 0;
        if (preferHigher) return height > target ? 1 : 2;
        return height < target ? 1 : 2;
    }

    /** Selects the best audio entry from a DASH dynamic_audio_list / audio_list. */
    public static Object chooseAudioVariant(List<?> audioEntries, String audioMode) {
        if (audioEntries == null || audioEntries.isEmpty() || "auto".equals(audioMode)) return null;
        boolean eco = "eco".equals(audioMode);
        Object best = null;
        int bestRank = Integer.MAX_VALUE;
        long bestRate = Long.MAX_VALUE;
        long bestSize = Long.MAX_VALUE;

        for (Object entry : audioEntries) {
            if (!hasAudioUrl(entry)) continue;
            int rank = audioCodecRank(detectAudioCodec(entry), audioMode);
            long rate = longValue(entry, "real_bitrate");
            if (rate <= 0) rate = longValue(entry, "bitrate");
            long size = longValue(entry, "size");
            boolean better = false;
            if (best == null) {
                better = true;
            } else if (rank != bestRank) {
                better = rank < bestRank;
            } else if (rate != bestRate && (rate > 0 || bestRate > 0)) {
                better = (rate > 0) && (bestRate <= 0 || (eco ? rate < bestRate : rate < bestRate));
            } else if (size != bestSize && (size > 0 || bestSize > 0)) {
                better = (size > 0) && (bestSize <= 0 || size < bestSize);
            }
            if (better) {
                best = entry;
                bestRank = rank;
                bestRate = rate;
                bestSize = size;
            }
        }
        return best;
    }

    /** Filters dynamic_audio_list / audio_list inside a parsed DASH JSON object. Returns true if modified. */
    public static boolean filterAudioInJson(JSONObject root) {
        String audioMode = audioCodecMode();
        if (root == null || "auto".equals(audioMode)) return false;
        boolean changed = false;
        JSONObject dynamic = root.optJSONObject("dynamic_video");
        if (dynamic != null) {
            changed |= filterAudioArray(dynamic, "dynamic_audio_list", audioMode);
            changed |= filterAudioArray(dynamic, "audio_list", audioMode);
        }
        changed |= filterAudioArray(root, "dynamic_audio_list", audioMode);
        changed |= filterAudioArray(root, "audio_list", audioMode);
        return changed;
    }

    private static boolean filterAudioArray(JSONObject owner, String key, String audioMode) {
        JSONArray array = owner.optJSONArray(key);
        if (array == null || array.length() == 0) return false;
        List<Object> items = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) items.add(array.opt(i));
        Object picked = chooseAudioVariant(items, audioMode);
        if (picked == null) return false;
        String pickedCodec = displayAudioCodec(detectAudioCodec(picked));
        long rate = longValue(picked, "real_bitrate");
        if (rate <= 0) rate = longValue(picked, "bitrate");
        CustomModsUsageTracker.onAudioSelected(pickedCodec, rate / 1000L);
        if (array.length() == 1) return false;
        try {
            JSONArray out = new JSONArray();
            out.put(picked);
            owner.put(key, out);
            return true;
        } catch (JSONException ignored) {
            return false;
        }
    }

    /** Filters dynamic_audio_list / audio_list inside a DASH Map model. Returns a new map if modified, else original. */
    public static Map<?, ?> filterAudioInMap(Map<?, ?> original) {
        String audioMode = audioCodecMode();
        if (original == null || "auto".equals(audioMode)) return original;
        Map<Object, Object> copy = null;
        Object rawDynamic = original.get("dynamic_video");
        if (rawDynamic instanceof Map<?, ?>) {
            Map<?, ?> dynamic = (Map<?, ?>) rawDynamic;
            Map<Object, Object> dynCopy = filterAudioMapKey(dynamic, null, "dynamic_audio_list", audioMode);
            dynCopy = filterAudioMapKey(dynamic, dynCopy, "audio_list", audioMode);
            if (dynCopy != null) {
                copy = new java.util.LinkedHashMap<>(original);
                copy.put("dynamic_video", dynCopy);
            }
        }
        copy = filterAudioMapKey(original, copy, "dynamic_audio_list", audioMode);
        copy = filterAudioMapKey(original, copy, "audio_list", audioMode);
        return copy != null ? copy : original;
    }

    private static Map<Object, Object> filterAudioMapKey(
            Map<?, ?> source, Map<Object, Object> copy, String key, String audioMode) {
        Object list = source.get(key);
        if (!(list instanceof List<?>) || ((List<?>) list).isEmpty()) return copy;
        List<?> items = (List<?>) list;
        Object picked = chooseAudioVariant(items, audioMode);
        if (picked == null) return copy;
        String pickedCodec = displayAudioCodec(detectAudioCodec(picked));
        long rate = longValue(picked, "real_bitrate");
        if (rate <= 0) rate = longValue(picked, "bitrate");
        CustomModsUsageTracker.onAudioSelected(pickedCodec, rate / 1000L);
        if (items.size() == 1) return copy;
        Map<Object, Object> out = copy != null ? copy : new java.util.LinkedHashMap<>(source);
        out.put(key, java.util.Collections.singletonList(picked));
        return out;
    }

    /** Wraps a DASH JSON/Map entry into a gear-like view for {@link #chooseGear}. */
    public static final class VariantGear {
        public final String gearName;
        public final String definition;
        public final String codecType;
        public final long bitRate;
        public final Address playAddr;
        public final int index;
        final Object raw;

        public VariantGear(Object source, int index) {
            this.raw = source;
            this.index = index;
            String gn = stringValue(source, "gear_name");
            this.gearName = gn == null ? "" : gn;
            String def = stringValue(source, "definition");
            this.definition = def == null ? "" : def;
            this.codecType = detectVariantCodec(source);
            long real = longValue(source, "real_bitrate");
            this.bitRate = real > 0 ? real : longValue(source, "bitrate");
            this.playAddr = new Address(source);
        }

        public String getFormat() {
            return codecType;
        }
    }

    public static final class Address {
        public final long size, width, height;
        public final List<String> urlList = new ArrayList<>();

        Address(Object source) {
            size = longValue(source, "size");
            long w = longValue(source, "vwidth"), h = longValue(source, "vheight");
            width = w > 0 ? w : longValue(source, "width");
            height = h > 0 ? h : longValue(source, "height");
            for (String key : new String[]{"main_url", "backup_url_1", "backup_url_2", "backup_url_3"}) {
                String url = stringValue(source, key);
                if (url != null && !url.isEmpty()) urlList.add(url);
            }
        }
    }

    /** Filters dynamic_video_list AND dynamic_audio_list in a DASH JSON string. */
    public static String filterDashJson(String original) {
        if (original == null || original.isEmpty() || !isMediaOverrideActive()) return original;
        int first = 0;
        while (first < original.length() && Character.isWhitespace(original.charAt(first))) first++;
        if (first >= original.length() || original.charAt(first) != '{') return original;
        try {
            JSONObject root = new JSONObject(original);
            boolean modified = false;
            JSONObject dynamic = root.optJSONObject("dynamic_video");
            JSONArray videos = dynamic == null ? null : dynamic.optJSONArray("dynamic_video_list");
            if (videos != null && videos.length() > 0 && (!"auto".equals(videoCodecMode()) || !"auto".equals(resolutionMode()))) {
                List<VariantGear> gears = new ArrayList<>(videos.length());
                for (int i = 0; i < videos.length(); i++) {
                    gears.add(new VariantGear(videos.get(i), i));
                }
                Object picked = chooseGear(gears, resolutionMode(), videoCodecMode(), fallbackMode());
                if (picked instanceof VariantGear) {
                    VariantGear vg = (VariantGear) picked;
                    recordPickedVariant(vg);
                    if (videos.length() > 1) {
                        JSONArray kept = new JSONArray();
                        kept.put(vg.raw);
                        dynamic.put("dynamic_video_list", kept);
                        modified = true;
                    }
                }
            }
            modified |= filterAudioInJson(root);
            return modified ? root.toString() : original;
        } catch (JSONException ignored) {
            return original;
        }
    }

    /** Filters dynamic_video_list AND dynamic_audio_list in a DASH Map. */
    public static Map<?, ?> filterDashMap(Map<?, ?> original) {
        if (original == null || !isMediaOverrideActive()) return original;
        Map<?, ?> result = original;
        Object rawDynamic = original.get("dynamic_video");
        if (rawDynamic instanceof Map<?, ?> && (!"auto".equals(videoCodecMode()) || !"auto".equals(resolutionMode()))) {
            Map<?, ?> dynamic = (Map<?, ?>) rawDynamic;
            Object rawList = dynamic.get("dynamic_video_list");
            if (rawList instanceof List<?> && !((List<?>) rawList).isEmpty()) {
                List<?> videos = (List<?>) rawList;
                List<VariantGear> gears = new ArrayList<>(videos.size());
                for (int i = 0; i < videos.size(); i++) gears.add(new VariantGear(videos.get(i), i));
                Object picked = chooseGear(gears, resolutionMode(), videoCodecMode(), fallbackMode());
                if (picked instanceof VariantGear) {
                    VariantGear vg = (VariantGear) picked;
                    recordPickedVariant(vg);
                    if (videos.size() > 1) {
                        Map<Object, Object> dynCopy = new java.util.LinkedHashMap<>(dynamic);
                        dynCopy.put("dynamic_video_list", java.util.Collections.singletonList(vg.raw));
                        Map<Object, Object> out = new java.util.LinkedHashMap<>(original);
                        out.put("dynamic_video", dynCopy);
                        result = out;
                    }
                }
            }
        }
        return filterAudioInMap(result);
    }

    private static void recordPickedVariant(VariantGear vg) {
        CustomModsUsageTracker.onGearSelected(
                displayVideoCodec(vg.codecType),
                (int) vg.playAddr.width,
                (int) vg.playAddr.height,
                vg.bitRate / 1000L,
                vg.playAddr.size
        );
    }

    public static void recordPickedGear(Object gear) {
        if (gear == null) return;
        String codec = displayVideoCodec(detectGearCodec(gear));
        Object addr = Reflect.property(gear, "getPlayAddr", "playAddr");
        int w = (int) number(addr, "getWidth", "width");
        int h = (int) number(addr, "getHeight", "height");
        long rate = QualitySelector.bitRateOf(gear) / 1000L;
        long size = number(addr, "getSize", "size");
        CustomModsUsageTracker.onGearSelected(codec, w, h, rate, size);
    }

    /** Inspects Android's MediaCodecList to report real hardware/software decoder availability. */
    public static String deviceDecoderSummary() {
        try {
            MediaCodecInfo[] infos = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
            return "AV1: " + status(infos, "video/av01")
                    + " · VP9: " + status(infos, "video/x-vnd.on2.vp9")
                    + " · HEVC: " + status(infos, "video/hevc")
                    + " · H.264: " + status(infos, "video/avc")
                    + " · Opus: " + status(infos, "audio/opus");
        } catch (Throwable ignored) {
            return "AV1: SW (app) · VP9: ? · HEVC: ? · H.264: HW · Opus: ?";
        }
    }

    private static String status(MediaCodecInfo[] infos, String mime) {
        boolean hw = false;
        boolean sw = false;
        for (MediaCodecInfo info : infos) {
            if (info.isEncoder()) continue;
            for (String type : info.getSupportedTypes()) {
                if (!mime.equalsIgnoreCase(type)) continue;
                if (isHardware(info)) hw = true;
                else sw = true;
            }
        }
        if (hw && sw) return "HW+SW";
        if (hw) return "HW";
        if (sw) return "SW";
        return mime.equals("video/av01") ? "SW (app)" : "None";
    }

    public static boolean isHardware(MediaCodecInfo codec) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return codec.isHardwareAccelerated();
        String name = codec.getName().toLowerCase(Locale.US);
        return !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains(".sw.");
    }

    private static boolean hasAudioUrl(Object entry) {
        for (String key : new String[]{"main_url", "backup_url_1", "backup_url_2", "backup_url_3"}) {
            String url = stringValue(entry, key);
            if (url != null && !url.isEmpty()) return true;
        }
        return false;
    }

    private static Object value(Object source, String key) {
        if (source instanceof JSONObject) return ((JSONObject) source).opt(key);
        return source instanceof java.util.Map<?, ?> ? ((java.util.Map<?, ?>) source).get(key) : null;
    }

    private static String stringValue(Object source, String key) {
        Object val = value(source, key);
        if (val == null || val == JSONObject.NULL) return null;
        return val.toString();
    }

    private static long longValue(Object source, String key) {
        Object val = value(source, key);
        if (val instanceof Number) return ((Number) val).longValue();
        if (val == null) return 0;
        try {
            return Long.parseLong(val.toString().trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static long sizeOf(Object gear) {
        Object addr = Reflect.property(gear, "getPlayAddr", "playAddr");
        return number(addr, "getSize", "size");
    }

    private static long number(Object obj, String getter, String field) {
        Object raw = Reflect.property(obj, getter, field);
        return raw instanceof Number ? ((Number) raw).longValue() : 0;
    }
}
