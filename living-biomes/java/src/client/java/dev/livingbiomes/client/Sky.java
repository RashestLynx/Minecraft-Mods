package dev.livingbiomes.client;

import dev.livingbiomes.GroundPayload;
import dev.livingbiomes.SkyPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the client currently knows about the weather, smoothed between updates. */
public final class Sky {
    static final class Puff {
        double fromX, fromY, fromZ, toX, toY, toZ;
        int level, ground, age, ticks, update;
        /** Ticks of rain or filling left to show. */
        int rain, fill;

        double at(double from, double to, float partial) { return Mth.lerp(Math.min(1, (age + partial) / ticks), from, to); }
        double x(float partial) { return at(fromX, toX, partial); }
        double y(float partial) { return at(fromY, toY, partial); }
        double z(float partial) { return at(fromZ, toZ, partial); }
    }

    /** A "+1" or "-1" floating up and fading. */
    static final class Popup {
        final String text;
        final double x, y, z;
        final int color;
        int age;

        Popup(String text, double x, double y, double z, int color) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
        }
    }

    static final int POPUP_TICKS = 20;
    static final Map<Integer, Puff> PUFFS = new HashMap<>();
    static final List<Popup> POPUPS = new ArrayList<>();
    static GroundPayload ground;
    static int day, windX, windZ;
    private static boolean active;
    private static int update;

    private Sky() {}

    public static boolean isActive() {
        Level level = Minecraft.getInstance().level;
        return active && level != null && level.dimension() == Level.OVERWORLD;
    }

    static void clear() {
        active = false;
        ground = null;
        PUFFS.clear();
        POPUPS.clear();
    }

    static void tick() {
        for (Puff p : PUFFS.values()) {
            p.age++;
            if (p.rain > 0) p.rain--;
            if (p.fill > 0) p.fill--;
        }
        POPUPS.removeIf(p -> ++p.age >= POPUP_TICKS);
    }

    private static boolean near(double x, double z) {
        var player = Minecraft.getInstance().player;
        return player != null && POPUPS.size() < 60 && player.distanceToSqr(x, player.getY(), z) < 64 * 64;
    }

    static void accept(SkyPayload sky) {
        active = sky.active();
        day = sky.day();
        windX = sky.windX();
        windZ = sky.windZ();
        update++;
        for (SkyPayload.Puff s : sky.clouds()) {
            double x = s.x() * 4 + 2, z = s.z() * 4 + 2, y = Math.max(105, s.ground() + 26);
            // Neighbouring clouds overlap; tiny offsets stop their faces flickering.
            x += (s.id() % 5) * 0.11;
            y += (s.id() % 11) * 0.23;
            z += (s.id() % 7) * 0.09;
            Puff p = PUFFS.get(s.id());
            if (p == null) {
                PUFFS.put(s.id(), p = new Puff());
                p.fromX = p.toX = x;
                p.fromY = p.toY = y;
                p.fromZ = p.toZ = z;
                p.ticks = 1;
                p.level = s.level();
            }
            double nowX = p.x(0), nowY = p.y(0), nowZ = p.z(0);
            p.fromX = nowX;
            p.fromY = nowY;
            p.fromZ = nowZ;
            p.toX = x;
            p.toY = y;
            p.toZ = z;
            p.age = 0;
            // One extra tick hides network jitter.
            p.ticks = sky.ticks() + 1;
            if (s.level() < p.level && near(x, z)) POPUPS.add(new Popup("-" + (p.level - s.level()), nowX + 5, nowY + 9, nowZ, 0xFF7755));
            if (s.raining()) p.rain = 12;
            if (s.filling()) p.fill = 8;
            p.level = s.level();
            p.ground = s.ground();
            p.update = update;
        }
        PUFFS.values().removeIf(p -> p.update != update);
    }

    static void accept(GroundPayload next) {
        GroundPayload old = ground;
        ground = next;
        if (old == null) return;
        int size = GroundPayload.SIZE;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int ox = x + next.cellX() - old.cellX(), oz = z + next.cellZ() - old.cellZ();
                if (ox < 0 || oz < 0 || ox >= size || oz >= size) continue;
                int now = next.moisture()[z * size + x], before = old.moisture()[oz * size + ox];
                if (now == 15 || before == 15 || now <= before) continue;
                double wx = (next.cellX() + x) * 4 + 2, wz = (next.cellZ() + z) * 4 + 2;
                if (near(wx, wz)) POPUPS.add(new Popup("+" + (now - before), wx, next.height()[z * size + x] + 3.5, wz, 0x66DDEE));
            }
        }
    }
}
