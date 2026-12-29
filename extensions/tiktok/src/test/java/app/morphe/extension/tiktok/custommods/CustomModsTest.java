/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.custommods;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import app.morphe.extension.tiktok.SettingsContextRule;
import app.morphe.extension.tiktok.settings.Settings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class CustomModsTest {
    @Rule
    public final SettingsContextRule settingsContext = new SettingsContextRule();

    @Before
    public void setUp() {
        CustomModsLock.lock();
        CustomModsFilter.resetForTests();
        CustomModsUsageTracker.resetForTests();
        Settings.CUSTOM_MODS_SAD_FILTER_ENABLED.save(true);
        Settings.CUSTOM_MODS_SAD_KEYWORDS.save(CustomModsFilter.DEFAULT_SAD_KEYWORDS);
        Settings.CUSTOM_MODS_VIDEO_CODEC.save("eco");
        Settings.CUSTOM_MODS_FORCE_AV1_SOFTWARE.save(true);
        Settings.CUSTOM_MODS_RESOLUTION.save("320");
        Settings.CUSTOM_MODS_RESOLUTION_FALLBACK.save("lower");
        Settings.CUSTOM_MODS_AUDIO_CODEC.save("eco");
        Settings.CUSTOM_MODS_PRELOAD_ENABLED.save(true);
        Settings.CUSTOM_MODS_PRELOAD_COUNT.save(1);
        Settings.CUSTOM_MODS_USAGE_TRACKING_ENABLED.save(true);
    }

    @After
    public void tearDown() {
        CustomModsLock.lock();
        CustomModsUsageTracker.resetForTests();
        CustomModsFilter.resetForTests();
    }

    // ---- Password lock tests ----

    @Test
    public void passwordAccepts646464AndArabicIndicDigits() {
        assertFalse(CustomModsLock.isUnlocked());
        assertFalse(CustomModsLock.verify("464646"));
        assertFalse(CustomModsLock.verify("123456"));
        assertFalse(CustomModsLock.isUnlocked());
        assertTrue(CustomModsLock.verify("646464"));
        assertTrue(CustomModsLock.isUnlocked());
        CustomModsLock.lock();
        assertFalse(CustomModsLock.isUnlocked());
        assertTrue(CustomModsLock.verify("٦٤٦٤٦٤"));
        assertTrue(CustomModsLock.isUnlocked());
    }

    // ---- Sad filter tests ----

    @Test
    public void arabicNormalizationMatchesTashkeelAndForms() {
        String list = "أغنية حزينة\n// comment line ignored\n#حزين\nHello, my friend";
        List<CustomModsFilter.Entry> entries = CustomModsFilter.parseLines(list);
        assertEquals(3, entries.size());
        assertEquals("أغنية حزينة", CustomModsFilter.firstMatch(list, "اُغْنِيَه حزينه جميله"));
        assertEquals("#حزين", CustomModsFilter.firstMatch(list, "فيديو #حزين جدا"));
        assertNull(CustomModsFilter.firstMatch(list, "comment line ignored"));
        // Commas inside a single line must stay together (one keyword per line!)
        assertEquals("Hello, my friend", CustomModsFilter.firstMatch(list, "say hello, my friend now"));
        assertNull(CustomModsFilter.firstMatch(list, "only hello"));
    }

    @Test
    public void shortAsciiWordsRespectWordBoundaries() {
        String list = "sad\ncry\npain";
        assertEquals("sad", CustomModsFilter.firstMatch(list, "So sad today"));
        assertNull(CustomModsFilter.firstMatch(list, "The ambassador arrived"));
        assertNull(CustomModsFilter.firstMatch(list, "A bright crystal vase"));
        assertNull(CustomModsFilter.firstMatch(list, "Fresh wet paint"));
        assertEquals("cry", CustomModsFilter.firstMatch(list, "Don't cry tonight"));
    }

    public static final class FakeMusic {
        final String title;
        final String author;

        FakeMusic(String title, String author) {
            this.title = title;
            this.author = author;
        }

        public String getMusicName() { return title; }
        public String getAuthorName() { return author; }
    }

    public static final class FakeAweme {
        final String desc;
        final FakeMusic music;
        public final FakeMusic addedSoundMusicInfo;

        FakeAweme(String desc, FakeMusic music, FakeMusic added) {
            this.desc = desc;
            this.music = music;
            this.addedSoundMusicInfo = added;
        }

        public String getDesc() { return desc; }
        public FakeMusic getMusic() { return music; }
    }

    @Test
    public void metadataFilterCatchesSadMusicAndOverlaySoundBeforeDownload() {
        FakeAweme happyCaptionSadSong = new FakeAweme(
                "يوم جميل في الشارع",
                new FakeMusic("موسيقى حزينة - بيانو", "artist"),
                null
        );
        assertTrue(CustomModsFilter.isBlocked(happyCaptionSadSong));

        FakeAweme addedSadSong = new FakeAweme(
                "coffee time",
                new FakeMusic("original sound", "me"),
                new FakeMusic("Slowed and Reverb heartbreak", "remix")
        );
        assertTrue(CustomModsFilter.isBlocked(addedSadSong));

        FakeAweme clean = new FakeAweme(
                "طبخ كبسة سريعة في 5 دقايق",
                new FakeMusic("happy cooking beat", "chef"),
                null
        );
        assertFalse(CustomModsFilter.isBlocked(clean));
    }

    // ---- Video codec, resolution & fallback tests ----

    public static final class FakeAddr {
        public final int width, height;
        public final long size;
        public final List<String> urlList;

        FakeAddr(int w, int h, long size) {
            this.width = w;
            this.height = h;
            this.size = size;
            this.urlList = Collections.singletonList("https://v16-webapp.tiktok.com/video.mp4");
        }
    }

    public static final class FakeGear {
        public final String gearName;
        public final int codecType;
        public final long bitRate;
        public final FakeAddr playAddr;

        FakeGear(String name, int codecType, long bitRate, int w, int h, long size) {
            this.gearName = name;
            this.codecType = codecType;
            this.bitRate = bitRate;
            this.playAddr = new FakeAddr(w, h, size);
        }

        public int getCodecType() { return codecType; }
        public String getGearName() { return gearName; }
        public long getBitRate() { return bitRate; }
        public FakeAddr getPlayAddr() { return playAddr; }
    }

    @Test
    public void ecoPrefersAv1ThenVp9ThenBytevc2ThenHevcThenH264() {
        FakeGear h264 = new FakeGear("normal_320_0", 0, 400_000, 320, 568, 500_000);
        FakeGear hevc = new FakeGear("normal_320_1", 1, 300_000, 320, 568, 380_000);
        FakeGear bvc2 = new FakeGear("normal_320_2", 2, 260_000, 320, 568, 320_000);
        FakeGear vp9 = new FakeGear("vp9_320", -1, 240_000, 320, 568, 290_000);
        FakeGear av1 = new FakeGear("av1_320", -1, 180_000, 320, 568, 210_000);

        List<FakeGear> all = Arrays.asList(h264, hevc, bvc2, vp9, av1);
        assertSame(av1, CustomModsMediaPolicy.chooseGear(all, "320", "eco", "lower"));
        assertSame(vp9, CustomModsMediaPolicy.chooseGear(Arrays.asList(h264, hevc, bvc2, vp9), "320", "eco", "lower"));
        assertSame(bvc2, CustomModsMediaPolicy.chooseGear(Arrays.asList(h264, hevc, bvc2), "320", "eco", "lower"));
        assertSame(hevc, CustomModsMediaPolicy.chooseGear(Arrays.asList(h264, hevc), "320", "eco", "lower"));
        assertSame(h264, CustomModsMediaPolicy.chooseGear(all, "320", "h264", "lower"));
    }

    @Test
    public void resolutionFallbackHonorsLowerAndHigher() {
        FakeGear g240 = new FakeGear("lower_240_0", 0, 150_000, 240, 426, 200_000);
        FakeGear g360 = new FakeGear("lower_360_0", 0, 350_000, 360, 640, 450_000);
        FakeGear g720 = new FakeGear("higher_720_0", 0, 900_000, 720, 1280, 1_200_000);
        List<FakeGear> gears = Arrays.asList(g240, g360, g720);

        assertSame(g240, CustomModsMediaPolicy.chooseGear(gears, "320", "eco", "lower"));
        assertSame(g360, CustomModsMediaPolicy.chooseGear(gears, "320", "eco", "higher"));
        // If nothing below 320 exists, lower fallback still picks closest above (360, not 720)
        assertSame(g360, CustomModsMediaPolicy.chooseGear(Arrays.asList(g360, g720), "320", "eco", "lower"));
    }

    @Test
    public void dashJsonSelectsEcoVideoAndOpusAudio() throws Exception {
        JSONObject model = new JSONObject()
                .put("dynamic_video", new JSONObject()
                        .put("dynamic_video_list", new JSONArray()
                                .put(new JSONObject()
                                        .put("codec_type", "h264")
                                        .put("vwidth", 320).put("vheight", 568)
                                        .put("bitrate", 400_000).put("size", 500_000)
                                        .put("main_url", "https://v16.tiktok.com/h264"))
                                .put(new JSONObject()
                                        .put("codec_type", "av1")
                                        .put("vwidth", 320).put("vheight", 568)
                                        .put("bitrate", 180_000).put("size", 220_000)
                                        .put("main_url", "https://v16.tiktok.com/av1")))
                        .put("dynamic_audio_list", new JSONArray()
                                .put(new JSONObject()
                                        .put("codec_type", "aac")
                                        .put("bitrate", 128_000).put("size", 150_000)
                                        .put("main_url", "https://v16.tiktok.com/aac"))
                                .put(new JSONObject()
                                        .put("codec_type", "opus")
                                        .put("bitrate", 48_000).put("size", 60_000)
                                        .put("main_url", "https://v16.tiktok.com/opus"))));

        String filtered = CustomModsMediaPolicy.filterDashJson(model.toString());
        JSONObject out = new JSONObject(filtered);
        JSONObject dyn = out.getJSONObject("dynamic_video");
        assertEquals(1, dyn.getJSONArray("dynamic_video_list").length());
        assertEquals("av1", dyn.getJSONArray("dynamic_video_list").getJSONObject(0).getString("codec_type"));
        assertEquals(1, dyn.getJSONArray("dynamic_audio_list").length());
        assertEquals("opus", dyn.getJSONArray("dynamic_audio_list").getJSONObject(0).getString("codec_type"));
    }

    // ---- Today-only usage tracker tests ----

    @Test
    public void usageTrackerPurgesYesterdayAutomatically() {
        CustomModsUsageTracker.dayOverrideForTests = "2026-12-28";
        CustomModsUsageTracker.rxBytesOverrideForTests = 1000L;
        CustomModsUsageTracker.onVideoStarted("vid1", new FakeAweme("first", new FakeMusic("song", "a"), null));
        CustomModsUsageTracker.rxBytesOverrideForTests = 5000L;
        CustomModsUsageTracker.onVideoCompleted("vid1");
        CustomModsUsageTracker.onVideoBlocked();

        CustomModsUsageTracker.TodaySnapshot day1 = CustomModsUsageTracker.snapshot();
        assertEquals("2026-12-28", day1.day);
        assertEquals(1, day1.videosPlayed);
        assertEquals(1, day1.blockedCount);
        assertEquals(4000L, day1.totalBytes);

        // Next day arrives: yesterday MUST be completely wiped!
        CustomModsUsageTracker.dayOverrideForTests = "2026-12-29";
        CustomModsUsageTracker.TodaySnapshot day2 = CustomModsUsageTracker.snapshot();
        assertEquals("2026-12-29", day2.day);
        assertEquals(0, day2.videosPlayed);
        assertEquals(0, day2.blockedCount);
        assertEquals(0L, day2.totalBytes);
        assertTrue(day2.records.isEmpty());
    }

    @Test
    public void defaultsAreAllEnabledAsRequested() {
        assertTrue(Settings.CUSTOM_MODS_SAD_FILTER_ENABLED.defaultValue);
        assertEquals("eco", Settings.CUSTOM_MODS_VIDEO_CODEC.defaultValue);
        assertTrue(Settings.CUSTOM_MODS_FORCE_AV1_SOFTWARE.defaultValue);
        assertEquals("320", Settings.CUSTOM_MODS_RESOLUTION.defaultValue);
        assertEquals("lower", Settings.CUSTOM_MODS_RESOLUTION_FALLBACK.defaultValue);
        assertEquals("eco", Settings.CUSTOM_MODS_AUDIO_CODEC.defaultValue);
        assertTrue(Settings.CUSTOM_MODS_PRELOAD_ENABLED.defaultValue);
        assertEquals(Integer.valueOf(1), Settings.CUSTOM_MODS_PRELOAD_COUNT.defaultValue);
        assertTrue(Settings.CUSTOM_MODS_USAGE_TRACKING_ENABLED.defaultValue);
    }

    @Test
    public void preloadCapEnforcesOneAndZeroAndRespectsPause() throws Exception {
        String strategyJson = new JSONObject()
                .put("strategy_center_v1", new JSONObject()
                        .put("scene_home_page", new JSONObject()
                                .put("preload_strategy", new JSONObject()
                                        .put("name", "dynamic")
                                        .put("high_max_count", 8)
                                        .put("low_max_count", 5)
                                        .put("tasks", new JSONArray()
                                                .put(new JSONObject().put("offset", 0).put("count", 6))
                                                .put(new JSONObject().put("offset", 2).put("count", 4))))))
                .toString();

        // Default preload count = 1
        JSONObject capped1 = new JSONObject(
                app.morphe.extension.tiktok.offline.FeedPrefetch.strategy(0x7922, strategyJson))
                .getJSONObject("strategy_center_v1")
                .getJSONObject("scene_home_page")
                .getJSONObject("preload_strategy");
        assertEquals(1, capped1.getInt("high_max_count"));
        assertEquals(1, capped1.getInt("low_max_count"));
        assertEquals(1, capped1.getJSONArray("tasks").length());
        assertEquals(1, capped1.getJSONArray("tasks").getJSONObject(0).getInt("count"));

        // Explicit 0 stops preloading ahead completely
        Settings.CUSTOM_MODS_PRELOAD_COUNT.save(0);
        JSONObject capped0 = new JSONObject(
                app.morphe.extension.tiktok.offline.FeedPrefetch.strategy(0x7922, strategyJson))
                .getJSONObject("strategy_center_v1")
                .getJSONObject("scene_home_page")
                .getJSONObject("preload_strategy");
        assertEquals(0, capped0.getInt("high_max_count"));
        assertEquals(0, capped0.getInt("low_max_count"));
        assertEquals(0, capped0.getJSONArray("tasks").getJSONObject(0).getInt("count"));
        assertEquals(0, app.morphe.extension.tiktok.offline.FeedPrefetch.count(6, 0));

        // Respect Pause Hushfeed
        app.morphe.extension.shared.settings.BaseSettings.PAUSED.save(true);
        try {
            assertEquals("auto", CustomModsMediaPolicy.videoCodecMode());
            assertEquals("auto", CustomModsMediaPolicy.resolutionMode());
            assertEquals("auto", CustomModsMediaPolicy.audioCodecMode());
            assertEquals(-1, CustomModsMediaPolicy.effectivePreloadCount());
            assertFalse(CustomModsFilter.isEnabled());
        } finally {
            app.morphe.extension.shared.settings.BaseSettings.PAUSED.save(false);
        }
    }

    @Test
    public void playbackQualityDefaultsTo320AndTracksCodec() {
        assertEquals("320", app.morphe.extension.tiktok.playback.PlaybackQuality.mode());
        FakeGear g320 = new FakeGear("av1_320", -1, 180_000, 320, 568, 220_000);
        FakeGear g720 = new FakeGear("normal_720_0", 0, 900_000, 720, 1280, 1_200_000);
        List<?> filtered = app.morphe.extension.tiktok.playback.PlaybackQuality.filterPlayerVideoGears(
                Arrays.asList(g720, g320));
        assertEquals(1, filtered.size());
        assertSame(g320, filtered.get(0));
    }
}
