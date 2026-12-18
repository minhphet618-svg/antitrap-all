package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.class_1268;
import net.minecraft.class_1802;

/**
 * AntiTrap: detects sustained collision with almost no movement, then attempts
 * an Ender Pearl escape. A configurable lobby command is an optional fallback.
 */
public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> stuckTicks = sgGeneral.add(new IntSetting.Builder()
        .name("stuck-ticks")
        .description("Ticks of sustained collision and near-zero movement before attempting escape.")
        .defaultValue(8).range(3, 40).sliderRange(3, 20).build());

    private final Setting<Integer> pearlCooldown = sgGeneral.add(new IntSetting.Builder()
        .name("pearl-cooldown")
        .description("Minimum ticks between pearl attempts.")
        .defaultValue(40).range(10, 160).sliderRange(10, 80).build());

    private final Setting<Boolean> returnToLobby = sgGeneral.add(new BoolSetting.Builder()
        .name("return-to-lobby")
        .description("Send the configured lobby command if escape does not work.")
        .defaultValue(false).build());

    private final Setting<Integer> lobbyDelay = sgGeneral.add(new IntSetting.Builder()
        .name("lobby-delay")
        .description("Ticks to wait after a pearl attempt before using the lobby command.")
        .defaultValue(80).range(20, 300).sliderRange(20, 160)
        .visible(returnToLobby::get).build());

    private final Setting<String> lobbyCommand = sgGeneral.add(new StringSetting.Builder()
        .name("lobby-command")
        .description("Server command such as /lobby or /hub.")
        .defaultValue("/lobby").visible(returnToLobby::get).build());

    private int collisionTicks;
    private int pearlCooldownTicks;
    private int lobbyCountdown;
    private boolean waitingForLobby;
    private double lastX, lastY, lastZ;
    private boolean hasLastPosition;

    public AntiTrap() {
        super(AddonTemplate.ANTITRAP_CATEGORY, "anti-trap",
            "Attempts an Ender Pearl escape when collision keeps you stuck; optional lobby fallback.");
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
        pearlCooldownTicks = 0;
        lobbyCountdown = 0;
        waitingForLobby = false;
        hasLastPosition = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.field_1724 == null || mc.field_1687 == null || mc.field_1761 == null) return;
        if (pearlCooldownTicks > 0) pearlCooldownTicks--;

        boolean colliding = mc.field_1724.field_5976 || mc.field_1724.field_5992;
        double x = mc.field_1724.method_23317();
        double y = mc.field_1724.method_23318();
        double z = mc.field_1724.method_23321();

        boolean notMoving = hasLastPosition
            && Math.abs(x - lastX) < 0.002
            && Math.abs(y - lastY) < 0.002
            && Math.abs(z - lastZ) < 0.002;

        lastX = x;
        lastY = y;
        lastZ = z;
        hasLastPosition = true;

        if (colliding && notMoving) collisionTicks++;
        else if (!colliding || !notMoving) collisionTicks = 0;

        if (waitingForLobby) {
            if (!colliding && !notMoving) {
                waitingForLobby = false;
                lobbyCountdown = 0;
                collisionTicks = 0;
                return;
            }
            if (lobbyCountdown > 0) lobbyCountdown--;
            if (lobbyCountdown == 0 && returnToLobby.get()) {
                sendLobbyCommand();
                waitingForLobby = false;
            }
            return;
        }

        if (collisionTicks < stuckTicks.get() || pearlCooldownTicks > 0) return;

        FindItemResult pearl = InvUtils.findInHotbar(class_1802.field_8634);
        if (!pearl.found()) {
            warning("No Ender Pearl found in hotbar.");
            if (returnToLobby.get()) sendLobbyCommand();
            collisionTicks = 0;
            pearlCooldownTicks = pearlCooldown.get();
            return;
        }

        float yaw = mc.field_1724.method_36454();
        float pitch = mc.field_1724.method_36455();

        Rotations.rotate(yaw, pitch, () -> {
            if (pearl.getHand() != null) {
                mc.field_1761.method_2919(mc.field_1724, pearl.getHand());
            } else if (InvUtils.swap(pearl.slot(), true)) {
                mc.field_1761.method_2919(mc.field_1724, class_1268.field_5808);
                InvUtils.swapBack();
            }
        });

        info("Trap detected: Ender Pearl attempt requested.");
        collisionTicks = 0;
        pearlCooldownTicks = pearlCooldown.get();

        if (returnToLobby.get()) {
            waitingForLobby = true;
            lobbyCountdown = lobbyDelay.get();
        }
    }

    private void sendLobbyCommand() {
        String command = lobbyCommand.get().trim();
        if (command.isEmpty()) return;
        ChatUtils.sendPlayerMsg(command);
        info("Sent lobby command: %s", command);
    }
}
