package dev.elytrapath;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.gen.chunk.ChunkGeneratorSettings;
import net.minecraft.world.gen.chunk.NoiseChunkGenerator;
import net.minecraft.world.gen.noise.NoiseConfig;

/**
 * 基于世界种子的地形预测器。类似 Baritone 的 seed-based terrain prediction：
 * 即使区块尚未生成，也能用与服务器一致的噪声配置推算地形高度，
 * 从而规划视野之外的长距离航线。
 */
public final class SeedTerrainPredictor {
    private final NoiseChunkGenerator generator;
    private final NoiseConfig noiseConfig;
    private final HeightLimitView heightView;
    private final boolean nether;
    private final int fallback;

    private SeedTerrainPredictor(NoiseChunkGenerator generator, NoiseConfig noiseConfig,
                                 HeightLimitView heightView, boolean nether, int fallback) {
        this.generator = generator;
        this.noiseConfig = noiseConfig;
        this.heightView = heightView;
        this.nether = nether;
        this.fallback = fallback;
    }

    /** 从世界注册表与给定种子构造预测器；失败返回 null。 */
    public static SeedTerrainPredictor create(ClientWorld world, long seed) {
        try {
            DynamicRegistryManager drm = world.getRegistryManager();
            boolean nether = world.getRegistryKey().getValue().getPath().contains("nether");
            boolean end = world.getRegistryKey().getValue().getPath().contains("end");

            RegistryKey<ChunkGeneratorSettings> settingsKey = nether
                    ? ChunkGeneratorSettings.NETHER
                    : end ? ChunkGeneratorSettings.END : ChunkGeneratorSettings.OVERWORLD;

            Registry<ChunkGeneratorSettings> settingsRegistry =
                    drm.getOrThrow(RegistryKeys.CHUNK_GENERATOR_SETTINGS);
            RegistryEntry<ChunkGeneratorSettings> settings =
                    settingsRegistry.getEntry(settingsRegistry.get(settingsKey));

            Registry<Biome> biomeRegistry = drm.getOrThrow(RegistryKeys.BIOME);
            RegistryKey<Biome> biomeKey = nether ? BiomeKeys.NETHER_WASTES
                    : end ? BiomeKeys.THE_END : BiomeKeys.PLAINS;
            RegistryEntry<Biome> biome = biomeRegistry.getEntry(biomeRegistry.get(biomeKey));
            FixedBiomeSource biomeSource = new FixedBiomeSource(biome);

            NoiseChunkGenerator gen = new NoiseChunkGenerator(biomeSource, settings);
            @SuppressWarnings("unchecked")
            RegistryEntryLookup.RegistryLookup lookup = (RegistryEntryLookup.RegistryLookup) drm;
            NoiseConfig noise = NoiseConfig.create(lookup, settingsKey, seed);

            HeightLimitView view = HeightLimitView.create(world.getBottomY(), world.getHeight());
            int fb = nether ? 40 : end ? 70 : world.getSeaLevel();
            return new SeedTerrainPredictor(gen, noise, view, nether, fb);
        } catch (Exception e) {
            ElytraPathMod.LOGGER.warn("创建种子地形预测器失败: {}", e.toString());
            return null;
        }
    }

    /** 预测某个坐标的地面高度（非空方块之上的第一个空气格 Y）。 */
    public int heightAt(int x, int z) {
        try {
            int h = generator.getHeightOnGround(x, z, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,
                    heightView, noiseConfig);
            if (nether) {
                // 下界预测可能命中基岩天花板，限制在可飞行高度之下
                return Math.min(h, WorldFlightBounds.maxYForNether());
            }
            return Math.max(heightView.getBottomY(), h);
        } catch (Exception e) {
            return fallback;
        }
    }

    public int fallback() {
        return fallback;
    }
}
