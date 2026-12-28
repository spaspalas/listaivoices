package kz.listai.voice;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private EditText wakeWord;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("listai_settings", MODE_PRIVATE);
        String configured = prefs.getString("wake_word", "").trim();
        if (configured.isEmpty()) {
            showMandatoryWakeWordSetup();
        } else {
            showMainScreen(configured);
        }
    }

    private LinearLayout createRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 48, 40, 40);
        root.setBackgroundColor(0xFF10151D);
        return root;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private void showMandatoryWakeWordSetup() {
        LinearLayout root = createRoot();
        root.addView(text("Листай голосом", 28, 0xFFFFFFFF));
        root.addView(text("Сначала придумай кодовое слово. Без него Listai Voice не активирует голосовую службу и не начинает прослушивание.", 16, 0xFFB8C3D1));

        wakeWord = new EditText(this);
        wakeWord.setSingleLine(true);
        wakeWord.setTextColor(0xFFFFFFFF);
        wakeWord.setHintTextColor(0xFF8995A4);
        wakeWord.setHint("Твоё кодовое слово");
        root.addView(wakeWord);

        Button save = new Button(this);
        save.setText("Сохранить и продолжить");
        root.addView(save);
        save.setOnClickListener(v -> {
            String value = wakeWord.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(this, "Кодовое слово обязательно", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("wake_word", value).apply();
            showMainScreen(value);
        });
        setContentView(root);
    }

    private void showMainScreen(String configuredWakeWord) {
        LinearLayout root = createRoot();
        root.addView(text("Листай голосом", 28, 0xFFFFFFFF));
        root.addView(text("Кодовое слово: " + configuredWakeWord, 16, 0xFFB8C3D1));

        Button change = new Button(this);
        change.setText("Изменить кодовое слово");
        root.addView(change);
        change.setOnClickListener(v -> {
            prefs.edit().remove("wake_word").apply();
            showMandatoryWakeWordSetup();
        });

        Button start = new Button(this);
        start.setText("Запустить фоновую службу");
        root.addView(start);
        start.setOnClickListener(v -> startVoiceService());

        Button stop = new Button(this);
        stop.setText("Остановить");
        root.addView(stop);
        stop.setOnClickListener(v -> stopService(new Intent(this, VoiceForegroundService.class)));

        root.addView(text("\nГолосовое управление работает через локальное распознавание речи Android (если установлен офлайн-пакет русского языка). Скажи кодовое слово, затем команду.", 14, 0xFFB8C3D1));

        Button accessibility = new Button(this);
        accessibility.setText("Включить управление экраном");
        root.addView(accessibility);
        accessibility.setOnClickListener(v -> startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        root.addView(text("Команды: «назад», «домой», «вверх», «вниз», «влево», «вправо», «открой YouTube» и другие названия приложений.", 14, 0xFFB8C3D1));
        setContentView(root);
    }

    private void startVoiceService() {
        String configured = prefs.getString("wake_word", "").trim();
        if (configured.isEmpty()) {
            stopService(new Intent(this, VoiceForegroundService.class));
            showMandatoryWakeWordSetup();
            Toast.makeText(this, "Сначала задай кодовое слово", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 10);
            return;
        }
        Intent service = new Intent(this, VoiceForegroundService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        Toast.makeText(this, "Запускаю локальное распознавание. Нужен установленный офлайн-пакет русского языка.", Toast.LENGTH_LONG).show();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 10 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            startVoiceService();
        }
    }
}
