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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

public class AntiTrap extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> stuckTicksSetting = sgGeneral.add(new IntSetting.Builder()
        .name("stuck-ticks")
        .description("How many ticks of wall collision before trying to escape.")
        .defaultValue(12)
        .range(3, 60)
        .sliderRange(3, 30)
        .build()
    );

    private final Setting<Integer> retryDelay = sgGeneral.add(new IntSetting.Builder()
        .name("pearl-cooldown")
        .description("Ticks to wait before another Ender Pearl attempt.")
        .defaultValue(80)
        .range(20, 200)
        .sliderRange(20, 120)
        .build()
    );

    private final Setting<Boolean> returnToLobby = sgGeneral.add(new BoolSetting.Builder()
        .name("return-to-lobby")
        .description("Send the configured lobby command if the pearl does not free you.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> lobbyDelay = sgGeneral.add(new IntSetting.Builder()
        .name("lobby-delay")
        .description("Ticks to wait after throwing a pearl before trying the lobby command.")
        .defaultValue(100)
        .range(20, 300)
        .sliderRange(20, 200)
        .visible(returnToLobby::get)
        .build()
    );

    private final Setting<String> lobbyCommand = sgGeneral.add(new StringSetting.Builder()
        .name("lobby-command")
        .description("Server command used as a fallback. Change it if your server uses another command.")
        .defaultValue("/lobby")
        .visible(returnToLobby::get)
        .build()
    );

    private int collisionTicks;
    private int pearlCooldownTicks;
    private int lobbyCountdown;
    private boolean waitingForLobby;

    public AntiTrap() {
        super(AddonTemplate.CATEGORY, "anti-trap", "Attempts to throw an Ender Pearl when wall collision keeps you trapped, then optionally sends a lobby command.");
    }

    @Override
    public void onActivate() {
        collisionTicks = 0;
        pearlCooldownTicks = 0;
        lobbyCountdown = 0;
        waitingForLobby = false;
    }

    @Override
    public void onDeactivate() {
        collisionTicks = 0;
        lobbyCountdown = 0;
        waitingForLobby = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        if (pearlCooldownTicks > 0) pearlCooldownTicks--;

        // Only treat actual horizontal collision as a trap. This avoids throwing pearls
        // just because the player is standing still or opening a menu.
        if (mc.player.horizontalCollision) collisionTicks++;
        else collisionTicks = 0;

        if (waitingForLobby) {
            if (!mc.player.horizontalCollision) {
                waitingForLobby = false;
                lobbyCountdown = 0;
                return;
            }

            if (lobbyCountdown > 0) lobbyCountdown--;
            if (lobbyCountdown == 0 && returnToLobby.get()) {
                String command = lobbyCommand.get().trim();
                if (!command.isEmpty()) {
                    ChatUtils.sendPlayerMsg(command);
                    info("Pearl did not free you. Sent lobby command: %s", command);
                }
                waitingForLobby = false;
            }
            return;
        }

        if (collisionTicks < stuckTicksSetting.get() || pearlCooldownTicks > 0) return;

        FindItemResult pearl = InvUtils.findInHotbar(Items.ENDER_PEARL);
        if (!pearl.found()) {
            if (returnToLobby.get()) {
                ChatUtils.sendPlayerMsg(lobbyCommand.get());
                warning("No Ender Pearl in hotbar/offhand. Tried the lobby command.");
            } else {
                warning("No Ender Pearl in hotbar or offhand.");
            }
            collisionTicks = 0;
            pearlCooldownTicks = retryDelay.get();
            return;
        }

        // Keep the player's current aim: point the camera toward a safe open spot before
        // enabling this module. The addon cannot know server-side world borders or safe landings.
        Rotations.rotate(mc.player.getYRot(), mc.player.getXRot(), () -> {
            if (pearl.getHand() != null) {
                mc.gameMode.useItem(mc.player, pearl.getHand());
            } else if (InvUtils.swap(pearl.slot(), true)) {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                InvUtils.swapBack();
            }
        });

        info("Trapped: attempted Ender Pearl escape.");
        collisionTicks = 0;
        pearlCooldownTicks = retryDelay.get();
        if (returnToLobby.get()) {
            waitingForLobby = true;
            lobbyCountdown = lobbyDelay.get();
        }
    }
}
