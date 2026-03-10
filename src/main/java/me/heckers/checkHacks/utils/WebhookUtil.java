package me.heckers.checkHacks.utils;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

public class WebhookUtil {

    public static void sendResult(String webhookUrl, int color, String messageTemplate,
            String playerName, String checkerName, String reason, String hacksChecked, String resultText) {
        if (webhookUrl == null || webhookUrl.isBlank() || webhookUrl.contains("CHANGE_ME")) return;

        String description = messageTemplate
                .replace("&name&", playerName)
                .replace("&checker&", checkerName)
                .replace("&reason&", reason)
                .replace("&hacks&", hacksChecked)
                .replace("&results&", resultText);

        String json = "{\"embeds\":[{\"title\":\"CheckHacks Detection Report\",\"description\":\""
                + escapeJson(description) + "\",\"color\":" + color
                + ",\"footer\":{\"text\":\"CheckHacks \u2014 Sign Translation Exploit\"},\"timestamp\":\""
                + Instant.now() + "\"}]}";

        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) URI.create(webhookUrl).toURL().openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("User-Agent", "CheckHacks/1.0");
                conn.setDoOutput(true);
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(json.getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                conn.disconnect();
                if (code < 200 || code >= 300)
                    System.err.println("[CheckHacks] Webhook HTTP " + code);
            } catch (Exception e) {
                System.err.println("[CheckHacks] Webhook error: " + e.getMessage());
            }
        }, "CheckHacks-Webhook").start();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
