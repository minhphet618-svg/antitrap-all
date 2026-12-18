package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ButtonSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class BaseGuard extends Module {
    private final SettingGroup scan = settings.createGroup("Quét base");
    private final SettingGroup filters = settings.createGroup("Dấu hiệu A-G");
    private final SettingGroup render = settings.createGroup("ESP và báo cáo");

    private final Setting<Integer> radius = scan.add(new IntSetting.Builder().name("Bán kính chunk")
        .description("Chỉ kiểm tra chunk quanh anh; tối đa 3 chunk.").defaultValue(2).min(1).max(3).sliderMax(3).build());
    private final Setting<Integer> interval = scan.add(new IntSetting.Builder().name("Chu kỳ quét (tick)")
        .defaultValue(40).min(10).sliderMax(200).build());

    private final Setting<Boolean> growth = filters.add(new BoolSetting.Builder().name("A - Cây trồng và dây leo").defaultValue(true).build());
    private final Setting<Boolean> placed = filters.add(new BoolSetting.Builder().name("B - Block đáng chú ý").defaultValue(true).build());
    private final Setting<Boolean> dig = filters.add(new BoolSetting.Builder().name("C - Dấu đào").defaultValue(true).build());
    private final Setting<Boolean> blockEntities = filters.add(new BoolSetting.Builder().name("D - Block entity").defaultValue(true).build());
    private final Setting<Boolean> redstone = filters.add(new BoolSetting.Builder().name("E - Redstone").defaultValue(true).build());
    private final Setting<Boolean> entities = filters.add(new BoolSetting.Builder().name("F - Entity").defaultValue(true).build());
    private final Setting<Boolean> light = filters.add(new BoolSetting.Builder().name("G - Nguồn sáng").defaultValue(true).build());

    private final Setting<Boolean> esp = render.add(new BoolSetting.Builder().name("Hiện ESP").defaultValue(true).build());
    private final Setting<SettingColor> espColor = render.add(new ColorSetting.Builder().name("Màu ESP")
        .defaultValue(new SettingColor(255, 150, 35, 180)).build());
    private final Setting<Integer> maxBoxes = render.add(new IntSetting.Builder().name("Số ESP tối đa")
        .defaultValue(300).min(1).max(300).sliderMax(300).build());
    private final Setting<Boolean> reportButton = render.add(new BoolSetting.Builder().name("Báo cáo khi quét xong")
        .description("Bật để in số dấu hiệu theo chunk vào chat mỗi chu kỳ.").defaultValue(false).build());
    private final Setting<Boolean> showReport = render.add(new BoolSetting.Builder().name("Hiện báo cáo")
        .defaultValue(true).build());

    private final List<Mark> marks = new ArrayList<>();
    private final Map<Long, int[]> counts = new HashMap<>();
    private int tickCounter;
    private int nextChunk;
    private List<int[]> targets = new ArrayList<>();
    private boolean reportPending;

    public BaseGuard() {
        super(AddonTemplate.CATEGORY, "base-guard", "Tự kiểm tra dấu hiệu A-G trong base của anh theo các tiêu chí scanner đã cung cấp.");
        render.add(new ButtonSetting.Builder().name("In báo cáo ngay").description("In số dấu hiệu theo từng chunk đã quét.")
            .onClick(this::printReport).build());
    }

    @Override
    public void onActivate() {
        marks.clear();
        counts.clear();
        tickCounter = 0;
        nextChunk = 0;
        rebuildTargets();
        reportPending = false;
        info("BaseGuard: chỉ kiểm tra chunk đã tải trong bán kính %d chunk.", radius.get());
    }

    private void rebuildTargets() {
        targets = new ArrayList<>();
        if (mc.player == null) return;
        int centerX = mc.player.getBlockX() >> 4;
        int centerZ = mc.player.getBlockZ() >> 4;
        int r = radius.get();
        for (int x = centerX - r; x <= centerX + r; x++) {
            for (int z = centerZ - r; z <= centerZ + r; z++) {
                if (Math.max(Math.abs(x - centerX), Math.abs(z - centerZ)) <= r) targets.add(new int[]{x, z});
            }
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.world == null) return;
        if (++tickCounter < interval.get()) return;
        tickCounter = 0;
        if (targets.isEmpty()) rebuildTargets();
        int processed = 0;
        while (nextChunk < targets.size() && processed < 2) {
            int[] target = targets.get(nextChunk++);
            WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(target[0], target[1]);
            if (chunk != null) scanChunk(chunk, target[0], target[1]);
            processed++;
        }
        if (nextChunk >= targets.size()) {
            nextChunk = 0;
            if (reportPending) printReport();
            reportPending = reportButton.get();
        }
    }

    private void scanChunk(WorldChunk chunk, int cx, int cz) {
        marks.removeIf(m -> m.chunkX == cx && m.chunkZ == cz);
        int[] tally = new int[7];
        int bottom = mc.world.getBottomY();
        int top = mc.world.getTopY();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = bottom; y < top; y++) {
                pos.set((cx << 4) + x, y, (cz << 4) + z);
                BlockState state = chunk.getBlockState(pos);
                String id = Registries.BLOCK.getId(state.getBlock()).getPath();
                int category = classify(id, state, pos, chunk);
                if (category >= 0) {
                    tally[category]++;
                    if (marks.size() < 300) marks.add(new Mark(pos.toImmutable(), category, cx, cz));
                }
            }
        }
        counts.put(key(cx, cz), tally);
        if (showReport.get()) info("BaseGuard quét xong chunk [%d,%d].", cx, cz);
    }

    private int classify(String id, BlockState state, BlockPos pos, WorldChunk chunk) {
        if (growth.get() && (id.equals("kelp") || id.equals("kelp_plant") || id.equals("bamboo") ||
            id.equals("cocoa") || id.equals("sweet_berry_bush") || id.contains("cave_vines") ||
            id.equals("vine") || id.contains("amethyst_cluster") || id.equals("beehive") || id.equals("bee_nest"))) return 0;
        if (placed.get() && ((id.contains("deepslate") && pos.getY() < 20) || id.equals("obsidian") && pos.getY() < 20 ||
            id.equals("cobblestone") && pos.getY() < 0 || id.contains("stairs") && pos.getY() < 0 ||
            id.equals("end_stone") && mc.world.getRegistryKey().getValue().getPath().equals("the_nether"))) return 1;
        if (dig.get() && state.isAir() && pos.getY() < mc.world.getTopY() - 5) {
            BlockState below = chunk.getBlockState(pos.down());
            BlockState above = chunk.getBlockState(pos.up());
            if (below.isAir() && above.isAir()) return 2;
        }
        if (blockEntities.get() && (id.contains("chest") || id.equals("barrel") || id.contains("shulker_box") ||
            id.equals("ender_chest") || id.equals("furnace") || id.equals("smoker") || id.equals("blast_furnace") ||
            id.equals("hopper") || id.equals("dispenser") || id.equals("dropper") || id.equals("spawner") ||
            id.equals("brewing_stand") || id.equals("enchanting_table") || id.equals("anvil") ||
            id.equals("lectern") || id.equals("jukebox") || id.equals("crafter") || id.equals("bed"))) return 3;
        if (redstone.get() && (id.contains("repeater") || id.contains("piston") || id.equals("observer") ||
            id.equals("note_block") || id.contains("comparator"))) return 4;
        if (light.get() && (id.equals("torch") || id.equals("lantern") || id.equals("glowstone") ||
            id.equals("sea_lantern") || id.equals("shroomlight") || id.contains("froglight") ||
            id.equals("redstone_lamp") || id.equals("end_rod"))) return 6;
        return -1;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!esp.get() || mc.player == null) return;
        int drawn = 0;
        for (Mark mark : marks) {
            if (drawn++ >= maxBoxes.get()) break;
            BlockPos p = mark.pos;
            event.renderer.box(p, espColor.get(), espColor.get(), ShapeMode.Lines, 0);
        }
    }

    private void printReport() {
        if (counts.isEmpty()) { info("Chưa có chunk nào được quét."); return; }
        for (Map.Entry<Long, int[]> entry : counts.entrySet()) {
            long k = entry.getKey();
            int cx = (int) (k >> 32), cz = (int) k;
            int[] c = entry.getValue();
            info("Chunk [%d,%d] | A:%d B:%d C:%d D:%d E:%d F:%d G:%d",
                cx, cz, c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
        }
    }

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }
    private record Mark(BlockPos pos, int category, int chunkX, int chunkZ) {}
}
