package com.newhaven.scanner;

import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@Mod("newhaven_scanner")
public class ScannerMod {

    // Warm mode (SCAN_WARM=1|true): boot once, stay alive, scan seeds fed over RCON via
    // /scanseed <seed>. Anything else (unset/empty/0) keeps the original one-shot: scan
    // the booted seed and halt. Empty must mean OFF so compose can always pass a default.
    private static final boolean WARM = warmEnabled(System.getenv("SCAN_WARM"));

    private static boolean warmEnabled(String v) {
        return v != null && (v.equals("1") || v.equalsIgnoreCase("true"));
    }

    public ScannerMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
    }

    private void onServerStarted(ServerStartedEvent event) {
        if (WARM) {
            // Registries + datapacks + mods are now loaded once; hold the server open
            // for /scanseed. The driver waits for this line before feeding seeds.
            System.out.println("SCANNER_WARM_READY");
            return;
        }
        runScan(event.getServer(), null);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("scanseed")
                        .requires(src -> src.hasPermission(0))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(ctx -> {
                                    runScan(ctx.getSource().getServer(), LongArgumentType.getLong(ctx, "seed"));
                                    return 1;
                                })));
    }

    /** Scan off-thread so the tick loop keeps running. One-shot halts when done; warm stays up. */
    private void runScan(MinecraftServer server, Long seed) {
        new Thread(() -> {
            try {
                if (seed == null) {
                    WorldScanner.scan(server);
                } else {
                    WorldScanner.scanSeed(server, seed);
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (!WARM) {
                    server.halt(false);
                }
            }
        }, "seed-scanner").start();
    }
}
