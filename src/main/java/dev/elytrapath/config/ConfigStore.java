package dev.elytrapath.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.elytrapath.ElytraPathMod;
import dev.elytrapath.FlightSettings;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 无外部依赖的配置存取：用 Gson（Minecraft 自带）把 FlightSettings 的字段
 * 读写到 config/elytra-pathfinder.json。字段变化会自动保存。
 * Gson 由 Minecraft/Loom 传递提供，不是本模组的外部依赖。
 */
public final class ConfigStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir()
            .resolve("elytra-pathfinder.json");

    private ConfigStore() {
    }

    public static void load() {
        if (!Files.exists(PATH)) {
            save();
            return;
        }
        try (Reader r = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            FlightSettings s = FlightSettings.INSTANCE;
            for (Field f : fields()) {
                if (!root.has(f.getName())) {
                    continue;
                }
                try {
                    Object value = GSON.fromJson(root.get(f.getName()), f.getType());
                    if (value != null) {
                        f.set(s, value);
                    }
                } catch (Exception e) {
                    ElytraPathMod.LOGGER.warn("读取配置项 {} 失败: {}", f.getName(), e.toString());
                }
            }
            ElytraPathMod.LOGGER.info("已加载配置: {}", PATH);
        } catch (Exception e) {
            ElytraPathMod.LOGGER.warn("加载配置文件失败，使用默认值: {}", e.toString());
        }
    }

    public static void save() {
        try {
            JsonObject root = new JsonObject();
            FlightSettings s = FlightSettings.INSTANCE;
            for (Field f : fields()) {
                root.add(f.getName(), GSON.toJsonTree(read(f, s), f.getType()));
            }
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
        } catch (Exception e) {
            ElytraPathMod.LOGGER.warn("保存配置失败: {}", e.toString());
        }
    }

    /** 返回所有可编辑字段（排除静态字段与 INSTANCE）。 */
    public static Field[] fields() {
        Map<String, Field> out = new LinkedHashMap<>();
        for (Field f : FlightSettings.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) {
                continue;
            }
            f.setAccessible(true);
            out.put(f.getName(), f);
        }
        return out.values().toArray(new Field[0]);
    }

    public static Object read(Field f) {
        return read(f, FlightSettings.INSTANCE);
    }

    private static Object read(Field f, Object target) {
        try {
            return f.get(target);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    public static void write(Field f, Object value) {
        try {
            f.set(FlightSettings.INSTANCE, value);
            save();
        } catch (IllegalAccessException e) {
            ElytraPathMod.LOGGER.warn("写入配置项 {} 失败: {}", f.getName(), e.toString());
        }
    }
}
