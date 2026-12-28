package kz.listai.voice;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 48, 40, 40);
        root.setBackgroundColor(0xFF10151D);

        TextView title = new TextView(this);
        title.setText("Листай голосом");
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Голосовое управление телефоном");
        subtitle.setTextColor(0xFFB8C3D1);
        subtitle.setTextSize(16);
        root.addView(subtitle);

        TextView label = new TextView(this);
        label.setText("Кодовое слово");
        label.setTextColor(0xFFFFFFFF);
        label.setPadding(0, 48, 0, 8);
        root.addView(label);

        wakeWord = new EditText(this);
        wakeWord.setSingleLine(true);
        wakeWord.setTextColor(0xFFFFFFFF);
        wakeWord.setHintTextColor(0xFF8995A4);
        wakeWord.setHint("Например: Листай");
        wakeWord.setText(prefs.getString("wake_word", ""));
        root.addView(wakeWord);

        Button save = new Button(this);
        save.setText("Сохранить кодовое слово");
        root.addView(save);
        save.setOnClickListener(v -> {
            String value = wakeWord.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(this, "Введи кодовое слово", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("wake_word", value).apply();
            Toast.makeText(this, "Сохранено на телефоне", Toast.LENGTH_SHORT).show();
        });

        Button start = new Button(this);
        start.setText("Запустить фоновую службу");
        root.addView(start);
        start.setOnClickListener(v -> {
            if (wakeWord.getText().toString().trim().isEmpty()) {
                Toast.makeText(this, "Сначала задай кодовое слово", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("wake_word", wakeWord.getText().toString().trim()).apply();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 10);
                return;
            }
            Intent service = new Intent(this, VoiceForegroundService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
            Toast.makeText(this, "Служба запущена. Голосовой движок ещё не подключён.", Toast.LENGTH_LONG).show();
        });

        Button stop = new Button(this);
        stop.setText("Остановить");
        root.addView(stop);
        stop.setOnClickListener(v -> stopService(new Intent(this, VoiceForegroundService.class)));

        TextView note = new TextView(this);
        note.setText("\nСледующий этап: локальное распознавание кодового слова и выполнение команд. Для жестов включи службу специальных возможностей в настройках Android.");
        note.setTextColor(0xFFB8C3D1);
        note.setTextSize(14);
        root.addView(note);

        setContentView(root);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 10 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            Intent service = new Intent(this, VoiceForegroundService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        }
    }
}
