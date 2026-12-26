package com.example.service;

import android.inputmethodservice.InputMethodService;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;

/**
 * Custom global AI InputMethodService keyboard allowing OmniPersona AI
 * to commit generated text into any focused input field across apps.
 */
public class OmniKeyboardService extends InputMethodService {
    private static OmniKeyboardService instance;

    public static OmniKeyboardService getInstance() {
        return instance;
    }

    public static boolean commitAiText(String text, boolean submit) {
        OmniKeyboardService svc = instance;
        if (svc == null || text == null) {
            return false;
        }
        InputConnection ic = svc.getCurrentInputConnection();
        if (ic == null) {
            return false;
        }
        ic.commitText(text, 1);
        if (submit) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
        return true;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (instance == this) {
            instance = null;
        }
    }

    @Override
    public View onCreateInputView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B0619"));
        int pad = dp(10);
        root.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(this);
        header.setText("OmniPersona AI Keyboard • Quick Commit");
        header.setTextColor(Color.parseColor("#A5F3FC"));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        header.setPadding(dp(4), 0, dp(4), dp(8));
        root.addView(header);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        String[] labels = new String[]{"আমি আসছি!", "ঠিক আছে", "ধন্যবাদ!", "⌫"};
        String[] payloads = new String[]{"আমি ১০ মিনিটে আসছি!", "ঠিক আছে, দেখছি।", "অনেক ধন্যবাদ!", "__DEL__"};

        for (int i = 0; i < labels.length; i++) {
            final String payload = payloads[i];
            Button btn = new Button(this);
            btn.setText(labels[i]);
            btn.setAllCaps(false);
            btn.setTextColor(Color.WHITE);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setMinimumHeight(dp(48));

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(Color.parseColor(i == 3 ? "#3B1D3A" : "#1F153D"));
            bg.setStroke(dp(1), Color.parseColor("#6D4AFF"));
            btn.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            );
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            btn.setLayoutParams(lp);

            btn.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                if ("__DEL__".equals(payload)) {
                    ic.deleteSurroundingText(1, 0);
                } else {
                    ic.commitText(payload, 1);
                }
            });
            row.addView(btn);
        }

        root.addView(row);
        return root;
    }

    private int dp(int value) {
        return Math.round(
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
            )
        );
    }
}
