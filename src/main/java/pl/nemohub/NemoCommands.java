package pl.nemohub;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

public final class NemoCommands implements CommandExecutor, TabCompleter {
    private static final String P = "§5[NemoHub] §d";
    private final NemoHub pl;

    public NemoCommands(NemoHub pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("ip")) {
            s.sendMessage(U.c("&5» &dIP serwera: &f" + pl.getConfig().getString("server.ip", "")));
            return true;
        }
        Player p = s instanceof Player pp ? pp : null;
        if (a.length == 0) {
            if (p == null) { s.sendMessage(P + "Tylko dla graczy."); return true; }
            pl.setupPlayer(p);
            p.sendMessage(U.c("&5» &dTeleportacja na spawn lobby."));
            return true;
        }
        if (!s.hasPermission("nemohub.admin")) { s.sendMessage(P + "§cBrak uprawnień."); return true; }

        switch (a[0].toLowerCase()) {
            case "build" -> {
                LobbyBuilder.build(pl);
                s.sendMessage(P + "Mapa lobby zbudowana od nowa (nad 0,100,0 w świecie " + pl.lobbyName() + ").");
                if (p != null) p.teleport(pl.spawn());
            }
            case "setspawn" -> {
                if (p == null) return true;
                pl.getConfig().set("lobby.spawn", U.str(p.getLocation()));
                pl.saveConfig();
                s.sendMessage(P + "Ustawiono spawn lobby.");
            }
            case "reload" -> { pl.reloadAll(); s.sendMessage(P + "Przeładowano konfigurację."); }
            case "mode" -> mode(s, p, a);
            default -> help(s);
        }
        return true;
    }

    private void help(CommandSender s) {
        for (String x : new String[]{
                "/lobby §7- spawn", "/lobby build §7- zbuduj mapę od nowa", "/lobby setspawn", "/lobby reload",
                "/lobby mode list", "/lobby mode add <id> <nazwa...>", "/lobby mode remove <id>",
                "/lobby mode set <id> bungee <serwer>", "/lobby mode set <id> location §7(tu gdzie stoisz)",
                "/lobby mode set <id> command <komenda...>", "/lobby mode name <id> <nazwa...>",
                "/lobby mode icon <id> <MATERIAL>", "/lobby mode slot <id> <numer>"})
            s.sendMessage("§d" + x);
    }

    private void mode(CommandSender s, Player p, String[] a) {
        if (a.length < 2) { help(s); return; }
        var cfg = pl.getConfig();
        switch (a[1].toLowerCase()) {
            case "list" -> {
                for (NemoHub.Mode m : pl.modes())
                    s.sendMessage("§d" + m.id() + " §7| " + U.c(m.name()) + " §7| " + m.type() + " | slot " + m.slot()
                            + " | server=" + m.server() + " | loc=" + (m.location().isEmpty() ? "-" : "ustawiona") + " | cmd=" + m.command());
            }
            case "add" -> {
                if (a.length < 4) { s.sendMessage(P + "§cUżycie: /lobby mode add <id> <nazwa...>"); return; }
                String id = a[2].toLowerCase();
                if (!id.matches("[a-z0-9_-]{1,24}") || cfg.contains("modes." + id)) { s.sendMessage(P + "§cZłe id lub tryb już istnieje."); return; }
                Set<Integer> used = new HashSet<>();
                for (NemoHub.Mode m : pl.modes()) used.add(m.slot());
                int slot = 10;
                while (used.contains(slot)) slot++;
                String name = String.join(" ", Arrays.copyOfRange(a, 3, a.length));
                String b = "modes." + id;
                cfg.set(b + ".name", name); cfg.set(b + ".icon", "NETHER_STAR"); cfg.set(b + ".slot", slot);
                cfg.set(b + ".lore", List.of("&7Opis trybu", "", "&dGraczy: &f%online%", "", "&eKliknij, aby dołączyć!"));
                cfg.set(b + ".type", "LOCATION"); cfg.set(b + ".server", ""); cfg.set(b + ".location", ""); cfg.set(b + ".command", ""); cfg.set(b + ".pad", "");
                pl.saveConfig();
                s.sendMessage(P + "Dodano tryb §f" + id + "§d. Ustaw teleport (/lobby mode set " + id + " ...) i wpisz /lobby build, aby pojawiła się platforma.");
            }
            case "remove" -> {
                if (a.length < 3 || !cfg.contains("modes." + a[2].toLowerCase())) { s.sendMessage(P + "§cNie ma takiego trybu."); return; }
                cfg.set("modes." + a[2].toLowerCase(), null); pl.saveConfig();
                s.sendMessage(P + "Usunięto tryb. Wpisz /lobby build, aby odświeżyć mapę.");
            }
            case "set" -> {
                if (a.length < 4 || pl.mode(a[2]) == null) { s.sendMessage(P + "§cUżycie: /lobby mode set <id> <bungee|location|command> ..."); return; }
                String b = "modes." + pl.mode(a[2]).id();
                switch (a[3].toLowerCase()) {
                    case "bungee" -> {
                        if (a.length < 5) { s.sendMessage(P + "§cPodaj nazwę serwera z proxy."); return; }
                        cfg.set(b + ".type", "BUNGEE"); cfg.set(b + ".server", a[4]);
                        s.sendMessage(P + "Tryb przenosi na serwer §f" + a[4] + "§d (BungeeCord/Velocity).");
                    }
                    case "location" -> {
                        if (p == null) return;
                        Location l = p.getLocation();
                        cfg.set(b + ".type", "LOCATION"); cfg.set(b + ".location", U.str(l));
                        s.sendMessage(P + "Tryb teleportuje na Twoją obecną pozycję.");
                    }
                    case "command" -> {
                        if (a.length < 5) { s.sendMessage(P + "§cPodaj komendę."); return; }
                        cfg.set(b + ".type", "COMMAND"); cfg.set(b + ".command", String.join(" ", Arrays.copyOfRange(a, 4, a.length)).replaceFirst("^/", ""));
                        s.sendMessage(P + "Tryb wykonuje komendę.");
                    }
                    default -> { s.sendMessage(P + "§cbungee | location | command"); return; }
                }
                pl.saveConfig();
            }
            case "name" -> {
                if (a.length < 4 || pl.mode(a[2]) == null) { s.sendMessage(P + "§cUżycie: /lobby mode name <id> <nazwa...>"); return; }
                cfg.set("modes." + pl.mode(a[2]).id() + ".name", String.join(" ", Arrays.copyOfRange(a, 3, a.length)));
                pl.saveConfig(); s.sendMessage(P + "Zmieniono nazwę (platforma odświeży się po /lobby build).");
            }
            case "icon" -> {
                if (a.length < 4 || pl.mode(a[2]) == null || Material.matchMaterial(a[3]) == null) { s.sendMessage(P + "§cUżycie: /lobby mode icon <id> <MATERIAL>"); return; }
                cfg.set("modes." + pl.mode(a[2]).id() + ".icon", a[3].toUpperCase()); pl.saveConfig(); s.sendMessage(P + "Zmieniono ikonę.");
            }
            case "slot" -> {
                if (a.length < 4 || pl.mode(a[2]) == null) { s.sendMessage(P + "§cUżycie: /lobby mode slot <id> <numer>"); return; }
                try { cfg.set("modes." + pl.mode(a[2]).id() + ".slot", Integer.parseInt(a[3])); pl.saveConfig(); s.sendMessage(P + "Zmieniono slot."); }
                catch (NumberFormatException e) { s.sendMessage(P + "§cSlot musi być liczbą."); }
            }
            default -> help(s);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("nemohub.admin") || c.getName().equalsIgnoreCase("ip")) return out;
        if (a.length == 1) out.addAll(List.of("build", "setspawn", "reload", "mode"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("mode")) out.addAll(List.of("list", "add", "remove", "set", "name", "icon", "slot"));
        else if (a.length == 3 && a[0].equalsIgnoreCase("mode") && !a[1].equalsIgnoreCase("add") && !a[1].equalsIgnoreCase("list"))
            for (NemoHub.Mode m : pl.modes()) out.add(m.id());
        else if (a.length == 4 && a[1].equalsIgnoreCase("set")) out.addAll(List.of("bungee", "location", "command"));
        String cur = a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(cur)).collect(Collectors.toList());
    }
}
