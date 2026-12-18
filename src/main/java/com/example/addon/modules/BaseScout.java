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

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

public class BaseScout extends Module {
    private final SettingGroup sgScan = settings.createGroup("Tìm vị trí");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Bán kính quét")
        .description("Khoảng cách tối đa tính từ nơi bật quét. Chỉ quét chunk bạn thực sự đi qua.")
        .defaultValue(5000).min(128).sliderMax(5000).build());

    private final Setting<Integer> topCount = sgScan.add(new IntSetting.Builder()
        .name("Số vị trí đề xuất")
        .description("Số vị trí tốt nhất hiển thị trong báo cáo.")
        .defaultValue(5).min(1).sliderMax(10).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo khi có chunk mới")
        .description("Thông báo khi ghi nhận một chunk mới trong phạm vi quét.")
        .defaultValue(false).build());

    private final Setting<Boolean> showBest = sgRender.add(new BoolSetting.Builder()
        .name("Đánh dấu vị trí tốt nhất")
        .description("Vẽ viền quanh chunk có điểm phù hợp cao nhất đã quét.")
        .defaultValue(true).build());

    private final Setting<SettingColor> bestColor = sgRender.add(new ColorSetting.Builder()
        .name("Màu vị trí đề xuất")
        .defaultValue(Color.GREEN).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private int originX, originZ;
    private boolean hasOrigin;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "Quét dần chunk bạn đi qua trong bán kính 5.000 block và xếp hạng địa hình phù hợp để xây base. Không thể xác nhận chunk chưa tải hoặc bảo đảm tránh ESP.");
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
                    info("Đã quét chunk [%d, %d] | Điểm phù hợp: %d | Địa hình gồ ghề: %d | Block entity: %d",
                        cx, cz, candidate.score, candidate.roughness, candidate.blockEntities);
                }
            }
        }

        if (showBest.get() && !scanned.isEmpty()) {
            Candidate best = scanned.values().stream().min(Comparator.comparingInt(c -> c.score)).orElse(null);
            if (best != null) {
                Box box = new Box(best.x * 16.0, best.y, best.z * 16.0,
                    best.x * 16.0 + 16.0, best.y + 1.0, best.z * 16.0 + 16.0);
                event.renderer.box(box, bestColor.get(), bestColor.get(), ShapeMode.Lines, 0);
            }
        }
    }

    private Candidate evaluate(WorldChunk chunk, int cx, int cz) {
        int[] heights = new int[9];
        int[][] offsets = {{2,2},{8,2},{14,2},{2,8},{8,8},{14,8},{2,14},{8,14},{14,14}};
        for (int i = 0; i < offsets.length; i++) {
            heights[i] = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE,
                (cx << 4) + offsets[i][0], (cz << 4) + offsets[i][1]);
        }
        int min = heights[0], max = heights[0], sum = 0;
        for (int h : heights) { min = Math.min(min, h); max = Math.max(max, h); sum += h; }
        int roughness = max - min;
        int blockEntities = chunk.getBlockEntities().size();

        // Lower score is better: prefer flatter chunks with fewer existing block entities.
        int score = roughness * 3 + blockEntities * 5;
        int centerY = heights[4];
        return new Candidate(cx, cz, centerY, score, roughness, blockEntities);
    }

    private long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private record Candidate(int x, int z, int y, int score, int roughness, int blockEntities) {}

    @Override
    public void onDeactivate() {
        if (!scanned.isEmpty()) {
            Candidate best = scanned.values().stream().min(Comparator.comparingInt(c -> c.score)).orElseThrow();
            info("Đã ghi nhận %d chunk. Vị trí tốt nhất hiện tại: X=%d, Y=%d, Z=%d | Điểm: %d",
                scanned.size(), (best.x << 4) + 8, best.y, (best.z << 4) + 8, best.score);
        }
    }
}
