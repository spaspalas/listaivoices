package kz.listai.voice;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

public class VoiceForegroundService extends Service {
    private static final String CHANNEL = "listai_voice_status";
    private static final int NOTIFICATION_ID = 41;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean listening = false;
    private boolean waitingForCommand = false;
    private boolean stopping = false;
    private String wakeWord = "";

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Listai Voice", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Офлайн голосовое управление Listai Voice");
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("ru", "RU"));
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopVoiceService();
            return START_NOT_STICKY;
        }
        SharedPreferences prefs = getSharedPreferences("listai_settings", MODE_PRIVATE);
        wakeWord = prefs.getString("wake_word", "").trim();
        if (wakeWord.isEmpty() || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(NOTIFICATION_ID, buildNotification("Подготовка локального распознавания…"));
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("На устройстве нет службы распознавания речи");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
        } else {
            updateNotification("Нет локального движка речи. Установи офлайн-пакет русского языка");
            stopSelf();
            return START_NOT_STICKY;
        }
        recognizer.setRecognitionListener(new Listener());
        updateNotification("Офлайн ожидание кодового слова: " + wakeWord);
        listen();
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String status) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Intent stop = new Intent(this, VoiceForegroundService.class);
        stop.setAction("STOP");
        PendingIntent stopAction = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return builder.setContentTitle("Листай голосом")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(content)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_media_pause, "Остановить", stopAction)
                .build();
    }

    private void updateNotification(String status) {
        getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, buildNotification(status));
    }

    private void listen() {
        if (stopping || recognizer == null || listening) return;
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU");
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            listening = true;
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            handler.postDelayed(this::listen, 1200);
        }
    }

    private String clean(String value) {
        String normalized = Normalizer.normalize(value.toLowerCase(new Locale("ru", "RU")), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('ё', 'е');
        return normalized.replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    private void handleResult(String phrase) {
        String spoken = clean(phrase);
        if (spoken.isEmpty()) { listen(); return; }
        if (!waitingForCommand) {
            String key = clean(wakeWord);
            int index = spoken.indexOf(key);
            if (index < 0) { listen(); return; }
            String remainder = spoken.substring(index + key.length()).trim();
            waitingForCommand = true;
            updateNotification("Кодовое слово услышано. Жду команду");
            if (!remainder.isEmpty()) {
                executeCommand(remainder);
            } else {
                speak("Слушаю");
            }
            return;
        }
        executeCommand(spoken);
    }

    private void executeCommand(String command) {
        waitingForCommand = false;
        boolean done = false;
        if (command.equals("назад") || command.contains("вернись назад")) {
            done = ListaiAccessibilityService.back();
            speak(done ? "Назад" : "Включи службу специальных возможностей");
        } else if (command.equals("домой") || command.contains("на главный экран")) {
            done = ListaiAccessibilityService.home();
            speak(done ? "Открываю главный экран" : "Включи службу специальных возможностей");
        } else if (command.contains("вверх") || command.contains("прокрути вверх")) {
            done = ListaiAccessibilityService.swipe("up");
            speak(done ? "Вверх" : "Включи службу специальных возможностей");
        } else if (command.contains("вниз") || command.contains("прокрути вниз")) {
            done = ListaiAccessibilityService.swipe("down");
            speak(done ? "Вниз" : "Включи службу специальных возможностей");
        } else if (command.contains("влево")) {
            done = ListaiAccessibilityService.swipe("left");
            speak(done ? "Влево" : "Включи службу специальных возможностей");
        } else if (command.contains("вправо")) {
            done = ListaiAccessibilityService.swipe("right");
            speak(done ? "Вправо" : "Включи службу специальных возможностей");
        } else if (command.startsWith("открой ")) {
            String appName = command.substring("открой ".length()).trim();
            done = launchApp(appName);
            speak(done ? "Открываю " + appName : "Не нашёл такое приложение");
        } else {
            speak("Пока не знаю такую команду");
        }
        updateNotification("Офлайн ожидание кодового слова: " + wakeWord);
    }

    private boolean launchApp(String requested) {
        android.content.pm.PackageManager pm = getPackageManager();
        for (android.content.pm.ApplicationInfo info : pm.getInstalledApplications(0)) {
            String label = clean(pm.getApplicationLabel(info).toString());
            if (label.equals(requested) || label.contains(requested) || requested.contains(label)) {
                Intent launch = pm.getLaunchIntentForPackage(info.packageName);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(launch);
                    return true;
                }
            }
        }
        return false;
    }

    private void speak(String message) {
        if (ttsReady && tts != null) {
            tts.setSpeechRate(1.0f);
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "listai_reply");
            handler.postDelayed(this::listen, Math.max(900, message.length() * 75L));
        } else {
            handler.postDelayed(this::listen, 500);
        }
    }

    private class Listener implements RecognitionListener {
        @Override public void onReadyForSpeech(android.os.Bundle params) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { listening = false; }
        @Override public void onError(int error) {
            listening = false;
            if (!stopping) handler.postDelayed(VoiceForegroundService.this::listen, error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 1000 : 700);
        }
        @Override public void onResults(android.os.Bundle results) {
            listening = false;
            ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (matches != null && !matches.isEmpty()) handleResult(matches.get(0)); else listen();
        }
        @Override public void onPartialResults(android.os.Bundle partialResults) { }
        @Override public void onEvent(int eventType, android.os.Bundle params) { }
    }

    private void stopVoiceService() {
        stopping = true;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); recognizer = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        stopping = true;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); recognizer = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
