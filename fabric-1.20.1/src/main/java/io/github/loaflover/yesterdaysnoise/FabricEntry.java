package io.github.loaflover.yesterdaysnoise;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class FabricEntry implements ModInitializer {
    @Override
    public void onInitialize() {
        YesterdaysNoise.init(FabricLoader.getInstance().getConfigDir());
        ServerLifecycleEvents.SERVER_STARTED.register(YesterdaysNoise::started);
        ServerLifecycleEvents.SERVER_STOPPING.register(YesterdaysNoise::stopping);
        ServerTickEvents.END_SERVER_TICK.register(YesterdaysNoise::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> YesterdaysNoise.commands(dispatcher));
    }
}
