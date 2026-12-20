package pl.nemohub;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.List;

/** Buduje fioletową wyspę lobby: platforma, mur ze szkła, słupy, iglica i platformy trybów. */
public final class LobbyBuilder {
    public static final int Y = 100, R = 26;
    public static final String TAG = "nemohub_build";

    private LobbyBuilder() {}

    private static void set(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() != m) b.setType(m, false);
    }

    private static Material floor(int dx, int dz, double d) {
        boolean ch = ((dx + dz) & 1) == 0;
        if (d < 3) return Material.AMETHYST_BLOCK;
        if (d < 4) return Material.BLACK_CONCRETE;
        if (d < 12) return ch ? Material.PURPLE_CONCRETE : Material.PURPLE_TERRACOTTA;
        if (d < 13) return Material.BLACK_CONCRETE;
        if (d < 14) return Material.PURPUR_BLOCK;
        if (d < R - 2) return ch ? Material.PURPLE_TERRACOTTA : Material.BLACK_CONCRETE;
        return Material.PURPUR_BLOCK;
    }

    private static void text(World w, double x, double y, double z, String text, float scale) {
        w.spawn(new Location(w, x, y, z), TextDisplay.class, td -> {
            td.setText(U.c(text));
            td.setBillboard(Display.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setShadowed(true);
            td.setViewRange(2.5f);
            td.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            td.addScoreboardTag(TAG);
            td.setPersistent(true);
        });
    }

    public static void build(NemoHub pl) {
        World w = pl.lobbyWorld();
        for (int cx = -4; cx <= 4; cx++) for (int cz = -4; cz <= 4; cz++) w.getChunkAt(cx, cz);
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();

        // czyszczenie
        for (int dx = -R - 3; dx <= R + 3; dx++)
            for (int dz = -R - 3; dz <= R + 3; dz++)
                for (int y = Y - 13; y <= Y + 16; y++) set(w, dx, y, dz, Material.AIR);

        // wyspa
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > R) continue;
                set(w, dx, Y, dz, floor(dx, dz, d));
                int depth = (int) ((R - d) * 0.35) + 2;
                for (int k = 1; k <= depth; k++)
                    set(w, dx, Y - k, dz, k == depth ? Material.CRYING_OBSIDIAN : (k % 3 == 0 ? Material.AMETHYST_BLOCK : Material.OBSIDIAN));
            }

        // podswietlenie podlogi (crying obsidian)
        for (int ring : new int[]{9, 20})
            for (int i = 0; i < 12; i++) {
                double a = Math.toRadians(i * 30 + (ring == 20 ? 15 : 0));
                set(w, (int) Math.round(Math.cos(a) * ring), Y, (int) Math.round(Math.sin(a) * ring), Material.CRYING_OBSIDIAN);
            }

        // mur ze szkla
        for (int deg = 0; deg < 360; deg++) {
            double a = Math.toRadians(deg);
            int x = (int) Math.round(Math.cos(a) * (R - 1)), z = (int) Math.round(Math.sin(a) * (R - 1));
            set(w, x, Y + 1, z, Material.PURPLE_STAINED_GLASS);
            set(w, x, Y + 2, z, Material.PURPLE_STAINED_GLASS);
        }
        // slupy
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(i * 15);
            int x = (int) Math.round(Math.cos(a) * (R - 1)), z = (int) Math.round(Math.sin(a) * (R - 1));
            for (int h = 1; h <= 4; h++) set(w, x, Y + h, z, Material.PURPUR_PILLAR);
            set(w, x, Y + 5, z, Material.CRYING_OBSIDIAN);
            set(w, x, Y + 6, z, Material.END_ROD);
        }

        // iglica centralna
        for (int y = 1; y <= 10; y++) set(w, 0, Y + y, 0, y % 2 == 0 ? Material.CRYING_OBSIDIAN : Material.AMETHYST_BLOCK);
        set(w, 0, Y + 11, 0, Material.END_ROD);
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            for (int h = 1; h <= 3; h++) set(w, o[0], Y + h, o[1], Material.AMETHYST_BLOCK);
            set(w, o[0], Y + 4, o[1], Material.END_ROD);
        }
        String name = pl.getConfig().getString("server.name", "NEMO HUB");
        text(w, 0.5, Y + 14, 0.5, "&5&l" + name, 5f);
        text(w, 0.5, Y + 12, 0.5, "&d" + pl.getConfig().getString("server.ip", ""), 1.8f);

        // platformy trybow
        List<NemoHub.Mode> modes = pl.modes();
        int n = Math.max(1, modes.size());
        for (int i = 0; i < modes.size(); i++) {
            NemoHub.Mode m = modes.get(i);
            double a = 2 * Math.PI * i / n;
            int px = (int) Math.round(Math.sin(a) * 17), pz = -(int) Math.round(Math.cos(a) * 17);
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > 3.2) continue;
                    set(w, px + dx, Y, pz + dz, d < 1.6 ? Material.CRYING_OBSIDIAN : d < 2.6 ? Material.OBSIDIAN : Material.PURPUR_BLOCK);
                }
            for (int[] o : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
                for (int h = 1; h <= 3; h++) set(w, px + o[0], Y + h, pz + o[1], Material.PURPUR_PILLAR);
                set(w, px + o[0], Y + 4, pz + o[1], Material.END_ROD);
            }
            text(w, px + 0.5, Y + 4.6, pz + 0.5, m.name() + "\n&7Wejdź na platformę", 1.6f);
            pl.getConfig().set("modes." + m.id() + ".pad", U.str(new Location(w, px + 0.5, Y + 1, pz + 0.5, 0, 0)));
        }

        Location spawn = new Location(w, 0.5, Y + 1, 8.5, 180f, 0f);
        pl.getConfig().set("lobby.spawn", U.str(spawn));
        pl.getConfig().set("lobby.built", true);
        pl.saveConfig();
        w.setSpawnLocation(0, Y + 1, 8);
    }
}
