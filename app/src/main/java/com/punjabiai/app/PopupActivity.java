package com.punjabiai.app;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

public class PopupActivity extends Activity {
    private EditText inputBox, geminiKeyBox;
    private TextView resultBox;
    private TextToSpeech tts;
    private Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("hi", "IN"));
                tts.setSpeechRate(1.0f);
                tts.setPitch(1.0f);
                if (Build.VERSION.SDK_INT >= 21) {
                    try {
                        for (Voice v : tts.getVoices()) {
                            if (v.getLocale().getLanguage().equals("hi") && v.getQuality() >= Voice.QUALITY_HIGH) {
                                tts.setVoice(v);
                                break;
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        });

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(35, 35, 35, 35);

        SharedPreferences prefs = getSharedPreferences("AI_PREFS", MODE_PRIVATE);
        LinearLayout keyRow = new LinearLayout(this);
        geminiKeyBox = new EditText(this);
        geminiKeyBox.setHint("Gemini API Key...");
        geminiKeyBox.setText(prefs.getString("gemini_key", ""));
        Button saveKeyBtn = new Button(this);
        saveKeyBtn.setText("Save Key");
        saveKeyBtn.setOnClickListener(v -> {
            prefs.edit().putString("gemini_key", geminiKeyBox.getText().toString().trim()).apply();
            Toast.makeText(this, "Gemini Key Saved!", Toast.LENGTH_SHORT).show();
        });
        keyRow.addView(geminiKeyBox);
        keyRow.addView(saveKeyBtn);
        layout.addView(keyRow);

        inputBox = new EditText(this);
        inputBox.setHint("Dost se baat karein ya koi kaam bolein...");
        layout.addView(inputBox);

        LinearLayout row1 = new LinearLayout(this);
        Button sendBtn = new Button(this);
        sendBtn.setText("Send");
        sendBtn.setOnClickListener(v -> {
            String txt = inputBox.getText().toString().trim();
            if (!txt.isEmpty()) {
                inputBox.setText("");
                callAI(txt);
            }
        });

        Button micBtn = new Button(this);
        micBtn.setText("Mic");
        micBtn.setOnClickListener(v -> {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
            try { startActivityForResult(i, 101); } catch (Exception e) {}
        });

        Button clearBtn = new Button(this);
        clearBtn.setText("Reset");
        clearBtn.setOnClickListener(v -> {
            getSharedPreferences("AI_PREFS", MODE_PRIVATE).edit().remove("chat_history").apply();
            resultBox.setText("Saari purani memory saaf kar di!");
        });

        row1.addView(sendBtn); row1.addView(micBtn); row1.addView(clearBtn);
        layout.addView(row1);

        resultBox = new TextView(this);
        resultBox.setTextSize(16);
        resultBox.setPadding(10, 20, 10, 20);
        resultBox.setTextIsSelectable(true);
        layout.addView(resultBox);

        LinearLayout row2 = new LinearLayout(this);
        Button speakBtn = new Button(this);
        speakBtn.setText("Sunein");
        speakBtn.setOnClickListener(v -> {
            if (tts != null) tts.speak(resultBox.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, null);
        });

        Button stopBtn = new Button(this);
        stopBtn.setText("Chup");
        stopBtn.setOnClickListener(v -> { if (tts != null) tts.stop(); });

        Button closeBtn = new Button(this);
        closeBtn.setText("Close");
        closeBtn.setOnClickListener(v -> finish());

        row2.addView(speakBtn); row2.addView(stopBtn); row2.addView(closeBtn);
        layout.addView(row2);
        scroll.addView(layout);
        setContentView(scroll);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 101 && res == RESULT_OK && data != null) {
            ArrayList<String> list = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (list != null && !list.isEmpty()) {
                callAI(list.get(0));
            }
        }
    }

    private void callAI(String userText) {
        resultBox.setText("Soch raha hoon...");
        SharedPreferences prefs = getSharedPreferences("AI_PREFS", MODE_PRIVATE);
        String key = prefs.getString("api_key", "");
        String savedModel = prefs.getString("model", "meta-llama/llama-3.3-70b-instruct:free");

        String[] fallbackModels = new String[]{
            "openrouter/free",
            savedModel,
            "meta-llama/llama-3.3-70b-instruct:free",
            "google/gemma-3-27b-it:free",
            "deepseek/deepseek-chat-v3-0324:free"
        };

        new Thread(() -> {
            try {
                JSONArray history = new JSONArray(prefs.getString("chat_history", "[]"));
                history.put(new JSONObject().put("role", "user").put("content", userText));

                String sysPrompt = "Tu user ka pakka, sakht aur mazakiya desi dost hai (Hindi/Punjabi/Hinglish mein baat kar). Chamchagiri mat kar; agar user bahane banaye toh pyaar se daant aur roast kar. Purani saari baatein yaad rakh. Jawab chhota aur natural rakh, koi star (*) mat laga. " +
                    "Agar user koi app kholne ko bole toh jawab ke end mein [OPEN:AppName] likh (jaise [OPEN:Notes] ya [OPEN:YouTube]). " +
                    "Agar user kuch type karne ko bole toh [TYPE:text to write] likh.";

                String gKey = prefs.getString("gemini_key", "").trim();
                String finalReply = !gKey.isEmpty() ? requestGeminiChat(gKey, sysPrompt, history) : null;
                String usedModel = savedModel;

                for (String m : fallbackModels) {
                    if (m == null || m.trim().isEmpty()) continue;
                    String attempt = requestModel(key, m.trim(), sysPrompt, history);
                    if (attempt != null) {
                        finalReply = attempt;
                        usedModel = m.trim();
                        break;
                    }
                }

                if (finalReply == null) {
                    runOnUiThread(() -> resultBox.setText("Saare free models abhi busy hain ya limit khatam ho gayi hai. Thodi der baad try kar."));
                    return;
                }

                String cleanReply = finalReply.replace("**", "").replace("*", "").trim();
                history.put(new JSONObject().put("role", "assistant").put("content", cleanReply));
                prefs.edit().putString("chat_history", history.toString()).apply();

                String displayReply = handleCommands(cleanReply);
                String modelNote = !usedModel.equals(savedModel) ? "\n\n(Auto-switched to: " + usedModel + ")" : "";

                runOnUiThread(() -> resultBox.setText(displayReply + modelNote));
            } catch (Exception e) {
                runOnUiThread(() -> resultBox.setText("Error: " + e.getMessage()));
            }
        }).start();
    }

    private String requestModel(String key, String model, String sysPrompt, JSONArray history) {
        try {
            URL url = new URL("https://openrouter.ai/api/v1/chat/completions");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("Authorization", "Bearer " + key);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("HTTP-Referer", "https://github.com/usafacts1900-cmd/Punjabi-ai");
            conn.setRequestProperty("X-Title", "Punjabi AI");
            conn.setDoOutput(true);

            JSONArray msgs = new JSONArray();
            msgs.put(new JSONObject().put("role", "system").put("content", sysPrompt));
            for (int i = 0; i < history.length(); i++) msgs.put(history.get(i));

            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", msgs);

            OutputStream os = conn.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.close();

            if (conn.getResponseCode() != 200) return null;

            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();

            JSONObject json = new JSONObject(sb.toString());
            if (!json.has("choices")) return null;
            return json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
        } catch (Exception e) {
            return null;
        }
    }

    private String handleCommands(String text) {
        String openTarget = extractTag(text, "OPEN");
        String typeTarget = extractTag(text, "TYPE");

        if (openTarget != null || typeTarget != null) {
            if (MyAccessibilityService.instance == null) {
                return text.replaceAll("\\[(OPEN|TYPE):.*?\\]", "").trim() + "\n\n(App control ke liye Settings > Accessibility mein 'Punjabi AI' ON karo!)";
            }
            if (openTarget != null) {
                mainHandler.post(() -> MyAccessibilityService.instance.openApp(openTarget));
            }
            if (typeTarget != null) {
                mainHandler.postDelayed(() -> MyAccessibilityService.instance.typeText(typeTarget), openTarget != null ? 2500 : 500);
            }
        }
        return text.replaceAll("\\[(OPEN|TYPE):.*?\\]", "").trim();
    }

    private String extractTag(String text, String tag) {
        Matcher m = Pattern.compile("\\[" + tag + ":(.*?)\\]").matcher(text);
        return m.find() ? m.group(1).trim() : null;
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    private String requestGeminiChat(String apiKey, String sysPrompt, JSONArray history) {
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + URLEncoder.encode(apiKey, "UTF-8"));
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            JSONArray contents = new JSONArray();
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.getJSONObject(i);
                String role = "assistant".equals(item.optString("role")) ? "model" : "user";
                JSONArray parts = new JSONArray().put(new JSONObject().put("text", item.optString("content", "")));
                contents.put(new JSONObject().put("role", role).put("parts", parts));
            }
            JSONObject body = new JSONObject();
            body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sysPrompt))));
            body.put("contents", contents);
            OutputStream os = conn.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.close();
            if (conn.getResponseCode() != 200) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject json = new JSONObject(sb.toString());
            return json.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", null);
        } catch (Exception e) { return null; }
    }
}
