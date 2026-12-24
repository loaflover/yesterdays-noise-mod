package io.github.loaflover.yesterdaysnoise;

import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("yesterdays_noise")
public final class NeoForgeEntry {
    public NeoForgeEntry() {
        YesterdaysNoise.init(FMLPaths.CONFIGDIR.get());
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> YesterdaysNoise.started(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> YesterdaysNoise.stopping(e.getServer()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> YesterdaysNoise.commands(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> YesterdaysNoise.tick(e.getServer()));
    }
}
