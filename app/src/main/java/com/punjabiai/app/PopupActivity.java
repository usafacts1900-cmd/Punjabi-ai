package com.punjabiai.app;
import android.app.Activity;
import android.content.*;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

public class PopupActivity extends Activity {
    private EditText inputBox;
    private TextView resultBox;
    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("pa", "IN"));
        });

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(35, 35, 35, 35);

        inputBox = new EditText(this);
        inputBox.setHint("English text paste karein ya Mic/Camera dabayein...");
        layout.addView(inputBox);

        LinearLayout row1 = new LinearLayout(this);
        Button pasteBtn = new Button(this);
        pasteBtn.setText("Translate");
        pasteBtn.setOnClickListener(v -> {
            String txt = inputBox.getText().toString().trim();
            if (txt.isEmpty()) {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    txt = String.valueOf(cm.getPrimaryClip().getItemAt(0).getText());
                    inputBox.setText(txt);
                }
            }
            if (!txt.isEmpty()) callAI(txt, null, false);
        });

        Button micBtn = new Button(this);
        micBtn.setText("Mic");
        micBtn.setOnClickListener(v -> {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pa-IN");
            try { startActivityForResult(i, 101); } catch (Exception e) {}
        });

        Button camBtn = new Button(this);
        camBtn.setText("Camera");
        camBtn.setOnClickListener(v -> {
            try { startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), 102); }
            catch (Exception e) { resultBox.setText("Camera Error: " + e.getMessage()); }
        });

        row1.addView(pasteBtn); row1.addView(micBtn); row1.addView(camBtn);
        layout.addView(row1);

        resultBox = new TextView(this);
        resultBox.setTextSize(16);
        resultBox.setPadding(10, 20, 10, 20);
        resultBox.setTextIsSelectable(true);
        layout.addView(resultBox);

        LinearLayout row2 = new LinearLayout(this);
        Button speakBtn = new Button(this);
        speakBtn.setText("Sunein");
        speakBtn.setOnClickListener(v -> tts.speak(resultBox.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, null));

        Button copyBtn = new Button(this);
        copyBtn.setText("Copy");
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("AI", resultBox.getText().toString()));
            Toast.makeText(this, "Copied!", Toast.LENGTH_SHORT).show();
        });

        Button closeBtn = new Button(this);
        closeBtn.setText("Close");
        closeBtn.setOnClickListener(v -> finish());

        row2.addView(speakBtn); row2.addView(copyBtn); row2.addView(closeBtn);
        layout.addView(row2);
        scroll.addView(layout);
        setContentView(scroll);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null) return;
        if (req == 101) {
            ArrayList<String> list = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (list != null && !list.isEmpty()) {
                inputBox.setText(list.get(0));
                callAI(list.get(0), null, true);
            }
        } else if (req == 102) {
            Bitmap bmp = (Bitmap) data.getExtras().get("data");
            if (bmp != null) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, baos);
                callAI("Read English text in this image", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP), false);
            }
        }
    }

    private void callAI(String text, String base64Img, boolean isPunjabiToEng) {
        resultBox.setText("Soch raha hoon...");
        SharedPreferences prefs = getSharedPreferences("AI_PREFS", MODE_PRIVATE);
        String key = prefs.getString("api_key", "");
        String model = prefs.getString("model", "google/gemma-3-27b-it:free");

        new Thread(() -> {
            try {
                URL url = new URL("https://openrouter.ai/api/v1/chat/completions");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Authorization", "Bearer " + key);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);

                String sysPrompt = isPunjabiToEng
                    ? "Reply ONLY in plain text without stars (*). Give 2 short English replies for this Punjabi text with Punjabi meaning."
                    : "Reply ONLY in simple Punjabi (Gurmukhi) without any intro or stars (*). Use strictly these 3 parts:\nਇਹ ਕੀ ਹੈ (ਮਤਲਬ): (Explain clearly in simple Punjabi)\nਕਿਵੇਂ ਬੋਲਣਾ ਹੈ (ਉਚਾਰਨ): (Write pronunciation of English words in Punjabi Gurmukhi)\nਤੁਸੀਂ ਇਹ ਰਿਪਲਾਈ ਕਰ ਸਕਦੇ ਹੋ:\n1) (Short English reply) - (Punjabi meaning)\n2) (Short English reply) - (Punjabi meaning)";

                JSONObject body = new JSONObject();
                body.put("model", model);
                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "system").put("content", sysPrompt));

                if (base64Img != null) {
                    JSONArray content = new JSONArray();
                    content.put(new JSONObject().put("type", "text").put("text", text));
                    content.put(new JSONObject().put("type", "image_url").put("image_url",
                        new JSONObject().put("url", "data:image/jpeg;base64," + base64Img)));
                    msgs.put(new JSONObject().put("role", "user").put("content", content));
                } else {
                    msgs.put(new JSONObject().put("role", "user").put("content", text));
                }
                body.put("messages", msgs);

                OutputStream os = conn.getOutputStream();
                os.write(body.toString().getBytes("UTF-8"));
                os.close();

                BufferedReader br = new BufferedReader(new InputStreamReader(
                    conn.getResponseCode() < 400 ? conn.getInputStream() : conn.getErrorStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                String reply = new JSONObject(sb.toString()).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message").getString("content")
                    .replace("**", "").replace("*", "").trim();
                runOnUiThread(() -> resultBox.setText(reply));
            } catch (Exception e) {
                runOnUiThread(() -> resultBox.setText("Error: " + e.getMessage()));
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
