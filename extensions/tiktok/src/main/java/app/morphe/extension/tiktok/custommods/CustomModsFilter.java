/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.custommods;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import app.morphe.extension.tiktok.blockauthor.Reflect;
import app.morphe.extension.tiktok.feedfilter.IFilter;
import app.morphe.extension.tiktok.feedfilter.KeywordRules;
import app.morphe.extension.tiktok.feedfilter.SoundIdentity;
import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.Settings;
import com.ss.android.ugc.aweme.feed.model.Aweme;

/**
 * Blocks sad content and videos with sad songs by inspecting post metadata BEFORE TikTok
 * preloads or downloads the video bytes.
 *
 * <p>Rules are strictly one keyword, hashtag, song title, or phrase per line. Blank lines and
 * lines starting with {@code //} are ignored. Lines starting with {@code #} are matched as
 * hashtags (never treated as comments).
 */
public final class CustomModsFilter implements IFilter {
    public static final int MAX_UTF8_BYTES = 512 * 1024;
    public static final int MAX_LINES = 10_000;

    /** Default curated list covering Arabic, Egyptian Arabic, and English sad content and music. */
    public static final String DEFAULT_SAD_KEYWORDS = String.join("\n",
            // Arabic & Egyptian Arabic emotions / sad content
            "حزين",
            "حزينة",
            "حزينه",
            "حزن",
            "الحزن",
            "اكتئاب",
            "الاكتئاب",
            "مكتئب",
            "مكتئبة",
            "كآبة",
            "كئيب",
            "كئيبة",
            "تعبان نفسيا",
            "تعبانه نفسيا",
            "نفسيتي تعبانة",
            "نفسيتي تعبانه",
            "نفسيه تعبانه",
            "ضغط نفسي",
            "مكسور",
            "مكسورة",
            "قلبي مكسور",
            "كسرة قلب",
            "كسر قلب",
            "فراق",
            "الفراق",
            "فراقك",
            "وداع",
            "الوداع",
            "هجر",
            "هجران",
            "غياب",
            "غيابك",
            "اشتقتلك",
            "اشتقت لك",
            "وحشتني",
            "وحشني",
            "دموع",
            "دموعي",
            "دمعة",
            "بكاء",
            "ببكي",
            "بعيط",
            "عياط",
            "وجع",
            "الوجع",
            "موجوع",
            "موجوعة",
            "موجوع قلبي",
            "ألم",
            "الألم",
            "جرح",
            "جروح",
            "مجروح",
            "مجروحة",
            "جرحتني",
            "قهر",
            "مقهور",
            "مقهورة",
            "هموم",
            "ضيقة",
            "ضيق",
            "مخنوق",
            "مخنوقة",
            "وحيد",
            "وحيدة",
            "الوحدة",
            "خيانة",
            "غدر",
            "ظلم",
            "يأس",
            "حسرة",
            "ندم",
            "ذكريات",
            "حنين",
            "شوق",
            "عتاب",
            "عتب",
            "خلاص تعبت",
            "تعبت من الدنيا",
            "تعبت والله",
            "مليت",
            "زهقت من الدنيا",
            "كرهت نفسي",
            "كرهت حياتي",
            "نفسي اموت",
            "ياريتني مت",
            "الموت",
            "جنازة",
            "عزاء",
            "فقدان",
            "فقدت",
            "سابني",
            "سابتني",
            "رحيل",
            "زعلان",
            "زعلانة",
            "مضايق",
            "مضايقة",
            "محطم",
            "انهيار",
            "منهار",
            "منهارة",
            "باعني",
            "نسيان",
            "مش ناسي",
            "مفيش أمل",
            "انتهينا",
            "قسوة",
            "خذلان",
            "خيبات",
            "خيبة أمل",
            "خيبة",
            "اه يا قلبي",
            "آهات",
            "نواح",
            "رثاء",
            "شجن",
            "أسى",
            "كدر",
            "بؤس",
            "تشاؤم",
            "منكسر",
            "انكسار",
            "عايش ميت",
            "تعيس",
            "تعيسة",
            "شقاء",
            "غصة",
            "شهقة",
            "مآسي",
            "مأساة",
            "عذاب",
            "معذب",
            "عيني بكت",
            "قلبي تعب",
            "لو ترجع",
            "من بعدك",
            "بعد فراقك",
            "صدمة نفسية",
            "قلبي وجعني",
            "تعب قلب",
            // Arabic sad songs, music tags & formats
            "اغنية حزينة",
            "أغنية حزينة",
            "اغاني حزينة",
            "أغاني حزينة",
            "اغنية حزينه",
            "اغاني حزينه",
            "موسيقى حزينة",
            "موسيقي حزينة",
            "موسيقى حزينه",
            "لحن حزين",
            "عزف حزين",
            "بيانو حزين",
            "كمان حزين",
            "ناي حزين",
            "عود حزين",
            "اغنية فراق",
            "أغنية فراق",
            "اغاني فراق",
            "أغاني فراق",
            "اغنية عتاب",
            "اغاني وجع",
            "اغنية وجع",
            "موال حزين",
            "مواويل حزينة",
            "موال فراق",
            "شيلات حزينة",
            "شيلة حزينة",
            "شيلات فراق",
            "لطمية",
            "ريمكس حزين",
            "سلو حزين",
            "مكس حزين",
            "كوفر حزين",
            "حالات واتس حزينة",
            "حالات حزينة",
            "ستوري حزين",
            "ستوريات حزينة",
            "مقاطع حزينة",
            "فيديوهات حزينة",
            "فيديو حزين",
            "ريلز حزين",
            "اديت حزين",
            "ايديت حزين",
            "تصميم حزين",
            "اقتباسات حزينة",
            "كلام حزين",
            "خواطر حزينة",
            "اشعار حزينة",
            "قصيدة حزينة",
            "بوستات حزينة",
            "أغنية وداع",
            "نغمة حزينة",
            // Arabic hashtags
            "#حزين",
            "#حزن",
            "#فراق",
            "#وجع",
            "#اكتئاب",
            "#دموع",
            "#اغاني_حزينة",
            "#أغاني_حزينة",
            "#موسيقى_حزينة",
            "#حالات_حزينة",
            "#شيلات_حزينة",
            "#مقاطع_حزينة",
            "#ذكريات",
            "#عتاب",
            "#خيبة",
            "#خذلان",
            "#وحدة",
            "#انكسار",
            "#مخنوق",
            "#مجروح",
            "#بعيط",
            "#موال_حزين",
            "#تعبان_نفسيا",
            "#مكسور",
            "#قلبي_مكسور",
            "#حنين",
            "#شوق",
            "#غدر",
            "#خيانة",
            "#حسرة",
            "#بكاء",
            "#وداع",
            "#موجوع",
            "#حالات_واتس_حزينة",
            "#اقتباسات_حزينة",
            // English sad emotions / content
            "sad",
            "sadness",
            "depressed",
            "depression",
            "depressing",
            "heartbreak",
            "heartbroken",
            "broken heart",
            "brokenheart",
            "crying",
            "cry",
            "tears",
            "lonely",
            "loneliness",
            "miss you",
            "missing you",
            "breakup",
            "break up",
            "broke up",
            "hurt",
            "hurting",
            "pain",
            "painful",
            "suffering",
            "grief",
            "grieving",
            "mourning",
            "funeral",
            "suicidal",
            "suicide",
            "self harm",
            "hopeless",
            "emptiness",
            "dead inside",
            "tired of life",
            "give up on life",
            "betrayal",
            "betrayed",
            "abandoned",
            "shattered",
            "devastated",
            "miserable",
            "sorrow",
            "melancholy",
            "melancholic",
            "gloomy",
            "tragedy",
            "tragic",
            "farewell",
            "goodbye forever",
            "heartache",
            "emotional damage",
            // English sad music & audio tags
            "sad song",
            "sad songs",
            "sad music",
            "sad audio",
            "sad sound",
            "sad piano",
            "sad violin",
            "sad guitar",
            "sad lofi",
            "sad beats",
            "sad remix",
            "sad version",
            "sad cover",
            "sad playlist",
            "sad melody",
            "sad instrumental",
            "slowed and reverb",
            "slowed + reverb",
            "slowed reverb",
            "crying song",
            "heartbreak song",
            "breakup song",
            "emotional song",
            "emotional music",
            "depressing song",
            "sad edit",
            "sad edits",
            "sad quotes",
            "sad quote",
            "sad aesthetic",
            "sad vibes",
            "sad mood",
            "sad tiktok",
            "sad reel",
            "cry session",
            // English hashtags
            "#sad",
            "#sadsong",
            "#sadsongs",
            "#sadmusic",
            "#sadedit",
            "#sadquotes",
            "#heartbreak",
            "#brokenheart",
            "#depressed",
            "#depression",
            "#crying",
            "#lonely",
            "#breakup",
            "#pain",
            "#grief",
            "#sadvibes",
            "#sadaudio",
            "#slowedandreverb",
            "#emotional",
            "#tears",
            "#missyou",
            "#sadness",
            "#sadplaylist",
            "#sadreel"
    );

    private static final int TEXT_STICKER_TYPE = 18;
    private static final int CAPTIONED_TEXT_STICKER_TYPE = 20;

    private static final Object CACHE_LOCK = new Object();
    private static volatile CachedList cached;

    private static final class CachedList {
        final String source;
        final List<Entry> entries;

        CachedList(String source, List<Entry> entries) {
            this.source = source;
            this.entries = entries;
        }
    }

    /** A single parsed keyword line. */
    public static final class Entry {
        final String raw;
        final String normalized;
        final String underscored;
        final boolean isTag;
        final boolean needsWordBoundary;

        Entry(String raw) {
            this.raw = raw;
            this.isTag = raw.startsWith("#") && raw.length() > 1;
            this.normalized = normalizeText(raw);
            this.underscored = isTag ? normalizeText(raw.replace('_', ' ')) : normalized;
            this.needsWordBoundary = !isTag && isShortAsciiWord(this.normalized);
        }

        public String raw() {
            return raw;
        }

        boolean matches(String rawNormalized, String spaceNormalized) {
            if (normalized.isEmpty()) return false;
            if (isTag) {
                return containsTag(rawNormalized, normalized)
                        || (underscored.length() > 1 && containsTag(spaceNormalized, underscored));
            }
            if (needsWordBoundary) {
                return containsWord(rawNormalized, normalized)
                        || containsWord(spaceNormalized, normalized);
            }
            return rawNormalized.contains(normalized) || spaceNormalized.contains(normalized);
        }
    }

    private static boolean isShortAsciiWord(String text) {
        if (text.isEmpty() || text.length() > 4) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))) return false;
        }
        return true;
    }

    private static boolean containsWord(String haystack, String needle) {
        int at = haystack.indexOf(needle);
        while (at >= 0) {
            int end = at + needle.length();
            boolean startOk = at == 0 || !isWordChar(haystack.codePointBefore(at));
            boolean endOk = end >= haystack.length() || !isWordChar(haystack.codePointAt(end));
            if (startOk && endOk) return true;
            at = haystack.indexOf(needle, at + 1);
        }
        return false;
    }

    private static boolean containsTag(String haystack, String tag) {
        int at = haystack.indexOf(tag);
        while (at >= 0) {
            int end = at + tag.length();
            if (end >= haystack.length() || !KeywordRules.tagCharacter(haystack.codePointAt(end))) {
                return true;
            }
            at = haystack.indexOf(tag, at + 1);
        }
        return false;
    }

    private static boolean isWordChar(int codePoint) {
        return codePoint == '_' || Character.isLetterOrDigit(codePoint);
    }

    /**
     * Normalizes Arabic and Latin text for resilient keyword matching:
     * removes diacritics (tashkeel) and tatweel, unifies alef forms (أ إ آ ٱ -> ا),
     * maps ة -> ه and ى -> ي, folds Latin/Turkish/Greek case, and collapses whitespace.
     */
    public static String normalizeText(String text) {
        if (text == null || text.isEmpty()) return "";
        String folded = KeywordRules.fold(text);
        StringBuilder out = new StringBuilder(folded.length());
        boolean lastSpace = true;
        for (int i = 0; i < folded.length(); i++) {
            char c = folded.charAt(i);
            if ((c >= '\u064B' && c <= '\u065F') || c == '\u0670' || c == '\u0640') {
                continue;
            }
            switch (c) {
                case 'أ':
                case 'إ':
                case 'آ':
                case 'ٱ':
                    c = 'ا';
                    break;
                case 'ة':
                    c = 'ه';
                    break;
                case 'ى':
                    c = 'ي';
                    break;
                case 'ؤ':
                    c = 'و';
                    break;
                case 'ئ':
                    c = 'ي';
                    break;
                default:
                    break;
            }
            if (Character.isWhitespace(c)) {
                if (!lastSpace) {
                    out.append(' ');
                    lastSpace = true;
                }
            } else {
                out.append(c);
                lastSpace = false;
            }
        }
        int len = out.length();
        if (len > 0 && out.charAt(len - 1) == ' ') {
            out.setLength(len - 1);
        }
        return out.toString();
    }

    /** Strictly one keyword/phrase per line. Lines starting with // are ignored; #hashtags are kept. */
    public static List<Entry> parseLines(String stored) {
        if (stored == null || stored.isEmpty()) return Collections.emptyList();
        List<Entry> result = new ArrayList<>();
        String[] lines = stored.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("//")) continue;
            Entry entry = new Entry(trimmed);
            if (!entry.normalized.isEmpty()) result.add(entry);
        }
        return result;
    }

    static List<Entry> cachedEntries(String stored) {
        CachedList current = cached;
        if (current != null && Objects.equals(current.source, stored)) return current.entries;
        synchronized (CACHE_LOCK) {
            current = cached;
            if (current == null || !Objects.equals(current.source, stored)) {
                current = new CachedList(stored, Collections.unmodifiableList(parseLines(stored)));
                cached = current;
            }
            return current.entries;
        }
    }

    public static String problem(String stored) {
        String text = stored == null ? "" : stored;
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            return L10n.f("That list is too large. Keep it to %1$s KB or less.", MAX_UTF8_BYTES / 1024);
        }
        int count = parseLines(text).size();
        if (count > MAX_LINES) {
            return L10n.f("That list has too many entries. Keep it to %1$s or fewer.", MAX_LINES);
        }
        return null;
    }

    public static String previewResult(String stored, String sample) {
        if (sample == null || sample.trim().isEmpty()) {
            return L10n.t("Type a caption, hashtag, or song name to test.");
        }
        String matched = firstMatch(stored, sample);
        if (matched == null) {
            return L10n.t("Not blocked by any keyword line.");
        }
        return L10n.f("Blocked by line: %1$s", matched);
    }

    /** Returns the first matching keyword line for {@code text}, or null. */
    public static String firstMatch(String stored, String text) {
        if (text == null || text.isEmpty()) return null;
        return firstMatch(cachedEntries(stored), text);
    }

    static String firstMatch(List<Entry> entries, String text) {
        if (entries.isEmpty() || text == null || text.isEmpty()) return null;
        String rawNorm = normalizeText(text);
        if (rawNorm.isEmpty()) return null;
        String spaceNorm = rawNorm.replace('_', ' ');
        for (Entry entry : entries) {
            if (entry.matches(rawNorm, spaceNorm)) return entry.raw;
        }
        return null;
    }

    public static boolean isEnabled() {
        return !app.morphe.extension.shared.settings.BaseSettings.PAUSED.savedValue()
                && Settings.CUSTOM_MODS_SAD_FILTER_ENABLED.get()
                && !Settings.CUSTOM_MODS_SAD_KEYWORDS.get().trim().isEmpty();
    }

    /** Collects all available metadata strings from an Aweme without triggering media downloads. */
    public static String matchedKeyword(Object item) {
        if (item == null || !isEnabled()) return null;
        List<Entry> entries = cachedEntries(Settings.CUSTOM_MODS_SAD_KEYWORDS.get());
        if (entries.isEmpty()) return null;

        // 1. Caption / description
        String match = firstMatch(entries, Reflect.string(item, "getDesc", "desc"));
        if (match != null) return match;

        // 2. Primary music / song metadata (title + author + album)
        Object music = Reflect.property(item, "getMusic", "music");
        if (music != null) {
            match = firstMatch(entries, SoundIdentity.nameOf(music));
            if (match != null) return match;
            match = firstMatch(entries, SoundIdentity.authorOf(music));
            if (match != null) return match;
            match = firstMatch(entries, Reflect.string(music, "getAlbum", "album"));
            if (match != null) return match;
        }

        // 3. Added song metadata (when a post uses an overlay song on top of original sound)
        Object added = Reflect.readField(item, "addedSoundMusicInfo");
        if (added != null) {
            match = firstMatch(entries, SoundIdentity.nameOf(added));
            if (match != null) return match;
            match = firstMatch(entries, SoundIdentity.authorOf(added));
            if (match != null) return match;
        }

        // 4. Text stickers typed on top of the video
        Object stickers = Reflect.property(item, "getInteractStickerStructs", "interactStickerStructs");
        if (stickers instanceof List<?>) {
            for (Object sticker : (List<?>) stickers) {
                if (sticker == null) continue;
                Object type = Reflect.property(sticker, "getType", "type");
                if (!(type instanceof Integer)) continue;
                int kind = (Integer) type;
                if (kind != TEXT_STICKER_TYPE && kind != CAPTIONED_TEXT_STICKER_TYPE) continue;
                match = firstMatch(entries, Reflect.string(sticker, "getTextStruct", "textStruct"));
                if (match != null) return match;
            }
        }

        // 5. Hashtags & challenge names
        Object textExtra = Reflect.property(item, "getTextExtra", "textExtra");
        if (textExtra instanceof List<?>) {
            for (Object extra : (List<?>) textExtra) {
                if (extra == null) continue;
                String tag = Reflect.string(extra, "getHashTagName", "hashTagName");
                if (tag != null && !tag.isEmpty()) {
                    match = firstMatch(entries, tag.startsWith("#") ? tag : "#" + tag);
                    if (match != null) return match;
                }
            }
        }
        Object challenges = Reflect.property(item, "getChaList", "chaList");
        if (challenges instanceof List<?>) {
            for (Object cha : (List<?>) challenges) {
                if (cha == null) continue;
                String name = Reflect.string(cha, "getChaName", "chaName");
                if (name != null && !name.isEmpty()) {
                    match = firstMatch(entries, name.startsWith("#") ? name : "#" + name);
                    if (match != null) return match;
                }
            }
        }

        // 6. Share title/desc and anchors
        Object shareInfo = Reflect.property(item, "getShareInfo", "shareInfo");
        if (shareInfo != null) {
            match = firstMatch(entries, Reflect.string(shareInfo, "getShareTitle", "shareTitle"));
            if (match != null) return match;
            match = firstMatch(entries, Reflect.string(shareInfo, "getShareDesc", "shareDesc"));
            if (match != null) return match;
        }
        Object anchors = Reflect.property(item, "getAnchors", "anchors");
        if (anchors instanceof List<?>) {
            for (Object anchor : (List<?>) anchors) {
                if (anchor == null) continue;
                match = firstMatch(entries, Reflect.string(anchor, "getKeyword", "keyword"));
                if (match != null) return match;
            }
        }

        // 7. Author display name / handle
        Object author = Reflect.property(item, "getAuthor", "author");
        if (author != null) {
            match = firstMatch(entries, Reflect.string(author, "getNickname", "nickname"));
            if (match != null) return match;
            match = firstMatch(entries, Reflect.string(author, "getUniqueId", "uniqueId"));
            if (match != null) return match;
        }

        return null;
    }

    /** Convenience check for FeedPrefetch and other pre-download guards. */
    public static boolean isBlocked(Object item) {
        return matchedKeyword(item) != null;
    }

    @Override
    public boolean getEnabled() {
        return isEnabled();
    }

    @Override
    public boolean getFiltered(Aweme item) {
        String match = matchedKeyword(item);
        if (match != null) {
            CustomModsUsageTracker.onVideoBlocked();
            return true;
        }
        return false;
    }

    static void resetForTests() {
        synchronized (CACHE_LOCK) {
            cached = null;
        }
    }
}
