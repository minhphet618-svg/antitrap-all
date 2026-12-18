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
 * Movement-oriented AntiTrap state machine.
 *
 * Detection requires sustained collision plus near-zero position change.
 * Recovery is attempted with a hotbar Ender Pearl; a server lobby command is
 * an optional, server-dependent fallback.
 */
public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> stuckTicks = sgGeneral.add(new IntSetting.Builder()
        .name("stuck-ticks")
        .description("Continuous collision and near-zero movement required before escape.")
        .defaultValue(8).range(3, 40).sliderRange(3, 20).build());

    private final Setting<Integer> pearlCooldown = sgGeneral.add(new IntSetting.Builder()
        .name("pearl-cooldown")
        .description("Minimum ticks between Ender Pearl attempts.")
        .defaultValue(40).range(10, 200).sliderRange(10, 100).build());

    private final Setting<Boolean> autoPearl = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-pearl")
        .description("Automatically use an Ender Pearl when a trap is detected.")
        .defaultValue(true).build());

    private final Setting<Boolean> returnToLobby = sgGeneral.add(new BoolSetting.Builder()
        .name("return-to-lobby")
        .description("Send a configured server command if the pearl escape does not free you.")
        .defaultValue(false).build());

    private final Setting<Integer> lobbyDelay = sgGeneral.add(new IntSetting.Builder()
        .name("lobby-delay")
        .description("Ticks to wait for the pearl escape before sending the lobby command.")
        .defaultValue(80).range(20, 300).sliderRange(20, 160)
        .visible(returnToLobby::get).build());

    private final Setting<String> lobbyCommand = sgGeneral.add(new StringSetting.Builder()
        .name("lobby-command")
        .description("Server command, for example /lobby or /hub.")
        .defaultValue("/lobby").visible(returnToLobby::get).build());

    private int stuckCounter;
    private int pearlCooldownCounter;
    private int lobbyCountdown;
    private boolean waitingForRecovery;
    private double lastX;
    private double lastY;
    private double lastZ;
    private boolean hasLastPosition;

    public AntiTrap() {
        super(AddonTemplate.MOVEMENT_CATEGORY, "anti-trap",
            "Detects being stuck, attempts a pearl escape, and optionally falls back to a lobby command.");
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

        // Verified 1.21.11 intermediary fields on Entity:
        // field_5976 = horizontalCollision, field_5992 = verticalCollision.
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
            // Cancel the fallback as soon as movement resumes.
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

        Rotations.rotate(yaw, pitch, () -> {
            if (pearl.getHand() != null) {
                mc.field_1761.method_2919(mc.field_1724, pearl.getHand());
            } else if (InvUtils.swap(pearl.slot(), true)) {
                mc.field_1761.method_2919(mc.field_1724, class_1268.field_5808);
                InvUtils.swapBack();
            }
        });

        info("Trap detected: Ender Pearl escape attempted.");
        stuckCounter = 0;
        pearlCooldownCounter = pearlCooldown.get();
        beginLobbyFallback();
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
