package ru.nikcalc.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.widget.TextView;

public class AboutActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("О программе");
        }
        String version = "1.0.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}
        TextView tv = findViewById(R.id.aboutVersion);
        tv.setText("Версия Android-приложения: " + version + "\nВерсия оригинального НИК: 1.7.0.24");
        for (int id : new int[]{R.id.aboutProgramPage, R.id.aboutAuthorSite, R.id.aboutEmail}) {
            TextView link = findViewById(id);
            link.setMovementMethod(LinkMovementMethod.getInstance());
        }
        findViewById(R.id.btnAboutHelp).setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class)));
        findViewById(R.id.btnAboutClose).setOnClickListener(v -> finish());
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
}
