package com.rinkynooble.mffverify;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;

/** Runs one phase of the tests (-Dmffverify=dump, play or restart), printing MFFTEST lines, and stops the server. */
@Mod("mffverify")
public final class Verify {
    /** A step, and how many ticks the world runs before it. */
    record Step(String name, int ticks, Runnable work) {
    }

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int failed;
    private static int passed;
    private static int waited;

    public Verify() {
        MinecraftForge.EVENT_BUS.addListener(this::started);
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void started(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        switch (System.getProperty("mffverify", "play")) {
            case "dump" -> step("dump", 1, () -> Dump.write(level));
            case "restart" -> new PlayTests(level).afterRestart();
            default -> new PlayTests(level).all();
        }
    }

    static void step(String name, int ticks, Runnable work) {
        STEPS.add(new Step(name, ticks, work));
    }

    static void check(String what, Object got, Object want) {
        boolean good = String.valueOf(got).equals(String.valueOf(want));
        passed += good ? 1 : 0;
        failed += good ? 0 : 1;
        System.out.println("MFFTEST " + (good ? "ok   " + what : "FAIL " + what + ": " + got + ", not " + want));
    }

    static void check(String what, boolean good) {
        check(what, good, true);
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || waited < 0) {
            return;
        }
        if (STEPS.isEmpty()) {
            System.out.println("MFFTEST RESULT " + (failed == 0 ? "pass" : "FAIL") + " " + passed + " passed, " + failed + " failed");
            waited = -1;
            event.getServer().halt(false);
        } else if (waited++ >= STEPS.peek().ticks()) {
            Step step = STEPS.poll();
            waited = 0;
            try {
                step.work().run();
            } catch (Throwable e) {
                check(step.name() + " threw " + e, false);
                e.printStackTrace();
            }
        }
    }
}
