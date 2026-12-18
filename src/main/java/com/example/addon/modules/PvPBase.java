package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.systems.modules.Module;

/**
 * Initial PvP addon module.
 *
 * This first module intentionally contains no combat automation yet.
 * It verifies that the addon registers a custom Meteor category and module
 * without relying on unverified Minecraft intermediary mappings.
 */
public class PvPBase extends Module {
    public PvPBase() {
        super(AddonTemplate.CATEGORY, "pvp-base", "Base module for the PvP addon. Combat features will be added after their APIs and mappings are verified.");
    }

    @Override
    public void onActivate() {
        info("PvP Addon loaded. This is the starter module.");
    }

    @Override
    public String getInfoString() {
        return "Ready";
    }
}
