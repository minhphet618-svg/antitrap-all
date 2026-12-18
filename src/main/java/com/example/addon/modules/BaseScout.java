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
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

import java.util.HashMap;
import java.util.Map;

public class BaseScout extends Module {
    private static final int TARGET_SIZE = 30;
    private static final int GOOD_SCORE_LIMIT = 30;

    private final SettingGroup sgScan = settings.createGroup("Tìm vị trí");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Bán kính quét")
        .description("Chỉ đánh giá chunk đã được tải khi bạn đi qua; không quét dữ liệu chunk chưa tải.")
        .defaultValue(5000).min(128).sliderMax(5000).build());

    private final Setting<Integer> topCount = sgScan.add(new IntSetting.Builder()
        .name("Ngưỡng điểm vị trí tốt")
        .description("Điểm càng thấp càng phù hợp theo độ phẳng và số block entity; đây chỉ là ước lượng.")
        .defaultValue(GOOD_SCORE_LIMIT).min(5).sliderMax(100).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo chunk đã quét")
        .description("Hiện điểm đánh giá của chunk mới trong chat.")
        .defaultValue(false).build());

    private final Setting<Boolean> showTrace = sgRender.add(new BoolSetting.Builder()
        .name("Trace chỉ đường")
        .description("Vẽ đường từ vị trí người chơi đến vùng được đề xuất.")
        .defaultValue(true).build());

    private final Setting<Boolean> showBest = sgRender.add(new BoolSetting.Builder()
        .name("Tô vùng xanh 30x30")
        .description("Tô nền và viền xanh đậm cho khu vực đề xuất có kích thước 30x30 block.")
        .defaultValue(true).build());

    private final Setting<SettingColor> bestFill = sgRender.add(new ColorSetting.Builder()
        .name("Màu xanh nền")
        .defaultValue(new SettingColor(0, 255, 65, 85)).build());

    private final Setting<SettingColor> bestLine = sgRender.add(new ColorSetting.Builder()
        .name("Màu xanh viền")
        .defaultValue(new SettingColor(0, 255, 45, 255)).build());

    private final Setting<SettingColor> traceColor = sgRender.add(new ColorSetting.Builder()
        .name("Màu trace")
        .defaultValue(new SettingColor(0, 255, 90, 255)).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private Candidate best;
    private int originX, originZ;
    private boolean hasOrigin;
    private boolean announcedGoodSpot;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "Đánh giá chunk đã tải theo độ phẳng và block entity; đánh dấu vùng đề xuất 30x30. Không bảo đảm tránh bị dò hoặc bị cấm.");
    }

    @Override
    public void onActivate() {
        scanned.clear();
        best = null;
        hasOrigin = false;
        announcedGoodSpot = false;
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
            info("Bắt đầu đánh giá vị trí xây base trong bán kính %d block.", radius.get());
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

                if (best == null || candidate.score < best.score) {
                    best = candidate;
                    if (!announcedGoodSpot && candidate.score <= topCount.get()) {
                        announcedGoodSpot = true;
                        info("xây base ở dưới được đó thằng óc");
                    }
                }

                if (showDetails.get()) {
                    info("Chunk [%d, %d] | Điểm: %d | Độ gồ ghề: %d | Block entity: %d",
                        cx, cz, candidate.score, candidate.roughness, candidate.blockEntities);
                }
            }
        }

        if (best == null || best.score > topCount.get()) return;

        double centerX = (best.x << 4) + 8.0;
        double centerZ = (best.z << 4) + 8.0;
        double half = TARGET_SIZE / 2.0;
        double y = best.y + 0.03;

        if (showBest.get()) {
            event.renderer.box(
                centerX - half, y, centerZ - half,
                centerX + half, y + 0.18, centerZ + half,
                bestFill.get(), bestLine.get(), ShapeMode.Both, 0
            );
        }

        if (showTrace.get()) {
            event.renderer.line(
                mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                centerX, y + 0.5, centerZ, traceColor.get()
            );
        }
    }

    private Candidate evaluate(WorldChunk chunk, int cx, int cz) {
        int[][] offsets = {
            {2, 2}, {8, 2}, {14, 2},
            {2, 8}, {8, 8}, {14, 8},
            {2, 14}, {8, 14}, {14, 14}
        };

        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int sum = 0;
        for (int[] offset : offsets) {
            int height = mc.world.getTopY(
                Heightmap.Type.WORLD_SURFACE,
                (cx << 4) + offset[0],
                (cz << 4) + offset[1]
            );
            min = Math.min(min, height);
            max = Math.max(max, height);
            sum += height;
        }

        int roughness = max - min;
        int blockEntities = chunk.getBlockEntities().size();
        int score = roughness * 3 + blockEntities * 5;
        int centerY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, (cx << 4) + 8, (cz << 4) + 8);

        return new Candidate(cx, cz, centerY, score, roughness, blockEntities);
    }

    private long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private record Candidate(int x, int z, int y, int score, int roughness, int blockEntities) {}

    @Override
    public void onDeactivate() {
        if (best != null) {
            info("Đã đánh giá %d chunk. Vị trí đề xuất: X=%d, Y=%d, Z=%d | Điểm: %d",
                scanned.size(), (best.x << 4) + 8, best.y, (best.z << 4) + 8, best.score);
        } else {
            info("Chưa tìm được vị trí đủ điểm trong phạm vi đã quét.");
        }
    }
}
