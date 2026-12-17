package com.shopbot;

import com.google.gson.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;

public class ShopBotPlugin extends JavaPlugin {
    private HttpClient http;
    private String token;
    private volatile boolean running = true;
    private long offset = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        token = getConfig().getString("botToken", "");
        if (token.isEmpty() || token.equals("DAN_TOKEN_BOT_VAO_DAY")) {
            getLogger().warning("Chua dien botToken trong plugins/ShopBot/config.yml!");
            return;
        }
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        new Thread(this::pollLoop, "ShopBot-Poller").start();
        getLogger().info("ShopBot da khoi dong!");
    }

    @Override
    public void onDisable() {
        running = false;
    }

    private void pollLoop() {
        while (running) {
            try {
                String url = "https://api.telegram.org/bot" + token + "/getUpdates?timeout=25&offset=" + offset;
                HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build();
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());

                JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
                if (!json.get("ok").getAsBoolean()) continue;

                for (JsonElement el : json.getAsJsonArray("result")) {
                    JsonObject update = el.getAsJsonObject();
                    offset = update.get("update_id").getAsLong() + 1;

                    if (update.has("message")) {
                        JsonObject msg = update.getAsJsonObject("message");
                        if (msg.has("text") && msg.get("text").getAsString().startsWith("/start")) {
                            long chatId = msg.getAsJsonObject("chat").get("id").getAsLong();
                            sendMainMenu(chatId);
                        }
                    } else if (update.has("callback_query")) {
                        JsonObject cb = update.getAsJsonObject("callback_query");
                        String cbId = cb.get("id").getAsString();
                        String data = cb.get("data").getAsString();
                        JsonObject msg = cb.getAsJsonObject("message");
                        long chatId = msg.getAsJsonObject("chat").get("id").getAsLong();
                        long msgId = msg.get("message_id").getAsLong();

                        answerCallback(cbId);
                        handleMenuClick(chatId, msgId, data);
                    }
                }
            } catch (Exception e) {
                try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
            }
        }
    }

    private JsonObject buildMainMenuKeyboard() {
        JsonArray keyboard = new JsonArray();
        keyboard.add(row(btn("🛒 Mua hàng", "buy")));
        keyboard.add(row(btn("😃 Hồ sơ", "profile"), btn("📋 Lịch sử mua", "history")));
        keyboard.add(row(btn("👛 Ví", "wallet"), btn("🔗 Liên kết API", "api")));
        keyboard.add(row(btn("💬 Hỗ trợ", "support"), btn("🛡️ Bảo hành", "warranty")));
        keyboard.add(row(btn("🌐 Ngôn ngữ", "lang")));

        JsonObject markup = new JsonObject();
        markup.add("inline_keyboard", keyboard);
        return markup;
    }

    private JsonObject buildBackKeyboard() {
        JsonArray keyboard = new JsonArray();
        keyboard.add(row(btn("⬅️ Quay lại", "main_menu")));
        JsonObject markup = new JsonObject();
        markup.add("inline_keyboard", keyboard);
        return markup;
    }

    private void sendMainMenu(long chatId) {
        JsonObject body = new JsonObject();
        body.addProperty("chat_id", chatId);
        body.addProperty("text", "📌 Vui lòng chọn menu:");
        body.add("reply_markup", buildMainMenuKeyboard());
        post("sendMessage", body);
    }

    private void handleMenuClick(long chatId, long msgId, String data) {
        if (data.equals("main_menu")) {
            editMessage(chatId, msgId, "📌 Vui lòng chọn menu:", buildMainMenuKeyboard());
            return;
        }
        String text = switch (data) {
            case "buy" -> "🛒 Danh sách sản phẩm:\n- Sản phẩm A: 10.000đ\n- Sản phẩm B: 20.000đ";
            case "profile" -> "😃 Hồ sơ của bạn:\n- ID: " + chatId + "\n- Số dư: 0đ";
            case "history" -> "📋 Lịch sử mua hàng:\nBạn chưa có đơn hàng nào.";
            case "wallet" -> "👛 Ví của bạn:\n- Số dư hiện tại: 0đ\n(Liên hệ Admin để nạp tiền)";
            case "api" -> "🔗 Liên kết API:\nChưa kích hoạt khóa API.";
            case "support" -> "💬 Hỗ trợ:\nLiên hệ Admin: @username_cua_ban";
            case "warranty" -> "🛡️ Chính sách bảo hành:\nBảo hành lỗi 1 đổi 1 trong 24h.";
            case "lang" -> "🌐 Ngôn ngữ hiện tại: Tiếng Việt 🇻🇳";
            default -> "📌 Vui lòng chọn menu:";
        };
        editMessage(chatId, msgId, text, buildBackKeyboard());
    }

    private void editMessage(long chatId, long msgId, String text, JsonObject markup) {
        JsonObject body = new JsonObject();
        body.addProperty("chat_id", chatId);
        body.addProperty("message_id", msgId);
        body.addProperty("text", text);
        body.add("reply_markup", markup);
        post("editMessageText", body);
    }

    private void answerCallback(String cbId) {
        JsonObject body = new JsonObject();
        body.addProperty("callback_query_id", cbId);
        post("answerCallbackQuery", body);
    }

    private void post(String method, JsonObject body) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/" + method))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (Exception ignored) {}
    }

    private JsonObject btn(String text, String data) {
        JsonObject b = new JsonObject();
        b.addProperty("text", text);
        b.addProperty("callback_data", data);
        return b;
    }

    private JsonArray row(JsonObject... buttons) {
        JsonArray r = new JsonArray();
        for (JsonObject b : buttons) r.add(b);
        return r;
    }
}
