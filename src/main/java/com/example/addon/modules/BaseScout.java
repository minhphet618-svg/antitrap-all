package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

public class BaseScout extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("chunk-color")
        .description("Color used to outline the chunk you are standing in.")
        .defaultValue(Color.MAGENTA)
        .build()
    );

    private int lastChunkX = Integer.MIN_VALUE;
    private int lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "base-scout", "Shows your current chunk and its block-entity count as a basic base-location heuristic.");
    }

    @EventHandler
    private void onRender3d(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        int chunkX = mc.player.getBlockX() >> 4;
        int chunkZ = mc.player.getBlockZ() >> 4;

        if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
            lastChunkX = chunkX;
            lastChunkZ = chunkZ;

            WorldChunk chunk = mc.world.getChunk(chunkX, chunkZ);
            int blockEntities = chunk.getBlockEntities().size();
            String risk = blockEntities == 0 ? "LOW" : blockEntities <= 3 ? "MEDIUM" : "HIGH";

            info("Chunk [%d, %d] - %d block entities - heuristic: %s", chunkX, chunkZ, blockEntities, risk);
        }

        double minX = chunkX * 16.0;
        double minZ = chunkZ * 16.0;
        Box chunkBox = new Box(
            minX, mc.world.getBottomY(), minZ,
            minX + 16.0, mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, (chunkX << 4) + 8, (chunkZ << 4) + 8), minZ + 16.0
        );

        event.renderer.box(chunkBox, color.get(), color.get(), ShapeMode.Lines, 0);
    }
}
