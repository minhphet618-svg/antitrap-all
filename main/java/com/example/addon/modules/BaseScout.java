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
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.chunk.WorldChunk;

import java.util.HashMap;
import java.util.Map;

public class BaseScout extends Module {
    private final SettingGroup sgScan = settings.createGroup("Tìm vị trí");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Bán kính quét")
        .description("Khoảng cách tối đa tính từ nơi bật quét. Chỉ quét chunk đã được tải khi bạn đi qua.")
        .defaultValue(5000).min(128).sliderMax(5000).build());

    private final Setting<Integer> plantRiskHeight = sgScan.add(new IntSetting.Builder()
        .name("Chiều cao cây cảnh báo")
        .description("Cây tre, mía, xương rồng hoặc tảo bẹ cao từ mức này sẽ làm chunk chuyển đỏ.")
        .defaultValue(5).min(3).sliderMax(16).build());

    private final Setting<Integer> blockEntityRisk = sgScan.add(new IntSetting.Builder()
        .name("Ngưỡng block entity")
        .description("Số block entity từ mức này sẽ làm chunk chuyển đỏ.")
        .defaultValue(4).min(1).sliderMax(20).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo khi có chunk mới")
        .description("Thông báo kết quả đánh giá khi ghi nhận chunk mới.")
        .defaultValue(false).build());

    private final Setting<Boolean> showChunks = sgRender.add(new BoolSetting.Builder()
        .name("Tô màu toàn bộ vùng đã quét")
        .description("Tô một mảng lớn trên mặt đất: xanh là ít dấu hiệu rủi ro, đỏ là có dấu hiệu đáng ngờ.")
        .defaultValue(true).build());

    private final Setting<SettingColor> safeFill = sgRender.add(new ColorSetting.Builder()
        .name("Xanh an toàn - nền")
        .defaultValue(new SettingColor(0, 190, 35, 65)).build());

    private final Setting<SettingColor> safeLine = sgRender.add(new ColorSetting.Builder()
        .name("Xanh an toàn - viền")
        .defaultValue(new SettingColor(0, 230, 55, 230)).build());

    private final Setting<SettingColor> riskFill = sgRender.add(new ColorSetting.Builder()
        .name("Đỏ cảnh báo - nền")
        .defaultValue(new SettingColor(230, 20, 20, 75)).build());

    private final Setting<SettingColor> riskLine = sgRender.add(new ColorSetting.Builder()
        .name("Đỏ cảnh báo - viền")
        .defaultValue(new SettingColor(255, 35, 25, 240)).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private int originX, originZ;
    private boolean hasOrigin;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "Tô xanh các chunk ít dấu hiệu rủi ro và tô đỏ chunk có dấu hiệu cây/tảo bẹ cao hoặc nhiều block entity. Chỉ đánh giá chunk đã tải; không bảo đảm tránh bị dò.");
    }

    @Override
    public void onActivate() {
        scanned.clear();
        hasOrigin = false;
        lastChunkX = Integer.MIN_VALUE;
        lastChunkZ = Integer.MIN_VALUE;
    }

    @EventHandler
    private void onRender3d(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        int cx = mc.player.getBlockX() >> 4;
        int cz = mc.player.getBlockZ() >> 4;
        if (!hasOrigin) {
            originX = mc.player.getBlockX();
            originZ = mc.player.getBlockZ();
            hasOrigin = true;
            info("Bắt đầu tìm vị trí xây base. Bán kính: %d block.", radius.get());
        }

        if (cx != lastChunkX || cz != lastChunkZ) {
            lastChunkX = cx;
            lastChunkZ = cz;
            int dx = (cx << 4) + 8 - originX;
            int dz = (cz << 4) + 8 - originZ;
            if ((long) dx * dx + (long) dz * dz <= (long) radius.get() * radius.get()) {
                WorldChunk chunk = mc.world.getChunk(cx, cz);
                Candidate candidate = evaluate(chunk, cx, cz);
                scanned.put(chunkKey(cx, cz), candidate);
                if (showDetails.get()) {
                    info("Chunk [%d, %d] | %s | Độ gồ ghề: %d | Cột cây/tảo cao: %d | Block entity: %d",
                        cx, cz, candidate.risky ? "ĐỎ - CẢNH BÁO" : "XANH - ÍT DẤU HIỆU RỦI RO",
                        candidate.roughness, candidate.tallPlantColumns, candidate.blockEntities);
                }
            }
        }

        if (showChunks.get()) {
            for (Candidate candidate : scanned.values()) {
                Color fill = candidate.risky ? riskFill.get() : safeFill.get();
                Color line = candidate.risky ? riskLine.get() : safeLine.get();
                Box area = new Box(candidate.x * 16.0, candidate.y + 0.02, candidate.z * 16.0,
                    candidate.x * 16.0 + 16.0, candidate.y + 0.18, candidate.z * 16.0 + 16.0);
                event.renderer.box(area, fill, line, ShapeMode.Both, 0);
            }
        }
    }

    private Candidate evaluate(WorldChunk chunk, int cx, int cz) {
        int[] heights = new int[9];
        int[][] offsets = {{2,2},{8,2},{14,2},{2,8},{8,8},{14,8},{2,14},{8,14},{14,14}};
        for (int i = 0; i < offsets.length; i++) {
            heights[i] = mc.world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE,
                (cx << 4) + offsets[i][0], (cz << 4) + offsets[i][1]);
        }
        int min = heights[0], max = heights[0];
        for (int h : heights) { min = Math.min(min, h); max = Math.max(max, h); }
        int roughness = max - min;
        int blockEntities = chunk.getBlockEntities().size();
        int tallPlantColumns = countTallPlantColumns(cx, cz);
        int centerY = heights[4];

        // Heuristic only: these patterns can be natural and do not prove a player has found the area.
        boolean risky = tallPlantColumns > 0 || blockEntities >= blockEntityRisk.get() || roughness >= 12;
        return new Candidate(cx, cz, centerY, roughness, blockEntities, tallPlantColumns, risky);
    }

    private int countTallPlantColumns(int cx, int cz) {
        int count = 0;
        int bottomY = mc.world.getBottomY();
        int topY = mc.world.getTopY();
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int tallest = 0;
                for (int y = bottomY; y < topY; y++) {
                    pos.set((cx << 4) + x, y, (cz << 4) + z);
                    Block block = mc.world.getBlockState(pos).getBlock();
                    if (!isFastGrowingPlant(block)) continue;

                    int height = 0;
                    while (y + height < topY) {
                        pos.set((cx << 4) + x, y + height, (cz << 4) + z);
                        if (!isFastGrowingPlant(mc.world.getBlockState(pos).getBlock())) break;
                        height++;
                    }
                    tallest = Math.max(tallest, height);
                    y += Math.max(0, height - 1);
                }
                if (tallest >= plantRiskHeight.get()) count++;
            }
        }
        return count;
    }

    private boolean isFastGrowingPlant(Block block) {
        return block == Blocks.BAMBOO
            || block == Blocks.SUGAR_CANE
            || block == Blocks.CACTUS
            || block == Blocks.KELP
            || block == Blocks.KELP_PLANT;
    }

    private long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private record Candidate(int x, int z, int y, int roughness, int blockEntities,
                             int tallPlantColumns, boolean risky) {}

    @Override
    public void onDeactivate() {
        if (!scanned.isEmpty()) {
            long red = scanned.values().stream().filter(c -> c.risky).count();
            long green = scanned.size() - red;
            info("Đã đánh giá %d chunk: %d vùng xanh, %d vùng đỏ. Màu chỉ là ước lượng, không phải bảo đảm an toàn.",
                scanned.size(), green, red);
        }
    }
}
