package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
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
import net.minecraft.class_2784;

/**
 * AntiTrap recovery helper for Minecraft 1.21.11 intermediary mappings.
 * Attempts ordinary server-authoritative item use; it never fabricates a
 * position packet or claims to bypass server protection.
 */
public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgBorder = settings.createGroup("World Border");
    private final SettingGroup sgEscape = settings.createGroup("Escape");

    private final Setting<Integer> stuckTicks = sgGeneral.add(new IntSetting.Builder()
        .name("stuck-ticks").description("Ticks of sustained collision and no movement before recovery.")
        .defaultValue(8).range(3, 40).sliderRange(3, 20).build());

    private final Setting<Boolean> autoPearl = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-pearl").description("Use a hotbar Ender Pearl after trap detection.")
        .defaultValue(true).build());

    private final Setting<Integer> pearlCooldown = sgGeneral.add(new IntSetting.Builder()
        .name("pearl-cooldown").description("Cooldown between pearl attempts.")
        .defaultValue(40).range(10, 200).sliderRange(10, 100).build());

    private final Setting<Boolean> escapeBorder = sgBorder.add(new BoolSetting.Builder()
        .name("escape-world-border").description("Aim a pearl toward the world-border center when close to or outside it.")
        .defaultValue(true).build());

    private final Setting<Double> borderDistance = sgBorder.add(new DoubleSetting.Builder()
        .name("border-distance").description("Trigger distance from the world border, in blocks.")
        .defaultValue(3.0).min(0.5).max(15.0).sliderRange(0.5, 10.0)
        .visible(escapeBorder::get).build());

    private final Setting<Boolean> borderPearl = sgBorder.add(new BoolSetting.Builder()
        .name("border-pearl").description("Throw a pearl toward the center of the world border.")
        .defaultValue(true).visible(escapeBorder::get).build());

    private final Setting<Boolean> returnToLobby = sgEscape.add(new BoolSetting.Builder()
        .name("return-to-lobby").description("Send a server-supported lobby command if movement does not recover.")
        .defaultValue(false).build());

    private final Setting<Integer> lobbyDelay = sgEscape.add(new IntSetting.Builder()
        .name("lobby-delay").description("Ticks to wait before sending the lobby command.")
        .defaultValue(80).range(20, 300).sliderRange(20, 160)
        .visible(returnToLobby::get).build());

    private final Setting<String> lobbyCommand = sgEscape.add(new StringSetting.Builder()
        .name("lobby-command").description("Server command, such as /lobby or /hub.")
        .defaultValue("/lobby").visible(returnToLobby::get).build());

    private int stuckCounter;
    private int pearlCooldownCounter;
    private int lobbyCountdown;
    private boolean waitingForRecovery;
    private double lastX, lastY, lastZ;
    private boolean hasLastPosition;

    public AntiTrap() {
        super(AddonTemplate.MOVEMENT_CATEGORY, "GPhuAntiTrap",
            "Detects sustained collision and attempts a server-authoritative pearl or lobby fallback.");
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
        stuckCounter = 0;
        pearlCooldownCounter = 0;
        lobbyCountdown = 0;
        waitingForRecovery = false;
        hasLastPosition = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.field_1724 == null || mc.field_1687 == null || mc.field_1761 == null) {
            resetState();
            return;
        }

        if (pearlCooldownCounter > 0) pearlCooldownCounter--;

        if (escapeBorder.get() && borderPearl.get() && pearlCooldownCounter == 0 && nearBorder()) {
            if (throwPearlTowardBorderCenter()) {
                pearlCooldownCounter = pearlCooldown.get();
                stuckCounter = 0;
                beginLobbyFallback();
                return;
            }
        }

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

        if (colliding && notMoving) stuckCounter++;
        else stuckCounter = 0;

        if (waitingForRecovery) {
            if (!colliding || !notMoving) {
                waitingForRecovery = false;
                lobbyCountdown = 0;
                stuckCounter = 0;
                info("Movement restored; lobby fallback cancelled.");
                return;
            }

            if (lobbyCountdown > 0) lobbyCountdown--;
            if (lobbyCountdown == 0 && returnToLobby.get()) {
                sendLobbyCommand();
                waitingForRecovery = false;
            }
            return;
        }

        if (stuckCounter < stuckTicks.get() || pearlCooldownCounter > 0) return;

        if (!autoPearl.get()) {
            warning("Trap detected. Auto Pearl is disabled.");
            stuckCounter = 0;
            return;
        }

        FindItemResult pearl = InvUtils.findInHotbar(class_1802.field_8634);
        if (!pearl.found()) {
            warning("Trap detected, but no Ender Pearl is available in the hotbar.");
            beginLobbyFallback();
            pearlCooldownCounter = pearlCooldown.get();
            stuckCounter = 0;
            return;
        }

        float yaw = mc.field_1724.method_36454();
        float pitch = mc.field_1724.method_36455();
        usePearl(pearl, yaw, pitch);
        info("Trap detected: Ender Pearl escape attempted.");
        stuckCounter = 0;
        pearlCooldownCounter = pearlCooldown.get();
        beginLobbyFallback();
    }

    private boolean nearBorder() {
        class_2784 border = mc.field_1687.method_8621();
        return border.method_11979(mc.field_1724) <= borderDistance.get();
    }

    private boolean throwPearlTowardBorderCenter() {
        class_2784 border = mc.field_1687.method_8621();
        double dx = border.method_11964() - mc.field_1724.method_23317();
        double dz = border.method_11980() - mc.field_1724.method_23321();
        if (Math.abs(dx) + Math.abs(dz) < 0.001) return false;

        FindItemResult pearl = InvUtils.findInHotbar(class_1802.field_8634);
        if (!pearl.found()) {
            warning("Near world border, but no Ender Pearl is available.");
            return false;
        }

        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        usePearl(pearl, yaw, -15.0f);
        info("World border detected: pearl aimed toward the border center.");
        return true;
    }

    private void usePearl(FindItemResult pearl, float yaw, float pitch) {
        Rotations.rotate(yaw, pitch, () -> {
            if (pearl.getHand() != null) {
                mc.field_1761.method_2919(mc.field_1724, pearl.getHand());
            } else if (InvUtils.swap(pearl.slot(), true)) {
                mc.field_1761.method_2919(mc.field_1724, class_1268.field_5808);
                InvUtils.swapBack();
            }
        });
    }

    private void beginLobbyFallback() {
        if (!returnToLobby.get()) return;
        waitingForRecovery = true;
        lobbyCountdown = lobbyDelay.get();
    }

    private void sendLobbyCommand() {
        String command = lobbyCommand.get().trim();
        if (command.isEmpty()) {
            warning("Lobby command is empty; no command was sent.");
            return;
        }
        if (!command.startsWith("/")) command = "/" + command;
        ChatUtils.sendPlayerMsg(command);
        info("Lobby command sent: %s", command);
    }
}
