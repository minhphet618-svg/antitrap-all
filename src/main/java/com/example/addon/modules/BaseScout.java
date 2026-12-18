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
    private static final int SAMPLE_STEP = 4;

    private final SettingGroup sgScan = settings.createGroup("Tìm vị trí");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Bán kính quét")
        .description("Phạm vi tính từ lúc bật module. Chỉ đánh giá chunk đã tải khi người chơi đi qua.")
        .defaultValue(5000).min(128).sliderMax(5000).build());

    private final Setting<Integer> scoreLimit = sgScan.add(new IntSetting.Builder()
        .name("Điểm tối đa")
        .description("Chỉ đánh dấu khu vực đạt điểm này trở xuống; điểm thấp hơn tốt hơn.")
        .defaultValue(45).min(5).sliderMax(200).build());

    private final Setting<Boolean> avoidFluids = sgScan.add(new BoolSetting.Builder()
        .name("Tránh nước và dung nham")
        .defaultValue(true).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo kết quả")
        .defaultValue(true).build());

    private final Setting<Boolean> showTrace = sgRender.add(new BoolSetting.Builder()
        .name("Trace chỉ đường").defaultValue(true).build());

    private final Setting<Boolean> showBest = sgRender.add(new BoolSetting.Builder()
        .name("Đánh dấu 5 khu vực tốt").defaultValue(true).build());

    private final Setting<SettingColor> bestFill = sgRender.add(new ColorSetting.Builder()
        .name("Màu nền").defaultValue(new SettingColor(0, 255, 65, 55)).build());

    private final Setting<SettingColor> bestLine = sgRender.add(new ColorSetting.Builder()
        .name("Màu viền").defaultValue(new SettingColor(0, 255, 45, 230)).build());

    private final Setting<SettingColor> traceColor = sgRender.add(new ColorSetting.Builder()
        .name("Màu trace").defaultValue(new SettingColor(0, 255, 90, 255)).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private final List<Candidate> bestCandidates = new ArrayList<>();
    private int originX, originZ;
    private boolean hasOrigin;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "Loc kelp, amethyst, hang, to ong va khu vuc khong du rong; xep hang dat phang, thoang de xay base.");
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
            info("Bat dau loc vi tri trong ban kinh %d block. Di chuyen de tai chunk.", radius.get());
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
                    if (candidate.rejected) {
                        info("Bo chunk [%d,%d]: %s", cx, cz, candidate.reason);
                    } else {
                        info("Chunk [%d,%d] dat diem %d | phang %d | thoang %d/49",
                            cx, cz, candidate.score, candidate.roughness, candidate.clearSamples);
                    }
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
        int clearSamples = 0;
        int kelpHits = 0;
        int amethystHits = 0;
        int hiveHits = 0;
        int roofHits = 0;
        int samples = 0;
        int[][] offsets = new int[49][2];
        int index = 0;
        for (int x = 1; x < 16; x += SAMPLE_STEP) {
            for (int z = 1; z < 16; z += SAMPLE_STEP) {
                offsets[index][0] = x;
                offsets[index][1] = z;
                index++;
            }
        }

        for (int[] offset : offsets) {
            int x = (cx << 4) + offset[0];
            int z = (cz << 4) + offset[1];
            int surfaceY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
            min = Math.min(min, surfaceY);
            max = Math.max(max, surfaceY);
            samples++;

            BlockPos surface = new BlockPos(x, surfaceY - 1, z);
            BlockState floor = mc.world.getBlockState(surface);
            BlockState feet = mc.world.getBlockState(surface.up());
            BlockState head = mc.world.getBlockState(surface.up(2));
            if (floor.getFluidState().isStill() || !floor.getFluidState().isEmpty()
                || !feet.getFluidState().isEmpty()) fluids++;
            if (!feet.isAir() || !head.isAir()) lowClearance++;
            else clearSamples++;

            // Kiem tra cac khoi dac trung trong vung dat va duoi mat dat.
            for (int y = Math.max(mc.world.getBottomY(), surfaceY - 28);
                 y <= Math.min(mc.world.getTopY(), surfaceY + 2); y++) {
                BlockState state = mc.world.getBlockState(new BlockPos(x, y, z));
                if (state.isOf(Blocks.KELP) || state.isOf(Blocks.KELP_PLANT)) kelpHits++;
                if (isAmethyst(state)) amethystHits++;
                if (state.isOf(Blocks.BEE_NEST) || state.isOf(Blocks.BEEHIVE)) hiveHits++;
            }

            // Neu co tran da/khong khi bi bi kin ngay tren mat dat, xem la khu vuc dang hang.
            boolean roof = false;
            for (int y = surfaceY + 1; y <= surfaceY + 12; y++) {
                BlockState above = mc.world.getBlockState(new BlockPos(x, y, z));
                if (above.isOpaque()) {
                    roof = true;
                    break;
                }
            }
            if (roof) roofHits++;
        }

        int roughness = max - min;
        int blockEntities = chunk.getBlockEntities().size();
        int score = roughness * 3 + blockEntities * 5 + lowClearance * 3;
        if (avoidFluids.get()) score += fluids * 12;

        String reason = "";
        if (kelpHits > 0) reason = "co kelp / vung kelp";
        else if (amethystHits > 0) reason = "co amethyst geode/tinh the";
        else if (hiveHits > 0) reason = "co to ong / to ong nuoi";
        else if (roofHits >= 10) reason = "dia hinh bi che tran, nghi la hang";
        else if (fluids >= 8) reason = "qua nhieu nuoc/dung nham";
        else if (clearSamples < 35) reason = "khong du khoang trong de xay";
        else if (roughness > 12) reason = "mat dat qua doc/ghe ghom";

        boolean rejected = !reason.isEmpty();
        if (rejected) score += 10000;
        int centerY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, (cx << 4) + 8, (cz << 4) + 8);
        return new Candidate(cx, cz, centerY, score, roughness, fluids, blockEntities,
            clearSamples, rejected, reason);
    }

    private boolean isAmethyst(BlockState state) {
        return state.isOf(Blocks.AMETHYST_BLOCK)
            || state.isOf(Blocks.BUDDING_AMETHYST)
            || state.isOf(Blocks.AMETHYST_CLUSTER)
            || state.isOf(Blocks.SMALL_AMETHYST_BUD)
            || state.isOf(Blocks.MEDIUM_AMETHYST_BUD)
            || state.isOf(Blocks.LARGE_AMETHYST_BUD)
            || state.isOf(Blocks.CALCITE);
    }

    private void rebuildRanking() {
        bestCandidates.clear();
        for (Candidate candidate : scanned.values()) {
            if (!candidate.rejected) bestCandidates.add(candidate);
        }
        bestCandidates.sort(Comparator.comparingInt(c -> c.score));
        if (bestCandidates.size() > MAX_RESULTS) {
            bestCandidates.subList(MAX_RESULTS, bestCandidates.size()).clear();
        }
    }

    private long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private record Candidate(int x, int z, int y, int score, int roughness, int fluids,
                             int blockEntities, int clearSamples, boolean rejected, String reason) {}

    @Override
    public void onDeactivate() {
        if (bestCandidates.isEmpty()) {
            info("Chua tim thay khu vuc dat yeu cau. Hay di chuyen de tai them chunk.");
            return;
        }
        info("Da loc %d chunk. Cac khu vuc tot nhat:", scanned.size());
        for (int i = 0; i < bestCandidates.size(); i++) {
            Candidate c = bestCandidates.get(i);
            info("#%d X=%d Y=%d Z=%d | Diem %d | Trong %d/49",
                i + 1, (c.x << 4) + 8, c.y, (c.z << 4) + 8, c.score, c.clearSamples);
        }
    }
}
