package com.example.addon.modules;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.border.WorldBorder;

/**
 * Warns about approaching the vanilla world border.
 * This is a client-side awareness aid, not a guarantee against server-side traps.
 */
public class EdgeTrapGuard extends Module {
    private final SettingGroup sgGeneral = settings.createGroup("Cảnh báo rìa map");
    private final SettingGroup sgRender = settings.createGroup("Hiển thị");

    private final Setting<Integer> warningDistance = sgGeneral.add(new IntSetting.Builder()
        .name("Khoảng cách cảnh báo")
        .description("Cảnh báo khi còn cách world border khoảng cách này (block).")
        .defaultValue(160).min(16).sliderMax(1024).build());

    private final Setting<Boolean> chatWarning = sgGeneral.add(new BoolSetting.Builder()
        .name("Thông báo chat")
        .description("Gửi cảnh báo một lần khi bước vào vùng nguy hiểm.")
        .defaultValue(true).build());

    private final Setting<Boolean> showEdge = sgRender.add(new BoolSetting.Builder()
        .name("Vẽ vạch rìa map")
        .description("Vẽ đoạn viền đỏ gần vị trí người chơi ở phía biên giới gần nhất.")
        .defaultValue(true).build());

    private final Setting<SettingColor> edgeColor = sgRender.add(new meteordevelopment.meteorclient.settings.ColorSetting.Builder()
        .name("Màu cảnh báo")
        .defaultValue(new SettingColor(255, 35, 35, 220)).build());

    private boolean warned;
    private String nearestSide = "";
    private double nearestDistance = Double.MAX_VALUE;

    public EdgeTrapGuard() {
        super(com.example.addon.AddonTemplate.CATEGORY, "chong-trap-ria-map",
            "Cảnh báo khi đến gần world border và đánh dấu phía rìa gần nhất. Không phát hiện mọi loại bẫy do người chơi đặt.");
    }

    @Override
    public void onActivate() {
        warned = false;
        nearestSide = "";
        nearestDistance = Double.MAX_VALUE;
    }

    @EventHandler
    private void onRender3d(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        WorldBorder border = mc.world.getWorldBorder();
        double x = mc.player.getX();
        double z = mc.player.getZ();

        double west = x - border.getBoundWest();
        double east = border.getBoundEast() - x;
        double north = z - border.getBoundNorth();
        double south = border.getBoundSouth() - z;

        nearestDistance = west;
        nearestSide = "TÂY";
        if (east < nearestDistance) { nearestDistance = east; nearestSide = "ĐÔNG"; }
        if (north < nearestDistance) { nearestDistance = north; nearestSide = "BẮC"; }
        if (south < nearestDistance) { nearestDistance = south; nearestSide = "NAM"; }

        if (nearestDistance <= warningDistance.get()) {
            if (!warned && chatWarning.get()) {
                warned = true;
                warning("CẢNH BÁO RÌA MAP: phía %s, còn khoảng %.0f block tới world border. Tránh đi tiếp về hướng này!", nearestSide, Math.max(0, nearestDistance));
            }
            if (showEdge.get()) renderEdge(event, x, z, border);
        } else if (nearestDistance > warningDistance.get() + 32) {
            warned = false;
        }
    }

    private void renderEdge(Render3DEvent event, double x, double z, WorldBorder border) {
        double y1 = Math.max(mc.world.getBottomY(), mc.player.getY() - 24);
        double y2 = Math.min(mc.world.getTopY(), mc.player.getY() + 40);
        double halfLength = 24;
        double thickness = 0.35;
        double west = border.getBoundWest();
        double east = border.getBoundEast();
        double north = border.getBoundNorth();
        double south = border.getBoundSouth();

        double minX, minZ, maxX, maxZ;
        switch (nearestSide) {
            case "TÂY" -> { minX = west - thickness; maxX = west + thickness; minZ = z - halfLength; maxZ = z + halfLength; }
            case "ĐÔNG" -> { minX = east - thickness; maxX = east + thickness; minZ = z - halfLength; maxZ = z + halfLength; }
            case "BẮC" -> { minX = x - halfLength; maxX = x + halfLength; minZ = north - thickness; maxZ = north + thickness; }
            default -> { minX = x - halfLength; maxX = x + halfLength; minZ = south - thickness; maxZ = south + thickness; }
        }

        event.renderer.box(minX, y1, minZ, maxX, y2, maxZ,
            new SettingColor(255, 35, 35, 35), edgeColor.get(), ShapeMode.Both, 0);
    }
}
