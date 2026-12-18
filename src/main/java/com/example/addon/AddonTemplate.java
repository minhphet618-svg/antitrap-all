package com.example.addon;

import com.example.addon.modules.AntiTrap;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class AddonTemplate extends MeteorAddon {
    // Kept for the existing PvPBase source file; the category is not registered
    // because this AntiTrap build currently ships only the Movement module.
    public static final Category CATEGORY = new Category("PvP");
    public static final Category MOVEMENT_CATEGORY = new Category("Movement");

    @Override
    public void onInitialize() {
        Modules.get().add(new AntiTrap());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(MOVEMENT_CATEGORY);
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
