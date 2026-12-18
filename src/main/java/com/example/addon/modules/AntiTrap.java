package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;

/**
 * Client-side AntiTrap inspired by the behavior of Glazed's public AntiTrap module.
 * This implementation is written independently for this addon's Yarn/Meteor setup.
 */
public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.createGroup("Chung");
    private final Setting<Boolean> armorStands = sgGeneral.add(new BoolSetting.Builder()
        .name("Chặn Armor Stand")
        .description("Loại bỏ Armor Stand được dùng làm thành phần bẫy khỏi client.")
        .defaultValue(true)
        .build());
    private final Setting<Boolean> chestMinecarts = sgGeneral.add(new BoolSetting.Builder()
        .name("Chặn Chest Minecart")
        .description("Loại bỏ Chest Minecart được dùng làm thành phần bẫy khỏi client.")
        .defaultValue(true)
        .build());
    private final Setting<Boolean> removeExisting = sgGeneral.add(new BoolSetting.Builder()
        .name("Dọn entity đang tồn tại")
        .description("Quét và xử lý entity bẫy đã xuất hiện khi bật module.")
        .defaultValue(true)
        .build());
    private final Setting<Boolean> preventSpawn = sgGeneral.add(new BoolSetting.Builder()
        .name("Chặn khi xuất hiện")
        .description("Liên tục quét entity bẫy mới xuất hiện trong thế giới client.")
        .defaultValue(true)
        .build());

    private int scanDelay;

    public AntiTrap() {
        super(AddonTemplate.CATEGORY, "anti-trap",
            "Phát hiện và loại bỏ Armor Stand/Chest Minecart thường được dùng trong bẫy. Xử lý phía client.");
    }

    @Override
    public void onActivate() {
        scanDelay = 0;
        if (removeExisting.get()) removeTrapEntities();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!preventSpawn.get() || mc.world == null || mc.player == null) return;
        // A short interval avoids needlessly scanning the full entity list every frame.
        if (++scanDelay < 2) return;
        scanDelay = 0;
        removeTrapEntities();
    }

    private void removeTrapEntities() {
        if (mc.world == null) return;
        for (Entity entity : mc.world.getEntities()) {
            if (entity == null || entity == mc.player || entity.isRemoved()) continue;
            if (armorStands.get() && entity.getType() == EntityType.ARMOR_STAND) {
                entity.discard();
            } else if (chestMinecarts.get() && entity.getType() == EntityType.CHEST_MINECART) {
                entity.discard();
            }
        }
    }
}
