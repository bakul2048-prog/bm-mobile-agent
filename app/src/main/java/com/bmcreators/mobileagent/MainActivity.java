package com.bmcreators.mobileagent;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextView status;
    private EditText commandInput;
    private TextToSpeech tts;
    private static final int REQ_VOICE = 42;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("BM Mobile Agent");
        title.setTextSize(26);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Free automatic mobile agent — সবার জন্য। কোনো টাকা লাগবে না, কোনো API key লাগবে না, internet-ও লাগবে না।\n\n"
            + "প্রথমে নিচের button-এ গিয়ে Accessibility-তে BM Mobile Agent ON করো। তারপর command বলো বা লেখো।");
        sub.setTextSize(15);
        root.addView(sub);

        Button enableBtn = new Button(this);
        enableBtn.setText("১. Accessibility ON করো");
        enableBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception e) {
                toast("Settings খোলা গেল না");
            }
        });
        root.addView(enableBtn);

        commandInput = new EditText(this);
        commandInput.setHint("Command লেখো: open WhatsApp / click Search / type hello / scroll down / back / home");
        root.addView(commandInput);

        Button runBtn = new Button(this);
        runBtn.setText("২. Command চালাও");
        runBtn.setOnClickListener(v -> runCommand(commandInput.getText().toString()));
        root.addView(runBtn);

        Button voiceBtn = new Button(this);
        voiceBtn.setText("🎤 গলায় বলো (Voice)");
        voiceBtn.setOnClickListener(v -> startVoice());
        root.addView(voiceBtn);

        Button readBtn = new Button(this);
        readBtn.setText("Screen পড়ো");
        readBtn.setOnClickListener(v -> runCommand("read screen"));
        root.addView(readBtn);

        Button stopBtn = new Button(this);
        stopBtn.setText("⛔ STOP — সব বন্ধ");
        stopBtn.setOnClickListener(v -> {
            AgentAccessibilityService.stopped = true;
            setStatus("বন্ধ করা হলো। আবার চালু করতে নিচের button চাপো।");
        });
        root.addView(stopBtn);

        Button startBtn = new Button(this);
        startBtn.setText("▶ আবার চালু করো");
        startBtn.setOnClickListener(v -> {
            AgentAccessibilityService.stopped = false;
            setStatus("চালু হলো। Command দাও।");
        });
        root.addView(startBtn);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, pad, 0, 0);
        root.addView(status);

        TextView examples = new TextView(this);
        examples.setText("\nউদাহরণ command:\n"
            + "• open WhatsApp / WhatsApp খোলো\n"
            + "• click Search / Search-এ click করো\n"
            + "• type hello / লেখো hello\n"
            + "• scroll down / নিচে যাও\n"
            + "• scroll up / উপরে যাও\n"
            + "• back / পিছনে যাও\n"
            + "• home / হোমে যাও\n"
            + "• read screen / screen পড়ো\n\n"
            + "নিরাপত্তা: Payment, OTP, password-এ এই app কখনো click/type করবে না। কোনো data সংগ্রহ করে না।");
        examples.setTextSize(14);
        root.addView(examples);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS && tts != null) {
                int r = tts.setLanguage(new Locale("bn", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("hi", "IN"));
                }
            }
        });

        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        if (status == null) return;
        if (AgentAccessibilityService.instance == null) {
            status.setText("অবস্থা: Accessibility OFF আছে। উপরের ১ নম্বর button-এ গিয়ে ON করো।");
        } else {
            status.setText("অবস্থা: চালু আছে ✅ Command দাও।");
        }
    }

    private void setStatus(String msg) {
        status.setText(msg);
        speak(msg);
    }

    private void speak(String msg) {
        try {
            if (tts != null) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "bm-agent");
        } catch (Exception ignored) { }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void startVoice() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-IN");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Command বলো");
        try {
            startActivityForResult(intent, REQ_VOICE);
        } catch (Exception e) {
            toast("Voice এই ফোনে পাওয়া যাচ্ছে না, লিখে command দাও");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                commandInput.setText(results.get(0));
                runCommand(results.get(0));
            }
        }
    }

    private void runCommand(String raw) {
        String cmd = raw == null ? "" : raw.trim();
        if (cmd.isEmpty()) { setStatus("আগে command লেখো বা বলো।"); return; }
        AgentAccessibilityService svc = AgentAccessibilityService.instance;
        if (svc == null) {
            setStatus("Accessibility OFF আছে। আগে ১ নম্বর button-এ গিয়ে BM Mobile Agent ON করো।");
            return;
        }
        String lower = cmd.toLowerCase(Locale.ROOT);
        String result;
        try {
            if (lower.equals("back") || cmd.contains("পিছনে") || lower.contains("pichone")) {
                result = svc.globalAction("back");
            } else if (lower.equals("home") || cmd.contains("হোম")) {
                result = svc.globalAction("home");
            } else if (lower.contains("scroll down") || cmd.contains("নিচে")) {
                result = svc.scroll(true);
            } else if (lower.contains("scroll up") || cmd.contains("উপরে")) {
                result = svc.scroll(false);
            } else if (lower.startsWith("read") || cmd.contains("পড়ো") || cmd.contains("পড়ো")) {
                result = svc.readScreen();
            } else if (lower.startsWith("open ")) {
                result = svc.openApp(cmd.substring(5).trim());
            } else if (cmd.contains("খোলো") || cmd.contains("খুলো")) {
                result = svc.openApp(cmd.replace("খোলো", "").replace("খুলো", "").trim());
            } else if (lower.startsWith("click ") || lower.startsWith("tap ")) {
                result = svc.clickByText(cmd.substring(cmd.indexOf(' ') + 1).trim());
            } else if (cmd.contains("click করো") || cmd.contains("ক্লিক")) {
                result = svc.clickByText(cmd.replace("click করো", "").replace("ক্লিক করো", "")
                    .replace("-এ", "").trim());
            } else if (lower.startsWith("type ") || lower.startsWith("write ")) {
                result = svc.typeText(cmd.substring(cmd.indexOf(' ') + 1).trim());
            } else if (cmd.startsWith("লেখো") || cmd.startsWith("লিখো")) {
                result = svc.typeText(cmd.substring(cmd.indexOf(' ') + 1).trim());
            } else {
                // Fallback: treat whole command as a button name to click.
                result = svc.clickByText(cmd);
            }
        } catch (Exception e) {
            result = "কাজটা করা গেল না। আবার চেষ্টা করো।";
        }
        setStatus(result);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
