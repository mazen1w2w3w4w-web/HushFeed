/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/mazen1w2w3w4w-web/HushFeed
 */
package app.morphe.extension.tiktok.custommods;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.morphe.extension.tiktok.settings.L10n;
import app.morphe.extension.tiktok.settings.preference.ScreenColors;

/**
 * Password gate for the "Your modifications" settings page.
 *
 * <p>The unlock flag lives only in memory for the current settings screen session so leaving
 * settings asks for the password again.
 */
public final class CustomModsLock {
    /** Fixed password requested by the fork owner (typed left-to-right). */
    public static final String PASSWORD = "646464";

    private static volatile boolean unlocked;

    private CustomModsLock() {}

    public static boolean isUnlocked() {
        return unlocked;
    }

    public static void lock() {
        unlocked = false;
    }

    public static boolean verify(String input) {
        if (input == null) return false;
        String normalized = normalizeDigits(input.trim());
        boolean ok = PASSWORD.equals(normalized);
        if (ok) unlocked = true;
        return ok;
    }

    /** Accepts Eastern Arabic-Indic digits (٠-٩) as well as ASCII digits (0-9). */
    static String normalizeDigits(String input) {
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                out.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                out.append((char) ('0' + (c - '\u06F0')));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Shows the numeric password dialog (LTR input) and runs {@code onUnlocked} on match. */
    public static void prompt(Activity activity, Runnable onUnlocked) {
        if (activity == null || activity.isFinishing()) return;
        if (unlocked) {
            if (onUnlocked != null) onUnlocked.run();
            return;
        }
        Context context = activity;
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * density);
        int smallPad = Math.round(8 * density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, smallPad, pad, smallPad);

        TextView message = new TextView(context);
        message.setText(L10n.t(context, "Enter the password to open Your modifications."));
        message.setTextSize(14f);
        container.addView(message);

        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setGravity(Gravity.CENTER);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        input.setSingleLine(true);
        input.setTypeface(Typeface.MONOSPACE);
        input.setHint("••••••");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputParams.topMargin = Math.round(12 * density);
        container.addView(input, inputParams);

        TextView error = new TextView(context);
        error.setText(L10n.t(context, "Wrong password. Try again."));
        error.setTextSize(13f);
        error.setTextColor(0xFFD32F2F);
        error.setVisibility(View.GONE);
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = Math.round(8 * density);
        container.addView(error, errorParams);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(L10n.t(context, "Your modifications"))
                .setView(container)
                .setPositiveButton(L10n.t(context, "Unlock"), null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (ok != null) {
                ok.setOnClickListener(v -> {
                    String entered = input.getText() == null ? "" : input.getText().toString();
                    if (verify(entered)) {
                        dialog.dismiss();
                        if (onUnlocked != null) onUnlocked.run();
                    } else {
                        error.setVisibility(View.VISIBLE);
                        input.setText("");
                    }
                });
            }
            input.requestFocus();
        });
        dialog.show();
    }
}
