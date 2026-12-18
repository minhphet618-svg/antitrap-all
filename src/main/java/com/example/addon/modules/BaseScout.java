package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Collection;
import java.util.Locale;

public class BaseScout extends Module {
    private final SettingGroup sgScan = settings.createGroup("Scan");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> mediumThreshold = sgScan.add(new IntSetting.Builder()
        .name("medium-threshold")
        .description("Risk score at which a chunk becomes MEDIUM.")
        .defaultValue(3)
        .min(1)
        .sliderMax(20)
        .build()
    );

    private final Setting<Integer> highThreshold = sgScan.add(new IntSetting.Builder()
        .name("high-threshold")
        .description("Risk score at which a chunk becomes HIGH.")
        .defaultValue(7)
        .min(2)
        .sliderMax(40)
        .build()
    );

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("chat-report")
        .description("Print a detailed report when you enter a different chunk.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showOutline = sgRender.add(new BoolSetting.Builder()
        .name("show-outline")
        .description("Draw an outline around the chunk you are standing in.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("chunk-color")
        .description("Color used to outline the chunk you are standing in.")
        .defaultValue(Color.MAGENTA)
        .build()
    );

    private int lastChunkX = Integer.MIN_VALUE;
    private int lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "base-scout", "Scores the current chunk using block-entity counts and nearby storage-like blocks. This is a heuristic, not an anti-ESP guarantee.");
    }

    @EventHandler
    private void onRender3d(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        int chunkX = mc.player.getBlockX() >> 4;
        int chunkZ = mc.player.getBlockZ() >> 4;

        if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
            lastChunkX = chunkX;
            lastChunkZ = chunkZ;
            reportChunk(chunkX, chunkZ);
        }

        if (!showOutline.get()) return;

        double minX = chunkX * 16.0;
        double minZ = chunkZ * 16.0;
        int surfaceY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, (chunkX << 4) + 8, (chunkZ << 4) + 8);
        Box chunkBox = new Box(
            minX, mc.world.getBottomY(), minZ,
            minX + 16.0, surfaceY, minZ + 16.0
        );

        event.renderer.box(chunkBox, color.get(), color.get(), ShapeMode.Lines, 0);
    }

    private void reportChunk(int chunkX, int chunkZ) {
        WorldChunk chunk = mc.world.getChunk(chunkX, chunkZ);
        Collection<?> blockEntities = chunk.getBlockEntities().values();

        int total = blockEntities.size();
        int storageLike = 0;
        int maxCluster = 0;

        for (Object entry : blockEntities) {
            if (!(entry instanceof net.minecraft.block.entity.BlockEntity blockEntity)) continue;

            String blockName = blockEntity.getCachedState().getBlock().getName().getString().toLowerCase(Locale.ROOT);
            if (blockName.contains("chest") || blockName.contains("barrel")
                || blockName.contains("shulker") || blockName.contains("hopper")
                || blockName.contains("furnace") || blockName.contains("dispenser")
                || blockName.contains("dropper") || blockName.contains("smoker")
                || blockName.contains("blast furnace")) {
                storageLike++;
            }

            BlockPos pos = blockEntity.getPos();
            int nearby = 0;
            for (Object otherEntry : blockEntities) {
                if (!(otherEntry instanceof net.minecraft.block.entity.BlockEntity other)) continue;
                BlockPos otherPos = other.getPos();
                int dx = pos.getX() - otherPos.getX();
                int dy = pos.getY() - otherPos.getY();
                int dz = pos.getZ() - otherPos.getZ();
                if (dx * dx + dy * dy + dz * dz <= 64) nearby++;
            }
            if (nearby > maxCluster) maxCluster = nearby;
        }

        int score = total + storageLike * 2 + (maxCluster >= 3 ? 2 : 0);
        int medium = mediumThreshold.get();
        int high = Math.max(medium + 1, highThreshold.get());
        String risk = score >= high ? "HIGH" : score >= medium ? "MEDIUM" : "LOW";

        if (showDetails.get()) {
            info("Chunk [%d, %d] | block entities: %d | storage-like: %d | densest cluster: %d | score: %d | heuristic: %s",
                chunkX, chunkZ, total, storageLike, maxCluster, score, risk);
        }
    }
}
