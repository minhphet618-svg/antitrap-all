package com.example.addon.modules;

import com.example.addon.AntiTrapAddon;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.class_1268;
import net.minecraft.class_1531;
import net.minecraft.class_1802;
import net.minecraft.class_2338;
import net.minecraft.class_238;
import net.minecraft.class_243;
import net.minecraft.class_2784;

public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgVoid = settings.createGroup("Cứu Void");
    private final SettingGroup sgArmor = settings.createGroup("Thoát Armor Trap");
    private final SettingGroup sgBorder = settings.createGroup("World Border");
    private final SettingGroup sgCobweb = settings.createGroup("Thoát Cobweb");
    private final SettingGroup sgSafety = settings.createGroup("An toàn");

    private final Setting<Boolean> autoEscape = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-escape")
        .description("Bật hoặc tắt toàn bộ cơ chế thoát hiểm tự động.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoPearl = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-pearl")
        .description("Cho phép dùng Ender Pearl khi có vị trí thoát hợp lệ.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> pearlCooldown = sgGeneral.add(new IntSetting.Builder()
        .name("pearl-cooldown")
        .description("Thời gian chờ giữa hai lần ném Ender Pearl, tính theo tick.")
        .defaultValue(30)
        .range(5, 160)
        .sliderRange(5, 80)
        .build()
    );

    private final Setting<Boolean> voidSave = sgVoid.add(new BoolSetting.Builder()
        .name("void-save")
        .description("Tìm block đáp an toàn và ném pearl khi đang rơi nguy hiểm xuống Void.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> voidHeight = sgVoid.add(new IntSetting.Builder()
        .name("void-height")
        .description("Bắt đầu kiểm tra cứu hộ khi rơi dưới độ cao Y này.")
        .defaultValue(4)
        .range(-64, 128)
        .sliderRange(-64, 64)
        .visible(voidSave::get)
        .build()
    );

    private final Setting<Integer> landingSearchRadius = sgVoid.add(new IntSetting.Builder()
        .name("landing-search-radius")
        .description("Bán kính tìm block đáp có thể tiếp cận bằng pearl.")
        .defaultValue(8)
        .range(2, 16)
        .sliderRange(2, 12)
        .visible(voidSave::get)
        .build()
    );

    private final Setting<Boolean> armorTrap = sgArmor.add(new BoolSetting.Builder()
        .name("anti-armor-trap")
        .description("Phát hiện Armor Stand áp sát khi người chơi bị kẹt và tìm hướng thoát.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> armorDetectRange = sgArmor.add(new DoubleSetting.Builder()
        .name("armor-detect-range")
        .description("Khoảng cách tối đa để xem Armor Stand là vật cản trap.")
        .defaultValue(1.8)
        .range(0.5, 4)
        .sliderRange(0.5, 3)
        .visible(armorTrap::get)
        .build()
    );

    private final Setting<Integer> stuckTicksSetting = sgArmor.add(new IntSetting.Builder()
        .name("stuck-ticks")
        .description("Số tick va chạm và gần như không di chuyển trước khi xử lý trap.")
        .defaultValue(8)
        .range(3, 40)
        .sliderRange(3, 20)
        .build()
    );

    private final Setting<Double> movementThreshold = sgArmor.add(new DoubleSetting.Builder()
        .name("movement-threshold")
        .description("Quãng di chuyển tối đa mỗi tick để xem là đang bị kẹt.")
        .defaultValue(0.002)
        .range(0.0001, 0.05)
        .sliderRange(0.0005, 0.01)
        .build()
    );

    private final Setting<Boolean> borderSafety = sgBorder.add(new BoolSetting.Builder()
        .name("anti-world-border")
        .description("Theo dõi bị đẩy sát mép hoặc mắc kẹt ngoài world border.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> borderTriggerDistance = sgBorder.add(new DoubleSetting.Builder()
        .name("border-trigger-distance")
        .description("Khoảng cách đến mép để kích hoạt khi bị đẩy ra hoặc đứng kẹt.")
        .defaultValue(5)
        .range(1, 20)
        .sliderRange(1, 10)
        .visible(borderSafety::get)
        .build()
    );

    private final Setting<Boolean> cobwebEscape = sgCobweb.add(new BoolSetting.Builder()
        .name("anti-cobweb")
        .description("Phát hiện bị vướng Cobweb và thử thoát bằng pearl hoặc đào lưới.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> cobwebDelay = sgCobweb.add(new IntSetting.Builder()
        .name("cobweb-delay")
        .description("Tick chờ trong Cobweb trước khi bắt đầu thoát.")
        .defaultValue(3)
        .range(1, 20)
        .sliderRange(1, 10)
        .visible(cobwebEscape::get)
        .build()
    );

    private final Setting<Boolean> breakCobwebs = sgCobweb.add(new BoolSetting.Builder()
        .name("break-cobwebs")
        .description("Đào Cobweb đang quấn quanh người nếu không có hướng ném pearl an toàn.")
        .defaultValue(true)
        .visible(cobwebEscape::get)
        .build()
    );

    private final Setting<Boolean> breakCraftingTable = sgArmor.add(new BoolSetting.Builder()
        .name("break-crafting-table")
        .description("Khi bị kẹt mà không có pearl, đào Crafting Table ở sát người làm phương án cuối.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> maxPearlDistance = sgSafety.add(new DoubleSetting.Builder()
        .name("max-pearl-distance")
        .description("Không ném pearl nếu điểm đáp dự kiến xa hơn giới hạn này.")
        .defaultValue(30)
        .range(8, 48)
        .sliderRange(8, 40)
        .build()
    );

    private final Setting<Integer> retryDelay = sgSafety.add(new IntSetting.Builder()
        .name("retry-delay")
        .description("Tick chờ trước khi kiểm tra lại tình huống chưa tìm được cách cứu.")
        .defaultValue(5)
        .range(1, 40)
        .sliderRange(1, 15)
        .build()
    );

    private int collisionTicks;
    private int cobwebTicks;
    private int pearlCooldownTicks;
    private int voidRetryTicks;
    private int borderRetryTicks;
    private double lastX;
    private double lastY;
    private double lastZ;
    private double lastBorderDistance = Double.NaN;
    private boolean hasLastPosition;
    private boolean warnedNoPearl;

    public AntiTrap() {
        super(AntiTrapAddon.CATEGORY, "anti-trap", "Tự cứu khi rơi Void, mắc Armor Trap, Cobweb hoặc bị đẩy sát world border.");
    }

    @Override
    public void onActivate() {
        resetState();
    }

    @Override
    public void onDeactivate() {
        resetState();
    }

    private void resetState() {
        collisionTicks = 0;
        cobwebTicks = 0;
        pearlCooldownTicks = 0;
        voidRetryTicks = 0;
        borderRetryTicks = 0;
        lastBorderDistance = Double.NaN;
        hasLastPosition = false;
        warnedNoPearl = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.field_1724 == null || mc.field_1687 == null || mc.field_1761 == null) {
            resetState();
            return;
        }

        if (pearlCooldownTicks > 0) pearlCooldownTicks--;
        if (voidRetryTicks > 0) voidRetryTicks--;
        if (borderRetryTicks > 0) borderRetryTicks--;

        updateMovementState();
        if (!autoEscape.get()) return;

        class_2784 border = mc.field_1687.method_8621();
        boolean insideCobweb = isInsideCobweb();
        cobwebTicks = insideCobweb ? cobwebTicks + 1 : 0;

        if (voidSave.get() && voidRetryTicks == 0 && isFallingIntoVoid()) {
            class_243 landing = findSafeLanding(landingSearchRadius.get(), border, borderSafety.get());
            if (landing != null && usePearlToward(landing)) {
                info("Void Save: đã ném pearl về block đáp an toàn.");
                return;
            }
            voidRetryTicks = retryDelay.get();
        }

        if (cobwebEscape.get() && cobwebTicks >= cobwebDelay.get()) {
            class_243 escapeAim = findEscapeAim(border, true);
            if (autoPearl.get() && escapeAim != null && usePearlToward(escapeAim)) {
                info("Anti Cobweb: đã ném pearl theo hướng thoát.");
                return;
            }
            if (breakCobwebs.get() && breakNearbyCobweb()) return;
        }

        double borderDistance = border.method_11979(mc.field_1724);
        boolean pushedTowardBorder = !Double.isNaN(lastBorderDistance)
            && borderDistance < lastBorderDistance - 0.05;
        boolean borderThreat = borderSafety.get()
            && borderDistance <= borderTriggerDistance.get()
            && (borderDistance <= 0 || pushedTowardBorder || collisionTicks >= stuckTicksSetting.get());
        lastBorderDistance = borderDistance;

        if (borderThreat && borderRetryTicks == 0) {
            class_243 landing = findSafeLanding(12, border, true);
            if (landing != null && autoPearl.get() && usePearlToward(landing)) {
                info("Anti Border: pearl được hướng vào trong world border.");
                return;
            }
            borderRetryTicks = retryDelay.get();
        }

        boolean armorTrapDetected = armorTrap.get()
            && collisionTicks >= stuckTicksSetting.get()
            && hasNearbyArmorStand();

        if (armorTrapDetected) {
            class_243 escapeAim = findEscapeAim(border, true);
            if (autoPearl.get() && escapeAim != null && usePearlToward(escapeAim)) {
                info("Anti Armor Trap: đã ném pearl theo hướng thông thoáng.");
                return;
            }
        }

        if (collisionTicks >= stuckTicksSetting.get()) {
            class_243 escapeAim = findEscapeAim(border, borderSafety.get());
            if (autoPearl.get() && escapeAim != null && usePearlToward(escapeAim)) {
                info("Auto Escape: đã ném pearl để thoát vị trí bị kẹt.");
                return;
            }

            if (!warnedNoPearl && autoPearl.get()) {
                warning("Bị kẹt nhưng không có hướng ném pearl an toàn hoặc không có Ender Pearl.");
                warnedNoPearl = true;
            }

            closeCurrentScreen();
            if (breakCraftingTable.get() && breakNearbyCraftingTable()) return;
        }
    }

    private void updateMovementState() {
        double x = mc.field_1724.method_23317();
        double y = mc.field_1724.method_23318();
        double z = mc.field_1724.method_23321();
        boolean notMoving = hasLastPosition
            && Math.abs(x - lastX) < movementThreshold.get()
            && Math.abs(y - lastY) < movementThreshold.get()
            && Math.abs(z - lastZ) < movementThreshold.get();

        boolean colliding = mc.field_1724.field_5976 || mc.field_1724.field_5992;
        lastX = x;
        lastY = y;
        lastZ = z;
        hasLastPosition = true;

        if (colliding && notMoving) collisionTicks++;
        else if (!colliding) {
            collisionTicks = 0;
            warnedNoPearl = false;
        } else collisionTicks = Math.max(0, collisionTicks - 1);
    }

    private boolean isFallingIntoVoid() {
        if (mc.field_1724.method_23318() > voidHeight.get()
            || mc.field_1724.method_18798().field_1351 >= -0.15) return false;

        int x = (int) Math.floor(mc.field_1724.method_23317());
        int z = (int) Math.floor(mc.field_1724.method_23321());
        int playerY = (int) Math.floor(mc.field_1724.method_23318());
        int bottomY = mc.field_1687.method_31607();

        for (int y = playerY - 1; y >= Math.max(bottomY, playerY - 5); y--) {
            class_2338 pos = new class_2338(x, y, z);
            if (isSafeFloor(pos)) return false;
        }
        return true;
    }

    private class_243 findSafeLanding(int radius, class_2784 border, boolean requireInsideBorder) {
        int playerX = (int) Math.floor(mc.field_1724.method_23317());
        int playerY = (int) Math.floor(mc.field_1724.method_23318());
        int playerZ = (int) Math.floor(mc.field_1724.method_23321());
        int minY = Math.max(mc.field_1687.method_31607(), playerY - 40);
        class_243 best = null;
        double bestScore = Double.MAX_VALUE;

        for (int x = playerX - radius; x <= playerX + radius; x++) {
            for (int z = playerZ - radius; z <= playerZ + radius; z++) {
                double dx = x + 0.5 - mc.field_1724.method_23317();
                double dz = z + 0.5 - mc.field_1724.method_23321();
                double horizontalDistanceSquared = dx * dx + dz * dz;
                if (horizontalDistanceSquared > radius * radius) continue;

                for (int y = playerY - 1; y >= minY; y--) {
                    class_2338 floor = new class_2338(x, y, z);
                    class_2338 feet = new class_2338(x, y + 1, z);
                    class_2338 head = new class_2338(x, y + 2, z);
                    if (!isSafeFloor(floor)
                        || !mc.field_1687.method_22347(feet)
                        || !mc.field_1687.method_22347(head)) continue;

                    double landingX = x + 0.5;
                    double landingZ = z + 0.5;
                    if (requireInsideBorder && border.method_11961(landingX, landingZ) <= 2) continue;

                    class_243 candidate = new class_243(landingX, y + 1.0, landingZ);
                    double verticalDistance = Math.abs(mc.field_1724.method_23318() - candidate.field_1351);
                    double distanceSquared = horizontalDistanceSquared + verticalDistance * verticalDistance;
                    if (distanceSquared > maxPearlDistance.get() * maxPearlDistance.get()) continue;

                    double score = horizontalDistanceSquared + verticalDistance * 0.25;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                    break;
                }
            }
        }

        return best;
    }

    private boolean isSafeFloor(class_2338 pos) {
        return !mc.field_1687.method_22347(pos)
            && mc.field_1687.method_8316(pos).method_15769()
            && !mc.field_1687.method_8320(pos).method_26220(mc.field_1687, pos).method_1110();
    }

    private boolean isInsideCobweb() {
        int x = (int) Math.floor(mc.field_1724.method_23317());
        int y = (int) Math.floor(mc.field_1724.method_23318());
        int z = (int) Math.floor(mc.field_1724.method_23321());
        for (int offsetY = 0; offsetY <= 1; offsetY++) {
            class_2338 pos = new class_2338(x, y + offsetY, z);
            if (mc.field_1687.method_8320(pos).method_26204().method_8389() == class_1802.field_8786) return true;
        }
        return false;
    }

    private boolean breakNearbyCobweb() {
        int x = (int) Math.floor(mc.field_1724.method_23317());
        int y = (int) Math.floor(mc.field_1724.method_23318());
        int z = (int) Math.floor(mc.field_1724.method_23321());
        for (int offsetY = -1; offsetY <= 2; offsetY++) {
            class_2338 pos = new class_2338(x, y + offsetY, z);
            if (mc.field_1687.method_8320(pos).method_26204().method_8389() == class_1802.field_8786) {
                closeCurrentScreen();
                return BlockUtils.breakBlock(pos, true);
            }
        }
        return false;
    }

    private boolean hasNearbyArmorStand() {
        double x = mc.field_1724.method_23317();
        double y = mc.field_1724.method_23318();
        double z = mc.field_1724.method_23321();
        double range = armorDetectRange.get();
        class_238 nearby = new class_238(x - range, y - range, z - range, x + range, y + range + 1, z + range);
        return !mc.field_1687.method_8390(class_1531.class, nearby, entity -> true).isEmpty();
    }

    private boolean breakNearbyCraftingTable() {
        int playerX = (int) Math.floor(mc.field_1724.method_23317());
        int playerY = (int) Math.floor(mc.field_1724.method_23318());
        int playerZ = (int) Math.floor(mc.field_1724.method_23321());
        class_2338 nearest = null;
        double nearestDistance = 2.25;

        for (int x = playerX - 1; x <= playerX + 1; x++) {
            for (int y = playerY - 1; y <= playerY + 1; y++) {
                for (int z = playerZ - 1; z <= playerZ + 1; z++) {
                    class_2338 pos = new class_2338(x, y, z);
                    if (mc.field_1687.method_8320(pos).method_26204().method_8389() != class_1802.field_8465) continue;

                    double distance = mc.field_1724.method_5707(new class_243(x + 0.5, y + 0.5, z + 0.5));
                    if (distance < nearestDistance) {
                        nearest = pos;
                        nearestDistance = distance;
                    }
                }
            }
        }

        if (nearest == null) return false;
        closeCurrentScreen();
        return BlockUtils.breakBlock(nearest, true);
    }

    private class_243 findEscapeAim(class_2784 border, boolean requireInsideBorder) {
        int baseY = (int) Math.floor(mc.field_1724.method_23318());
        double[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };
        int bestClearDistance = 0;
        class_243 bestAim = null;

        for (double[] direction : directions) {
            double length = Math.hypot(direction[0], direction[1]);
            double dx = direction[0] / length;
            double dz = direction[1] / length;
            int clearDistance = 0;
            boolean hasImpactBlock = false;
            int impactX = 0;
            int impactZ = 0;

            for (int step = 1; step <= 12; step++) {
                int x = (int) Math.floor(mc.field_1724.method_23317() + dx * step);
                int z = (int) Math.floor(mc.field_1724.method_23321() + dz * step);
                if (requireInsideBorder && border.method_11961(x + 0.5, z + 0.5) <= 1) break;

                class_2338 feet = new class_2338(x, baseY, z);
                class_2338 head = new class_2338(x, baseY + 1, z);
                if (!mc.field_1687.method_22347(feet) || !mc.field_1687.method_22347(head)) {
                    hasImpactBlock = clearDistance > 0;
                    impactX = x;
                    impactZ = z;
                    break;
                }
                clearDistance = step;
            }

            if (hasImpactBlock && clearDistance > bestClearDistance) {
                bestClearDistance = clearDistance;
                bestAim = new class_243(impactX + 0.5, baseY + 1.0, impactZ + 0.5);
            }
        }

        if (bestAim == null) return null;
        double distanceSquared = mc.field_1724.method_5707(bestAim);
        return distanceSquared <= maxPearlDistance.get() * maxPearlDistance.get() ? bestAim : null;
    }

    private boolean usePearlToward(class_243 target) {
        if (!autoPearl.get() || pearlCooldownTicks > 0 || target == null) return false;
        FindItemResult pearl = InvUtils.findInHotbar(class_1802.field_8634);
        if (!pearl.found()) return false;

        closeCurrentScreen();
        float yaw = (float) Rotations.getYaw(target);
        float pitch = (float) Rotations.getPitch(target);
        Rotations.rotate(yaw, pitch, () -> {
            class_1268 hand = pearl.getHand();
            if (hand != null) {
                mc.field_1761.method_2919(mc.field_1724, hand);
            } else if (InvUtils.swap(pearl.slot(), true)) {
                try {
                    mc.field_1761.method_2919(mc.field_1724, class_1268.field_5808);
                } finally {
                    InvUtils.swapBack();
                }
            }
        });

        pearlCooldownTicks = pearlCooldown.get();
        collisionTicks = 0;
        cobwebTicks = 0;
        warnedNoPearl = false;
        return true;
    }

    private void closeCurrentScreen() {
        if (mc.field_1755 == null) return;
        mc.field_1724.method_7346();
        mc.method_1507(null);
    }
}
