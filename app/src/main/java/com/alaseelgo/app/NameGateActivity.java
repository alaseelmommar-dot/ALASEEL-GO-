package com.alaseelgo.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class NameGateActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16, 43, 70));
        getWindow().setNavigationBarColor(Color.rgb(16, 43, 70));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(24), dp(28), dp(24), dp(28));
        page.setBackgroundColor(Color.rgb(245, 247, 250));

        TextView title = new TextView(this);
        title.setText("أهلاً بك في ALASEEL GO");
        title.setTextSize(23);
        title.setTextColor(Color.rgb(16, 43, 70));
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(this);
        hint.setText("اكتب اسمك قبل الدخول إلى التطبيق");
        hint.setTextSize(15);
        hint.setTextColor(Color.rgb(82, 100, 119));
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(12);
        hp.bottomMargin = dp(20);
        page.addView(hint, hp);

        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setTextSize(17);
        name.setHint("اكتب اسمك هنا");
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        page.addView(name, new LinearLayout.LayoutParams(-1, dp(56)));

        Button enter = new Button(this);
        enter.setText("دخول");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(54));
        bp.topMargin = dp(14);
        page.addView(enter, bp);

        enter.setOnClickListener(v -> {
            String visitorName = name.getText().toString().trim();
            if (visitorName.isEmpty()) {
                name.setError("اكتب اسمك أولاً");
                name.requestFocus();
                Toast.makeText(this, "الاسم مطلوب قبل الدخول", Toast.LENGTH_SHORT).show();
                return;
            }
            getSharedPreferences("alaseel_entry", MODE_PRIVATE)
                    .edit().putString("visitor_name", visitorName).apply();
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra("visitor_name", visitorName);
            startActivity(intent);
            finish();
        });

        setContentView(page);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
