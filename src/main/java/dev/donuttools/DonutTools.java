package dev.donuttools;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class DonutTools implements ClientModInitializer {
    private final Config config = Config.load();
    private volatile Map<String, Double> market = Map.of();
    private volatile Double balance;
    private volatile String status = "/dt key <anahtar> yaz";
    private volatile boolean loading;
    private int ticks;
    private Inventory inv = new Inventory();
    private Double sessionStart;

    /** Snapshot of the inventory's estimated value. */
    private static final class Inventory {
        double total;
        int unpriced;
        final Map<String, Double> byItem = new HashMap<>();
    }

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (stack.isEmpty()) return;
            Double unit = price(stack);
            if (unit == null) return;
            lines.add(Component.literal("Tahmini: $" + money(unit) + " /adet").withStyle(ChatFormatting.GREEN));
            if (stack.getCount() > 1)
                lines.add(Component.literal("Stack: $" + money(unit * stack.getCount())).withStyle(ChatFormatting.GOLD));
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donuttools", "hud"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!config.hud || mc.player == null) return;
            int x = config.hudX, y = config.hudY;
            g.text(mc.font, "Envanter: $" + money(inv.total), x, y, 0xFF55FF55);
            if (sessionStart != null) {
                double diff = inv.total - sessionStart;
                g.text(mc.font, "Oturum: " + (diff < 0 ? "-$" : "+$") + money(Math.abs(diff)), x, y += 11, diff < 0 ? 0xFFFF5555 : 0xFF55FFFF);
            }
            if (balance != null) g.text(mc.font, "Bakiye: $" + money(balance), x, y += 11, 0xFFFFAA00);
            if (inv.unpriced > 0) g.text(mc.font, inv.unpriced + " stack fiyatsız", x, y += 11, 0xFFAAAAAA);
            if (!status.isEmpty()) g.text(mc.font, status, x, y + 11, 0xFFFFFF55);
        });
        commands();
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) {
            sessionStart = null;
            balance = null;
            ticks = 0;
            return;
        }
        if (ticks % 6000 == 0) refresh(mc); // every 5 minutes
        if (ticks++ % 20 == 0) {
            inv = scan(mc);
            if (sessionStart == null && !market.isEmpty()) sessionStart = inv.total;
        }
    }

    private void refresh(Minecraft mc) {
        if (config.apiKey.isBlank() || loading || mc.player == null) return;
        loading = true;
        status = "Fiyatlar alınıyor...";
        String key = config.apiKey;
        String name = mc.player.getGameProfile().name();
        CompletableFuture.runAsync(() -> {
            try {
                market = Api.prices(key);
                status = "";
            } catch (Exception e) {
                status = "API hatası: " + e.getMessage();
            }
            try {
                balance = Api.balance(key, name);
            } catch (Exception e) {
                balance = null;
            }
            loading = false;
        });
    }

    private static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    /** Manual price wins. Enchanted or renamed items get no market price. */
    private Double price(ItemStack s) {
        boolean special = s.isEnchanted() || s.has(DataComponents.STORED_ENCHANTMENTS) || s.has(DataComponents.CUSTOM_NAME);
        if (special) return null;
        Double manual = config.manualPrices.get(id(s));
        return manual != null ? manual : market.get(id(s));
    }

    private Inventory scan(Minecraft mc) {
        Inventory out = new Inventory();
        var items = mc.player.getInventory();
        for (int i = 0; i < items.getContainerSize(); i++) add(out, items.getItem(i));
        return out;
    }

    private void add(Inventory out, ItemStack s) {
        if (s.isEmpty()) return;
        ItemContainerContents box = s.get(DataComponents.CONTAINER);
        if (box != null) box.nonEmptyItemCopyStream().forEach(inner -> add(out, inner));
        Double unit = price(s);
        if (unit == null) {
            out.unpriced++;
            return;
        }
        double value = unit * s.getCount();
        out.total += value;
        out.byItem.merge(id(s).replace("minecraft:", ""), value, Double::sum);
    }

    static String money(double v) {
        if (v >= 1e9) return String.format(Locale.US, "%.2fB", v / 1e9);
        if (v >= 1e6) return String.format(Locale.US, "%.2fM", v / 1e6);
        if (v >= 1e3) return String.format(Locale.US, "%.1fK", v / 1e3);
        return String.format(Locale.US, "%.0f", v);
    }

    private static int say(FabricClientCommandSource source, String text) {
        source.sendFeedback(Component.literal("[DonutTools] " + text));
        return 1;
    }

    private void commands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("dt")
            .executes(c -> say(c.getSource(), "/dt key, deger, fiyat, fiyatsil, ara, yenile, sifirla, hud, konum"))
            .then(literal("key").then(argument("anahtar", StringArgumentType.greedyString()).executes(c -> {
                config.apiKey = StringArgumentType.getString(c, "anahtar").trim();
                config.save();
                refresh(Minecraft.getInstance());
                return say(c.getSource(), "Anahtar kaydedildi.");
            })))
            .then(literal("deger").executes(c -> {
                Inventory now = scan(Minecraft.getInstance());
                say(c.getSource(), "Toplam: $" + money(now.total) + " (" + now.unpriced + " stack fiyatsız)");
                now.byItem.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(10)
                        .forEach(e -> say(c.getSource(), e.getKey() + ": $" + money(e.getValue())));
                return 1;
            }))
            .then(literal("fiyat").then(argument("tutar", DoubleArgumentType.doubleArg(0)).executes(c -> {
                ItemStack hand = Minecraft.getInstance().player.getMainHandItem();
                if (hand.isEmpty()) return say(c.getSource(), "Eline bir eşya al.");
                config.manualPrices.put(id(hand), DoubleArgumentType.getDouble(c, "tutar"));
                config.save();
                return say(c.getSource(), "Elindeki eşyanın adet fiyatı kaydedildi.");
            })))
            .then(literal("fiyatsil").executes(c -> {
                config.manualPrices.remove(id(Minecraft.getInstance().player.getMainHandItem()));
                config.save();
                return say(c.getSource(), "Elle girilen fiyat silindi.");
            }))
            .then(literal("ara").then(argument("esya", StringArgumentType.word()).executes(c -> {
                String q = StringArgumentType.getString(c, "esya").toLowerCase(Locale.ROOT);
                var found = market.entrySet().stream().filter(e -> e.getKey().contains(q)).sorted(Map.Entry.comparingByKey()).limit(8).toList();
                if (found.isEmpty()) return say(c.getSource(), "Son satışlarda bulunamadı.");
                found.forEach(e -> say(c.getSource(), e.getKey().replace("minecraft:", "") + ": $" + money(e.getValue())));
                return 1;
            })))
            .then(literal("yenile").executes(c -> {
                refresh(Minecraft.getInstance());
                return say(c.getSource(), "Yenileniyor.");
            }))
            .then(literal("sifirla").executes(c -> {
                sessionStart = scan(Minecraft.getInstance()).total;
                return say(c.getSource(), "Oturum sayacı sıfırlandı.");
            }))
            .then(literal("hud").executes(c -> {
                config.hud = !config.hud;
                config.save();
                return say(c.getSource(), config.hud ? "HUD açık." : "HUD kapalı.");
            }))
            .then(literal("konum")
                .then(argument("x", DoubleArgumentType.doubleArg(0)).then(argument("y", DoubleArgumentType.doubleArg(0)).executes(c -> {
                    config.hudX = (int) DoubleArgumentType.getDouble(c, "x");
                    config.hudY = (int) DoubleArgumentType.getDouble(c, "y");
                    config.save();
                    return say(c.getSource(), "HUD taşındı.");
                }))))
        ));
    }
}
