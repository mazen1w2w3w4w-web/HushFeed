/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.settings.preference.categories;

import android.app.AlertDialog;
import android.content.Context;
import android.preference.Preference;
import android.preference.PreferenceScreen;
import android.text.InputType;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import app.morphe.extension.tiktok.custommods.CustomModsFilter;
import app.morphe.extension.tiktok.custommods.CustomModsMediaPolicy;
import app.morphe.extension.tiktok.custommods.CustomModsUsageTracker;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import app.morphe.extension.tiktok.settings.preference.ChoicePreference;
import app.morphe.extension.tiktok.settings.preference.InputTextPreference;
import app.morphe.extension.tiktok.settings.preference.NumberInputPreference;
import app.morphe.extension.tiktok.settings.preference.ScreenColors;
import app.morphe.extension.tiktok.settings.preference.SectionHeadingPreference;
import app.morphe.extension.tiktok.settings.preference.TogglePreference;

/** Password-protected "Your modifications" settings page. */
@SuppressWarnings("deprecation")
public final class CustomModsPreferenceCategory extends ConditionalPreferenceCategory {
    public CustomModsPreferenceCategory(Context context, PreferenceScreen screen) {
        super(context, screen);
        setTitle("Your modifications");
    }

    public static boolean isAvailable() {
        return true;
    }

    @Override
    public boolean getSettingsStatus() {
        return true;
    }

    @Override
    public void addPreferences(Context context) {
        // 1. Sad content & sad music filter (checked against metadata BEFORE downloading video)
        addPreference(new SectionHeadingPreference(context, "Sad content and music blocking"));
        addPreference(new TogglePreference(
                context,
                "Block sad content and sad songs",
                "Checks captions, hashtags, song names, sound authors, text stickers, and creator names before TikTok downloads or preloads a video.",
                Settings.CUSTOM_MODS_SAD_FILTER_ENABLED
        ));
        InputTextPreference keywords = new InputTextPreference(
                context,
                "Blocked sad keywords (one per line)",
                "Write one keyword, hashtag, or song name per line. Matching checks video metadata first before loading the video.",
                Settings.CUSTOM_MODS_SAD_KEYWORDS
        )
                .withCheck(CustomModsFilter::problem)
                .withSamplePreview(
                        L10n.t(context, "Sample caption or song name to test"),
                        512,
                        CustomModsFilter::previewResult
                );
        if (keywords.getEditText() != null) {
            keywords.getEditText().setSingleLine(false);
            keywords.getEditText().setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            );
            keywords.getEditText().setMinLines(6);
            keywords.getEditText().setMaxLines(14);
        }
        addPreference(keywords);

        Preference restoreKeywords = new Preference(context);
        restoreKeywords.setKey("custom_mods_restore_sad_keywords");
        restoreKeywords.setPersistent(false);
        restoreKeywords.setTitle(L10n.t(context, "Restore default sad keywords"));
        restoreKeywords.setSummary(L10n.t(context, "Replaces the list above with the built-in Arabic and English sad content and song keywords."));
        restoreKeywords.setOnPreferenceClickListener(pref -> {
            new AlertDialog.Builder(context)
                    .setTitle(L10n.t(context, "Restore default sad keywords"))
                    .setMessage(L10n.t(context, "Replace your current keyword list with the default sad keywords?"))
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        Settings.CUSTOM_MODS_SAD_KEYWORDS.save(CustomModsFilter.DEFAULT_SAD_KEYWORDS);
                        keywords.setText(CustomModsFilter.DEFAULT_SAD_KEYWORDS);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });
        addPreference(restoreKeywords);

        // 2. Video codec & resolution
        addPreference(new SectionHeadingPreference(context, "Video codec and resolution"));
        Preference decoderInfo = new Preference(context);
        decoderInfo.setKey("custom_mods_decoder_info");
        decoderInfo.setPersistent(false);
        decoderInfo.setSelectable(false);
        decoderInfo.setTitle(L10n.t(context, "Device decoder support"));
        decoderInfo.setSummary(CustomModsMediaPolicy.deviceDecoderSummary());
        addPreference(decoderInfo);

        addPreference(new ChoicePreference(
                context,
                "Preferred video codec",
                Settings.CUSTOM_MODS_VIDEO_CODEC,
                CustomModsMediaPolicy.VIDEO_CODEC_LABELS,
                CustomModsMediaPolicy.VIDEO_CODEC_VALUES
        ).withNote("Eco chooses AV1 first, then VP9, ByteVC2, HEVC (H.265), and H.264. Applies to playback and preloaded videos."));

        addPreference(new TogglePreference(
                context,
                "Allow AV1 without hardware decoder",
                "Keeps AV1 first even if your phone has no hardware AV1 chip so software decoding can run.",
                Settings.CUSTOM_MODS_FORCE_AV1_SOFTWARE
        ));

        addPreference(new ChoicePreference(
                context,
                "Preferred video resolution",
                Settings.CUSTOM_MODS_RESOLUTION,
                CustomModsMediaPolicy.RESOLUTION_LABELS,
                CustomModsMediaPolicy.RESOLUTION_VALUES
        ).withNote("Choose the target resolution for playback and preloading. Default is 320p."));

        addPreference(new ChoicePreference(
                context,
                "If chosen resolution is unavailable",
                Settings.CUSTOM_MODS_RESOLUTION_FALLBACK,
                CustomModsMediaPolicy.FALLBACK_LABELS,
                CustomModsMediaPolicy.FALLBACK_VALUES
        ).withNote("When TikTok does not offer your exact resolution, pick the closest lower or higher one."));

        // 3. Audio codec
        addPreference(new SectionHeadingPreference(context, "Audio codec"));
        addPreference(new ChoicePreference(
                context,
                "Preferred audio codec",
                Settings.CUSTOM_MODS_AUDIO_CODEC,
                CustomModsMediaPolicy.AUDIO_CODEC_LABELS,
                CustomModsMediaPolicy.AUDIO_CODEC_VALUES
        ).withNote("Eco picks Opus first, then HE-AAC, AAC, and MP3 when offered by TikTok's adaptive model."));

        // 4. Preload control
        addPreference(new SectionHeadingPreference(context, "Preload and buffering control"));
        addPreference(new TogglePreference(
                context,
                "Limit TikTok video preloading",
                "Stops TikTok from preloading many videos ahead so you save mobile data. Preloaded videos follow your resolution and codec settings above.",
                Settings.CUSTOM_MODS_PRELOAD_ENABLED
        ));
        addPreference(new NumberInputPreference(
                context,
                "Videos to preload after current video",
                "Choose 0 to stop preloading ahead, or 1 to 10 upcoming videos. Restart TikTok after changing this.",
                Settings.CUSTOM_MODS_PRELOAD_COUNT
        ));

        // 5. Today-only data usage & video log
        addPreference(new SectionHeadingPreference(context, "Today's usage only"));
        addPreference(new TogglePreference(
                context,
                "Track today's videos and data usage",
                "Records only today's played videos, real codecs, resolutions, and data used. Previous days are deleted automatically.",
                Settings.CUSTOM_MODS_USAGE_TRACKING_ENABLED
        ));

        Preference usageSummary = new Preference(context);
        usageSummary.setKey("custom_mods_usage_summary");
        usageSummary.setPersistent(false);
        usageSummary.setTitle(L10n.t(context, "View today's video and data log"));
        usageSummary.setSummary(buildUsageSummaryText(context));
        usageSummary.setOnPreferenceClickListener(pref -> {
            showUsageDialog(context);
            pref.setSummary(buildUsageSummaryText(context));
            return true;
        });
        addPreference(usageSummary);

        Preference clearUsage = new Preference(context);
        clearUsage.setKey("custom_mods_clear_usage");
        clearUsage.setPersistent(false);
        clearUsage.setTitle(L10n.t(context, "Clear today's usage log"));
        clearUsage.setSummary(L10n.t(context, "Deletes all recorded video stats for today."));
        clearUsage.setOnPreferenceClickListener(pref -> {
            new AlertDialog.Builder(context)
                    .setTitle(L10n.t(context, "Clear today's usage log"))
                    .setMessage(L10n.t(context, "Delete all usage records for today?"))
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        CustomModsUsageTracker.clearToday();
                        usageSummary.setSummary(buildUsageSummaryText(context));
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });
        addPreference(clearUsage);
    }

    private static String buildUsageSummaryText(Context context) {
        CustomModsUsageTracker.TodaySnapshot snap = CustomModsUsageTracker.snapshot();
        return L10n.f(context,
                "Date: %1$s · Played: %2$d · Blocked: %3$d · Used: %4$s",
                snap.day,
                snap.videosPlayed,
                snap.blockedCount,
                CustomModsUsageTracker.formatBytes(snap.totalBytes));
    }

    private static void showUsageDialog(Context context) {
        CustomModsUsageTracker.TodaySnapshot snap = CustomModsUsageTracker.snapshot();
        StringBuilder sb = new StringBuilder();
        sb.append(L10n.f(context,
                "Date: %1$s\nVideos played today: %2$d\nBlocked sad videos today: %3$d\nTotal data used today: %4$s",
                snap.day,
                snap.videosPlayed,
                snap.blockedCount,
                CustomModsUsageTracker.formatBytes(snap.totalBytes)));
        sb.append("\n");
        sb.append(L10n.t(context, "(Previous days are automatically deleted at midnight.)"));
        sb.append("\n\n");

        List<CustomModsUsageTracker.VideoRecord> list = snap.records;
        if (list.isEmpty()) {
            sb.append(L10n.t(context, "No videos played today yet."));
        } else {
            int num = list.size();
            for (CustomModsUsageTracker.VideoRecord r : list) {
                sb.append("#").append(num--).append(" [").append(r.time).append("] ");
                if (!r.author.isEmpty()) sb.append(r.author);
                else if (!r.awemeId.isEmpty()) sb.append(r.awemeId);
                sb.append("\n");
                if (!r.caption.isEmpty()) sb.append("  ").append(r.caption).append("\n");
                if (!r.song.isEmpty()) sb.append("  ♪ ").append(r.song).append("\n");
                sb.append("  ").append(L10n.t(context, "Video codec")).append(": ").append(r.videoCodec);
                if (!r.codecSource.isEmpty()) sb.append(" (").append(L10n.t(context, r.codecSource)).append(")");
                if (r.bitrateKbps > 0) sb.append(" @ ").append(r.bitrateKbps).append(" kbps");
                sb.append("\n");
                sb.append("  ").append(L10n.t(context, "Audio codec")).append(": ").append(r.audioCodec);
                if (r.audioBitrateKbps > 0) sb.append(" @ ").append(r.audioBitrateKbps).append(" kbps");
                sb.append("\n");
                sb.append("  ").append(L10n.t(context, "Resolution")).append(": ").append(r.resolution);
                if (r.durationSec > 0) sb.append(" · ").append(r.durationSec).append("s");
                sb.append("\n");
                sb.append("  ").append(L10n.t(context, "Data used")).append(": ")
                        .append(CustomModsUsageTracker.formatBytes(r.wireBytes));
                if (r.gearBytes > 0) {
                    sb.append(" (").append(L10n.t(context, "File size")).append(": ")
                            .append(CustomModsUsageTracker.formatBytes(r.gearBytes)).append(")");
                }
                sb.append("\n\n");
            }
        }

        ScrollView scroll = new ScrollView(context);
        TextView tv = new TextView(context);
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTextSize(13f);
        tv.setTextIsSelectable(true);
        tv.setText(sb.toString());
        scroll.addView(tv);

        new AlertDialog.Builder(context)
                .setTitle(L10n.t(context, "Today's video and data log"))
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
