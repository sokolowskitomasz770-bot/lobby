package pl.nemohub;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.Locale;

public final class U {
    private U() {}

    public static String c(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }

    public static Location loc(String s) {
        try {
            String[] a = s.split(",");
            World w = Bukkit.getWorld(a[0]);
            if (w == null) return null;
            return new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                    Float.parseFloat(a[4]), Float.parseFloat(a[5]));
        } catch (Exception e) { return null; }
    }

    public static String str(Location l) {
        return String.format(Locale.US, "%s,%.2f,%.2f,%.2f,%.1f,%.1f",
                l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }
}
