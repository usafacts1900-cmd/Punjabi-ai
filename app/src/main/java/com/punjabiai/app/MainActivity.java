package com.punjabiai.app;
import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 80, 50, 50);
        SharedPreferences prefs = getSharedPreferences("AI_PREFS", MODE_PRIVATE);

        TextView title = new TextView(this);
        title.setText("Punjabi AI Assistant");
        title.setTextSize(22);
        layout.addView(title);

        EditText apiInput = new EditText(this);
        apiInput.setHint("OpenRouter API Key (sk-or-...)");
        apiInput.setText(prefs.getString("api_key", ""));
        layout.addView(apiInput);

        EditText modelInput = new EditText(this);
        modelInput.setHint("Model Name");
        modelInput.setText(prefs.getString("model", "google/gemini-2.0-flash-exp:free"));
        layout.addView(modelInput);

        Button saveBtn = new Button(this);
        saveBtn.setText("1. Save Settings");
        saveBtn.setOnClickListener(v -> {
            prefs.edit()
                .putString("api_key", apiInput.getText().toString().trim())
                .putString("model", modelInput.getText().toString().trim())
                .apply();
            Toast.makeText(this, "Saved!", Toast.LENGTH_SHORT).show();
        });
        layout.addView(saveBtn);

        Button permBtn = new Button(this);
        permBtn.setText("2. Allow Floating Permission");
        permBtn.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        layout.addView(permBtn);

        Button startBtn = new Button(this);
        startBtn.setText("3. Start Floating Button");
        startBtn.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Pehle Permission Allow Karein!", Toast.LENGTH_SHORT).show();
                return;
            }
            startService(new Intent(this, FloatingService.class));
            Toast.makeText(this, "Floating Button ON!", Toast.LENGTH_SHORT).show();
        });
        layout.addView(startBtn);

        Button stopBtn = new Button(this);
        stopBtn.setText("Stop Floating Button");
        stopBtn.setOnClickListener(v -> stopService(new Intent(this, FloatingService.class)));
        layout.addView(stopBtn);
        setContentView(layout);
    }
}
