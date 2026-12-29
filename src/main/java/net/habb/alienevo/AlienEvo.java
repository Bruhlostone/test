package net.habb.alienevo;

import net.habb.alienevo.command.ScaleCompat;
import net.habb.alienevo.event.ServerEvents;
import net.habb.alienevo.registry.AEAbilities;
import net.habb.alienevo.registry.AEConditions;
import net.habb.alienevo.registry.ContentRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(AlienEvo.MOD_ID)
public final class AlienEvo {
    public static final String MOD_ID = "alienevo";

    public AlienEvo(IEventBus modBus) {
        ContentRegistry.register(modBus);
        AEAbilities.register(modBus);
        AEConditions.register(modBus);
        ScaleCompat.register(modBus);
        ServerEvents.register();
    }
}
