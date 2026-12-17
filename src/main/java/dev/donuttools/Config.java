package dev.donuttools;

import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

final class Config {
    String apiKey = "";
    boolean hud = true;
    int hudX = 6, hudY = 6;
    Map<String, Double> manualPrices = new HashMap<>();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("donuttools.json");
    }

    static Config load() {
        try {
            if (Files.exists(file())) {
                Config c = new GsonBuilder().create().fromJson(Files.readString(file()), Config.class);
                if (c != null) return c;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[DonutTools] config okunamadi: " + e.getMessage());
        }
        return new Config();
    }

    void save() {
        try {
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(this));
        } catch (IOException e) {
            System.err.println("[DonutTools] config yazilamadi: " + e.getMessage());
        }
    }
}
