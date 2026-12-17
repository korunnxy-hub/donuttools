package dev.donuttools;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Official DonutSMP public API, GET requests only. */
final class Api {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static JsonObject get(String key, String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.donutsmp.net/v1/" + path))
                .header("Authorization", "Bearer " + key)
                .timeout(Duration.ofSeconds(15)).GET().build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    /** Median unit price of recent auction sales for plain (not enchanted, not renamed) items. */
    static Map<String, Double> prices(String key) throws Exception {
        Map<String, List<Double>> sales = new HashMap<>();
        for (int page = 1; page <= 10; page++) {
            JsonElement result = get(key, "auction/transactions/" + page).get("result");
            if (result == null || !result.isJsonArray()) break;
            for (JsonElement el : result.getAsJsonArray()) {
                JsonObject sale = el.getAsJsonObject();
                JsonObject item = sale.getAsJsonObject("item");
                String id = item.get("id").getAsString();
                int count = item.get("count").getAsInt();
                if (count < 1 || id.endsWith("shulker_box") || !plain(item)) continue;
                sales.computeIfAbsent(id, k -> new ArrayList<>()).add(sale.get("price").getAsDouble() / count);
            }
        }
        Map<String, Double> out = new HashMap<>();
        sales.forEach((id, list) -> {
            Collections.sort(list);
            int n = list.size();
            out.put(id, n % 2 == 1 ? list.get(n / 2) : (list.get(n / 2 - 1) + list.get(n / 2)) / 2);
        });
        return out;
    }

    private static boolean plain(JsonObject item) {
        JsonElement name = item.get("display_name");
        if (name != null && !name.isJsonNull() && !name.getAsString().isEmpty()) return false;
        JsonElement ench = item.get("enchants");
        if (ench != null && ench.isJsonObject()) {
            JsonElement e = ench.getAsJsonObject().get("enchantments");
            if (e != null && e.isJsonObject()) {
                JsonElement levels = e.getAsJsonObject().get("levels");
                if (levels != null && levels.isJsonObject() && !levels.getAsJsonObject().isEmpty()) return false;
            }
        }
        return true;
    }

    static double balance(String key, String player) throws Exception {
        return get(key, "stats/" + player).getAsJsonObject("result").get("money").getAsDouble();
    }
}
