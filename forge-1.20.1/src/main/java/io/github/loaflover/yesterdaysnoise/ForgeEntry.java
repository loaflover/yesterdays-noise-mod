package io.github.loaflover.yesterdaysnoise;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("yesterdays_noise")
public final class ForgeEntry {
    public ForgeEntry() {
        YesterdaysNoise.init(FMLPaths.CONFIGDIR.get());
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> YesterdaysNoise.started(e.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> YesterdaysNoise.stopping(e.getServer()));
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> YesterdaysNoise.commands(e.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) YesterdaysNoise.tick(e.getServer());
        });
    }
}
