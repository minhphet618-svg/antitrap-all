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
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BaseScout extends Module {
    private static final int TARGET_SIZE = 30;
    private static final int MAX_RESULTS = 5;

    private final SettingGroup sgScan = settings.createGroup("Tìm vị trí");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Bán kính quét")
        .description("Phạm vi tính từ lúc bật module. Chỉ đánh giá chunk đã được tải khi người chơi đi qua.")
        .defaultValue(5000).min(128).sliderMax(5000).build());

    private final Setting<Integer> scoreLimit = sgScan.add(new IntSetting.Builder()
        .name("Điểm tối đa")
        .description("Chỉ đánh dấu khu vực có điểm bằng hoặc thấp hơn mức này; điểm thấp tốt hơn.")
        .defaultValue(45).min(5).sliderMax(200).build());

    private final Setting<Boolean> avoidFluids = sgScan.add(new BoolSetting.Builder()
        .name("Ưu tiên tránh nước và dung nham")
        .description("Trừ điểm mạnh nếu khu vực có nước hoặc dung nham tại mặt địa hình.")
        .defaultValue(true).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo kết quả")
        .description("Hiện điểm và đánh giá của chunk mới được quét trong chat.")
        .defaultValue(false).build());

    private final Setting<Boolean> showTrace = sgRender.add(new BoolSetting.Builder()
        .name("Trace chỉ đường")
        .description("Vẽ đường tới khu vực tốt nhất.")
        .defaultValue(true).build());

    private final Setting<Boolean> showBest = sgRender.add(new BoolSetting.Builder()
        .name("Đánh dấu 5 khu vực tốt")
        .description("Hiển thị tối đa 5 khu vực có điểm thấp nhất đã tìm được.")
        .defaultValue(true).build());

    private final Setting<SettingColor> bestFill = sgRender.add(new ColorSetting.Builder()
        .name("Màu nền")
        .defaultValue(new SettingColor(0, 255, 65, 55)).build());

    private final Setting<SettingColor> bestLine = sgRender.add(new ColorSetting.Builder()
        .name("Màu viền")
        .defaultValue(new SettingColor(0, 255, 45, 230)).build());

    private final Setting<SettingColor> traceColor = sgRender.add(new ColorSetting.Builder()
        .name("Màu trace")
        .defaultValue(new SettingColor(0, 255, 90, 255)).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private final List<Candidate> bestCandidates = new ArrayList<>();
    private int originX, originZ;
    private boolean hasOrigin;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "Tìm và xếp hạng tối đa 5 chunk đã tải theo độ phẳng, khoảng trống, chất lỏng và block entity. Không bảo đảm an toàn tuyệt đối.");
    }

    @Override
    public void onActivate() {
        scanned.clear();
        bestCandidates.clear();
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
            info("Bắt đầu dò base trong bán kính %d block. Hãy di chuyển để tải và đánh giá chunk.", radius.get());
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
                rebuildRanking();
                if (showDetails.get()) {
                    info("Chunk [%d, %d] | Điểm %d | Gồ ghề %d | Chất lỏng %d | Block entity %d",
                        cx, cz, candidate.score, candidate.roughness, candidate.fluids, candidate.blockEntities);
                }
                if (bestCandidates.size() == 1 && candidate.score <= scoreLimit.get()) {
                    info("Đã tìm thấy khu vực tiềm năng đầu tiên: X=%d Z=%d (điểm %d).",
                        (candidate.x << 4) + 8, (candidate.z << 4) + 8, candidate.score);
                }
            }
        }

        if (bestCandidates.isEmpty()) return;
        Candidate best = bestCandidates.get(0);
        if (showBest.get()) {
            int count = Math.min(MAX_RESULTS, bestCandidates.size());
            for (int i = 0; i < count; i++) {
                Candidate c = bestCandidates.get(i);
                if (c.score > scoreLimit.get()) continue;
                double x = (c.x << 4) + 8.0;
                double z = (c.z << 4) + 8.0;
                double half = TARGET_SIZE / 2.0;
                double y = c.y + 0.04 + i * 0.01;
                event.renderer.box(x - half, y, z - half, x + half, y + 0.15, z + half,
                    bestFill.get(), bestLine.get(), ShapeMode.Both, 0);
            }
        }
        if (showTrace.get() && best.score <= scoreLimit.get()) {
            double x = (best.x << 4) + 8.0;
            double z = (best.z << 4) + 8.0;
            event.renderer.line(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                x, best.y + 0.6, z, traceColor.get());
        }
    }

    private Candidate evaluate(WorldChunk chunk, int cx, int cz) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int fluids = 0;
        int lowClearance = 0;
        int[][] offsets = {
            {1, 1}, {4, 1}, {7, 1}, {10, 1}, {13, 1},
            {1, 4}, {4, 4}, {7, 4}, {10, 4}, {13, 4},
            {1, 7}, {4, 7}, {7, 7}, {10, 7}, {13, 7},
            {1, 10}, {4, 10}, {7, 10}, {10, 10}, {13, 10},
            {1, 13}, {4, 13}, {7, 13}, {10, 13}, {13, 13}
        };

        for (int[] offset : offsets) {
            int x = (cx << 4) + offset[0];
            int z = (cz << 4) + offset[1];
            int surfaceY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
            min = Math.min(min, surfaceY);
            max = Math.max(max, surfaceY);

            BlockPos surface = new BlockPos(x, surfaceY - 1, z);
            BlockState floor = mc.world.getBlockState(surface);
            BlockState feet = mc.world.getBlockState(surface.up());
            BlockState head = mc.world.getBlockState(surface.up(2));
            if (floor.isOf(Blocks.WATER) || floor.isOf(Blocks.LAVA)
                || feet.isOf(Blocks.WATER) || feet.isOf(Blocks.LAVA)) fluids++;
            if (!feet.isAir() || !head.isAir()) lowClearance++;
        }

        int roughness = max - min;
        int blockEntities = chunk.getBlockEntities().size();
        int score = roughness * 3 + blockEntities * 5 + lowClearance * 3;
        if (avoidFluids.get()) score += fluids * 12;
        int centerY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, (cx << 4) + 8, (cz << 4) + 8);
        return new Candidate(cx, cz, centerY, score, roughness, fluids, blockEntities);
    }

    private void rebuildRanking() {
        bestCandidates.clear();
        bestCandidates.addAll(scanned.values());
        bestCandidates.sort(Comparator.comparingInt(c -> c.score));
        if (bestCandidates.size() > MAX_RESULTS) {
            bestCandidates.subList(MAX_RESULTS, bestCandidates.size()).clear();
        }
    }

    private long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private record Candidate(int x, int z, int y, int score, int roughness, int fluids, int blockEntities) {}

    @Override
    public void onDeactivate() {
        if (bestCandidates.isEmpty()) {
            info("Chưa có chunk nào được đánh giá. Hãy di chuyển để tải chunk trước khi tắt module.");
            return;
        }
        info("Đã đánh giá %d chunk. Top khu vực: ", scanned.size());
        for (int i = 0; i < bestCandidates.size(); i++) {
            Candidate c = bestCandidates.get(i);
            info("#%d X=%d Y=%d Z=%d | Điểm %d", i + 1, (c.x << 4) + 8, c.y,
                (c.z << 4) + 8, c.score);
        }
    }
}
