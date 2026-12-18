package com.example.addon;

import com.example.addon.modules.AntiTrap;
import com.example.addon.modules.BaseGuard;
import com.example.addon.modules.EdgeTrapGuard;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class AddonTemplate extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Căn cứ");

    @Override
    public void onInitialize() {
        LOG.info("Initializing PhongPhuNecon");
        Modules.get().add(new BaseGuard());
        Modules.get().add(new EdgeTrapGuard());
        Modules.get().add(new AntiTrap());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("minhphet618-svg", "antitrap-all");
    }
}
