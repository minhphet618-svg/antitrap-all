package com.example.addon;

import com.example.addon.modules.AntiTrap;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class AddonTemplate extends MeteorAddon {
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
