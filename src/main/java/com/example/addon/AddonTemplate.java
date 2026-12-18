package com.example.addon;

import com.example.addon.modules.AntiTrap;
import com.example.addon.modules.PvPBase;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class AddonTemplate extends MeteorAddon {
    public static final Category CATEGORY = new Category("PvP");
    public static final Category ANTITRAP_CATEGORY = new Category("AntiTrap");

    @Override
    public void onInitialize() {
        Modules.get().add(new PvPBase());
        Modules.get().add(new AntiTrap());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
        Modules.registerCategory(ANTITRAP_CATEGORY);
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
