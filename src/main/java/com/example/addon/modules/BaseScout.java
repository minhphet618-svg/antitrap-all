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

// Build verification: live chunk scanning follows the player's travelled path.
public class BaseScout extends Module {
    private static final int TARGET_SIZE = 30;
    private static final int MAX_RESULTS = 5;
    private static final int SAMPLE_STEP = 4;

    private final SettingGroup sgRules = settings.createGroup("Quy tắc máy chủ");
    private final SettingGroup sgScan = settings.createGroup("Phát hiện");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");
    private final SettingGroup sgNotify = settings.createGroup("Thông báo");

    private final Setting<Integer> radius = sgScan.add(new IntSetting.Builder()
        .name("Phạm vi tìm kiếm")
        .description("Giới hạn khoảng cách tìm kiếm tính từ vị trí bật module.")
        .defaultValue(5000).min(128).sliderMax(10000).build());

    private final Setting<Integer> scoreLimit = sgScan.add(new IntSetting.Builder()
        .name("Ngưỡng khoang trống")
        .description("Số điểm mẫu tối thiểu có khoang trống dưới lòng đất (tối đa 64).")
        .defaultValue(48).min(16).sliderMax(64).build());

    private final Setting<Integer> viewChunks = sgRules.add(new IntSetting.Builder()
        .name("Tầm quét chunk").description("Số chunk xung quanh người chơi được kiểm tra theo từng lượt.")
        .defaultValue(5).min(1).sliderMax(12).build());

    private final Setting<Integer> scansPerTick = sgRules.add(new IntSetting.Builder()
        .name("Chunk mỗi lượt").description("Giới hạn số chunk xử lý trong mỗi khung hình để giảm giật.")
        .defaultValue(2).min(1).sliderMax(8).build());

    private final Setting<Boolean> avoidFluids = sgScan.add(new BoolSetting.Builder()
        .name("Loại khu vực có chất lỏng").defaultValue(true).build());

    private final Setting<Boolean> avoidBlockEntities = sgScan.add(new BoolSetting.Builder()
        .name("Tránh chunk có block entity").description("Ưu tiên khu vực ít dấu hiệu công trình hoặc kho chứa.")
        .defaultValue(true).build());

    private final Setting<Boolean> chatNotify = sgNotify.add(new BoolSetting.Builder()
        .name("Thông báo kết quả trong chat").defaultValue(true).build());

    private final Setting<Boolean> showLabels = sgRender.add(new BoolSetting.Builder()
        .name("Hiện nhãn khu vực").defaultValue(true).build());

    private final Setting<Boolean> showDetails = sgScan.add(new BoolSetting.Builder()
        .name("Báo cáo kết quả")
        .defaultValue(true).build());

    private final Setting<Boolean> showTrace = sgRender.add(new BoolSetting.Builder()
        .name("Trace chỉ đường").defaultValue(true).build());

    private final Setting<Boolean> showBest = sgRender.add(new BoolSetting.Builder()
        .name("Đánh dấu 5 khu vực tốt").defaultValue(true).build());

    private final Setting<SettingColor> bestFill = sgRender.add(new ColorSetting.Builder()
        .name("Màu nền khu xây được (xanh)").defaultValue(new SettingColor(0, 220, 70, 45)).build());

    private final Setting<SettingColor> bestLine = sgRender.add(new ColorSetting.Builder()
        .name("Màu viền khu xây được (xanh)").defaultValue(new SettingColor(0, 255, 80, 240)).build());

    private final Setting<SettingColor> traceColor = sgRender.add(new ColorSetting.Builder()
        .name("Màu trace").defaultValue(new SettingColor(0, 255, 80, 255)).build());

    private final Map<Long, Candidate> scanned = new HashMap<>();
    private final List<Candidate> bestCandidates = new ArrayList<>();
    private int originX, originZ;
    private boolean hasOrigin;
    private int lastChunkX = Integer.MIN_VALUE, lastChunkZ = Integer.MIN_VALUE;
    private final List<int[]> scanOrder = new ArrayList<>();
    private int orderCenterX = Integer.MIN_VALUE, orderCenterZ = Integer.MIN_VALUE;
    private int scanCursor;

    public BaseScout() {
        super(AddonTemplate.CATEGORY, "tim-cho-xay-base",
            "ChunkBase: tim khoang trong duoi long dat va danh dau xanh khu vuc co the xay base.");
    }

    @Override
    public void onActivate() {
        scanned.clear();
        bestCandidates.clear();
        hasOrigin = false;
        lastChunkX = Integer.MIN_VALUE;
        lastChunkZ = Integer.MIN_VALUE;
        scanOrder.clear();
        scanCursor = 0;
        orderCenterX = Integer.MIN_VALUE;
        orderCenterZ = Integer.MIN_VALUE;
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

        // Arrow-style rolling scan: inspect nearby chunks in distance order.
        if (cx != orderCenterX || cz != orderCenterZ || scanOrder.isEmpty()) {
            rebuildScanOrder(cx, cz);
            orderCenterX = cx;
            orderCenterZ = cz;
            scanCursor = 0;
        }
        int budget = scansPerTick.get();
        while (budget-- > 0 && scanCursor < scanOrder.size()) {
            int[] pos = scanOrder.get(scanCursor++);
            scanChunk(pos[0], pos[1]);
        }
        lastChunkX = cx;
        lastChunkZ = cz;

        if (bestCandidates.isEmpty()) return;
        Candidate best = bestCandidates.get(0);
        if (showBest.get() || showLabels.get()) {
            int count = Math.min(MAX_RESULTS, bestCandidates.size());
            for (int i = 0; i < count; i++) {
                Candidate c = bestCandidates.get(i);
                if (c.clearSamples < scoreLimit.get()) continue;
                double x = (c.x << 4) + 8.0;
                double z = (c.z << 4) + 8.0;
                double half = TARGET_SIZE / 2.0;
                double y = c.y + 0.04 + i * 0.01;
                if (showBest.get()) event.renderer.box(x - half, y, z - half, x + half, y + 0.15, z + half,
                    bestFill.get(), bestLine.get(), ShapeMode.Both, 0);
            }
        }
        if (showTrace.get() && best.clearSamples >= scoreLimit.get()) {
            double x = (best.x << 4) + 8.0;
            double z = (best.z << 4) + 8.0;
            event.renderer.line(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(),
                x, best.y + 0.6, z, traceColor.get());
        }
    }

    private void rebuildScanOrder(int centerX, int centerZ) {
        scanOrder.clear();
        int r = viewChunks.get();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) scanOrder.add(new int[]{centerX + x, centerZ + z});
        }
        scanOrder.sort(Comparator.comparingInt(p -> {
            int dx = p[0] - centerX, dz = p[1] - centerZ;
            return dx * dx + dz * dz;
        }));
    }

    private void scanTravelledChunks(int x0, int z0, int x1, int z1) {
        int dx = Math.abs(x1 - x0);
        int dz = Math.abs(z1 - z0);
        int sx = x0 < x1 ? 1 : -1;
        int sz = z0 < z1 ? 1 : -1;
        int err = dx - dz;
        int x = x0;
        int z = z0;
        while (true) {
            scanChunk(x, z);
            if (x == x1 && z == z1) break;
            int twiceErr = err * 2;
            if (twiceErr > -dz) { err -= dz; x += sx; }
            if (twiceErr < dx) { err += dx; z += sz; }
        }
    }

    private void scanChunk(int cx, int cz) {
        int dx = (cx << 4) + 8 - originX;
        int dz = (cz << 4) + 8 - originZ;
        if ((long) dx * dx + (long) dz * dz > (long) radius.get() * radius.get()) return;
        if (scanned.containsKey(chunkKey(cx, cz))) return;
        WorldChunk chunk = mc.world.getChunk(cx, cz);
        Candidate candidate = evaluate(chunk, cx, cz);
        scanned.put(chunkKey(cx, cz), candidate);
        rebuildRanking();
        if (showDetails.get() && !candidate.rejected && chatNotify.get()) {
            info("Tim thay khu vuc tiem nang: X=%d Y=%d Z=%d | diem %d/64",
                (cx << 4) + 8, candidate.y, (cz << 4) + 8, candidate.clearSamples);
        }
    }

    private Candidate evaluate(WorldChunk chunk, int cx, int cz) {
        // Quet vung 30x30 quanh tam chunk. Moi diem tim mot khoang rong
        // nam sau mat dat it nhat 8 block, co nen cung va 4 block chieu cao.
        int[][] offsets = new int[64][2];
        int index = 0;
        for (int x = 1; x <= 15; x += 2) {
            for (int z = 1; z <= 15; z += 2) {
                offsets[index][0] = x;
                offsets[index][1] = z;
                index++;
            }
        }

        int bestClear = 0;
        int bestY = mc.world.getBottomY() + 8;
        int bestFluids = Integer.MAX_VALUE;
        int bottom = mc.world.getBottomY() + 5;
        int centerX = (cx << 4) + 8;
        int centerZ = (cz << 4) + 8;
        int scanTop = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, centerX, centerZ) - 6;

        // Tien hanh theo tung cao do de tim khoang ngầm co nhieu diem
        // cung nam tren mot mat san tuong doi dong deu.
        for (int y = bottom; y <= scanTop; y += 2) {
            int clear = 0;
            int fluids = 0;
            int floorHits = 0;

            for (int[] offset : offsets) {
                int x = (cx << 4) + offset[0];
                int z = (cz << 4) + offset[1];
                int surfaceY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                if (surfaceY - y < 8) continue;

                BlockPos floorPos = new BlockPos(x, y - 1, z);
                BlockState floor = mc.world.getBlockState(floorPos);
                BlockState feet = mc.world.getBlockState(new BlockPos(x, y, z));
                BlockState head = mc.world.getBlockState(new BlockPos(x, y + 1, z));
                BlockState upper = mc.world.getBlockState(new BlockPos(x, y + 2, z));
                BlockState top = mc.world.getBlockState(new BlockPos(x, y + 3, z));

                boolean solidFloor = floor.isSolidBlock(mc.world, floorPos);
                boolean openSpace = feet.isAir() && head.isAir() && upper.isAir() && top.isAir();
                if (solidFloor) floorHits++;
                if (solidFloor && openSpace) {
                    clear++;
                    if (!feet.getFluidState().isEmpty() || !head.getFluidState().isEmpty()) fluids++;
                }
            }

            if (clear > bestClear || (clear == bestClear && fluids < bestFluids)) {
                bestClear = clear;
                bestY = y;
                bestFluids = fluids;
            }
        }

        int blockEntityCount = chunk.getBlockEntities().size();
        boolean rejected = bestClear < scoreLimit.get()
            || (avoidFluids.get() && bestFluids > Math.max(2, bestClear / 8))
            || (avoidBlockEntities.get() && blockEntityCount > 0);
        String reason = bestClear < scoreLimit.get()
            ? "khong co khoang ngam du rong va thoang"
            : (avoidFluids.get() && bestFluids > Math.max(2, bestClear / 8)
                ? "co nuoc/dung nham" : (blockEntityCount > 0 ? "co block entity" : ""));

        int score = 64 - bestClear + Math.max(0, bestFluids);
        if (rejected) score += 10000;
        return new Candidate(cx, cz, bestY, score, 0, bestFluids == Integer.MAX_VALUE ? 0 : bestFluids,
            blockEntityCount, bestClear, rejected, reason);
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
    public String getInfoString() { return scanned.size() + " chunks"; }

    @Override
    public void onDeactivate() {
        if (bestCandidates.isEmpty()) {
            info("Chua tim thay khu vuc dat yeu cau. Hay di chuyen de tai them chunk.");
            return;
        }
        info("Da quet %d chunk. Cac khoang ngam tot nhat:", scanned.size());
        for (int i = 0; i < bestCandidates.size(); i++) {
            Candidate c = bestCandidates.get(i);
            info("#%d X=%d Y=%d Z=%d | Khoang thoang %d/64",
                i + 1, (c.x << 4) + 8, c.y, (c.z << 4) + 8, c.clearSamples);
        }
    }
}
