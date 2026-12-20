package pl.nemohub;

import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.block.Biome;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class NemoHub extends JavaPlugin implements PluginMessageListener {
    public record Mode(String id, String name, Material icon, int slot, List<String> lore,
                       String type, String server, String location, String command, String pad) {}

    public static final class SelHolder implements InventoryHolder {
        public Inventory inv;
        public final Map<Integer, String> slots = new HashMap<>();
        @Override public Inventory getInventory() { return inv; }
    }

    /** Pusty świat. */
    static final class VoidGen extends ChunkGenerator {
        @Override public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
            return new BiomeProvider() {
                @Override public Biome getBiome(WorldInfo i, int x, int y, int z) { return Biome.THE_VOID; }
                @Override public List<Biome> getBiomes(WorldInfo i) { return List.of(Biome.THE_VOID); }
            };
        }
        @Override public Location getFixedSpawnLocation(World world, Random random) { return new Location(world, 0.5, LobbyBuilder.Y + 1, 8.5); }
        @Override public boolean shouldGenerateStructures() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
    }

    public final Map<String, Integer> counts = new HashMap<>();
    public int net = -1;
    public final Set<UUID> hidden = new HashSet<>();
    private final Map<UUID, Long> cd = new HashMap<>();
    public final Set<UUID> inGame = new HashSet<>();
    private BossBar bar;
    private NamespacedKey tagKey;
    private int tick;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tagKey = new NamespacedKey(this, "nh_item");
        lobbyWorld();
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getMessenger().registerIncomingPluginChannel(this, "BungeeCord", this);
        getServer().getPluginManager().registerEvents(new LobbyListener(this), this);
        NemoCommands cmd = new NemoCommands(this);
        for (String n : new String[]{"lobby", "ip"}) {
            PluginCommand pc = getCommand(n);
            if (pc != null) { pc.setExecutor(cmd); pc.setTabCompleter(cmd); }
        }
        initBar();
        if (getConfig().getBoolean("lobby.auto-build", true) && !getConfig().getBoolean("lobby.built", false))
            Bukkit.getScheduler().runTask(this, () -> { LobbyBuilder.build(this); getLogger().info("Zbudowano mape lobby."); });
        Bukkit.getScheduler().runTaskTimer(this, this::fast, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(this, this::slow, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::netTask, 40L, 200L);
        for (Player p : Bukkit.getOnlinePlayers()) setupPlayer(p);
    }

    @Override
    public void onDisable() { if (bar != null) bar.removeAll(); }

    // ===== swiat / spawn =====
    public String lobbyName() { return getConfig().getString("lobby.world", "nemohub_lobby"); }

    public World lobbyWorld() {
        World w = Bukkit.getWorld(lobbyName());
        if (w == null) {
            WorldCreator wc = new WorldCreator(lobbyName());
            wc.generator(new VoidGen());
            wc.generateStructures(false);
            w = wc.createWorld();
        }
        return w;
    }

    public Location spawn() {
        Location l = U.loc(getConfig().getString("lobby.spawn", ""));
        return l != null ? l : new Location(lobbyWorld(), 0.5, LobbyBuilder.Y + 1, 8.5, 180f, 0f);
    }

    // ===== placeholdery =====
    public String ph(String s, Player p) {
        int on = net >= 0 ? net : Bukkit.getOnlinePlayers().size();
        return U.c(s.replace("%player%", p == null ? "" : p.getName())
                .replace("%online%", String.valueOf(on))
                .replace("%ip%", getConfig().getString("server.ip", ""))
                .replace("%server%", getConfig().getString("server.name", "NEMO HUB"))
                .replace("%date%", new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date())));
    }

    private String joinLines(List<String> l, Player p) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) { if (i > 0) sb.append('\n'); sb.append(ph(l.get(i), p)); }
        return sb.toString();
    }

    // ===== przedmioty =====
    public ItemStack item(Material m, String name, List<String> lore, String tag) {
        ItemStack i = new ItemStack(m);
        ItemMeta im = i.getItemMeta();
        im.setDisplayName(U.c(name));
        List<String> l = new ArrayList<>();
        for (String s : lore) l.add(U.c(s));
        im.setLore(l);
        im.addItemFlags(ItemFlag.values());
        if (tag != null) im.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, tag);
        i.setItemMeta(im);
        return i;
    }

    public String tagOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
    }

    private ItemStack playersItem(Player p) {
        boolean h = hidden.contains(p.getUniqueId());
        return item(h ? Material.GRAY_DYE : Material.LIME_DYE, h ? "&dGracze: &cUkryci" : "&dGracze: &aWidoczni",
                getConfig().getStringList("items.players.lore"), "players");
    }

    public void giveItems(Player p) {
        FileConfiguration c = getConfig();
        p.getInventory().setItem(c.getInt("items.selector.slot", 4), item(Material.COMPASS,
                c.getString("items.selector.name", "&5&lWybór trybów"), c.getStringList("items.selector.lore"), "selector"));
        p.getInventory().setItem(c.getInt("items.players.slot", 8), playersItem(p));
        p.getInventory().setItem(c.getInt("items.info.slot", 0), item(Material.BOOK,
                c.getString("items.info.name", "&dInformacje"), c.getStringList("items.info.lore"), "info"));
    }

    public void togglePlayers(Player p) {
        if (hidden.remove(p.getUniqueId())) {
            for (Player o : Bukkit.getOnlinePlayers()) p.showPlayer(this, o);
        } else {
            hidden.add(p.getUniqueId());
            for (Player o : Bukkit.getOnlinePlayers()) if (o != p) p.hidePlayer(this, o);
        }
        p.getInventory().setItem(getConfig().getInt("items.players.slot", 8), playersItem(p));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
    }

    public void sendInfo(Player p) {
        for (String s : getConfig().getStringList("info.lines")) p.sendMessage(ph(s, p));
    }

    // ===== gracz =====
    public void setupPlayer(Player p) {
        FileConfiguration c = getConfig();
        inGame.remove(p.getUniqueId());
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setHealth(20); p.setFoodLevel(20); p.setFireTicks(0); p.setLevel(0); p.setExp(0);
        if (c.getBoolean("lobby.adventure-mode", true)) p.setGameMode(GameMode.ADVENTURE);
        giveItems(p);
        p.setAllowFlight(c.getBoolean("lobby.double-jump", true) && p.getGameMode() != GameMode.SPECTATOR);
        p.teleport(spawn());
        p.setPlayerTime(c.getInt("lobby.night-time", 18000), false);
        p.setPlayerWeather(WeatherType.CLEAR);
        if (bar != null) bar.addPlayer(p);
        board(p);
        tab(p);
        for (UUID id : hidden) { Player v = Bukkit.getPlayer(id); if (v != null && v != p) v.hidePlayer(this, p); }
        for (Player o : Bukkit.getOnlinePlayers()) if (hidden.contains(p.getUniqueId()) && o != p) p.hidePlayer(this, o);
    }

    public void welcome(Player p) {
        FileConfiguration c = getConfig();
        p.sendTitle(ph(c.getString("join.title", ""), p), ph(c.getString("join.subtitle", ""), p), 10, 50, 15);
        for (String s : c.getStringList("join.messages")) p.sendMessage(ph(s, p));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
    }

    public void cleanup(Player p) {
        if (bar != null) bar.removePlayer(p);
        hidden.remove(p.getUniqueId());
        cd.remove(p.getUniqueId());
        inGame.remove(p.getUniqueId());
    }

    private void initBar() {
        if (bar != null) { bar.removeAll(); bar = null; }
        if (!getConfig().getBoolean("bossbar.enabled", true)) return;
        BarColor col;
        try { col = BarColor.valueOf(getConfig().getString("bossbar.color", "PURPLE").toUpperCase()); } catch (Exception e) { col = BarColor.PURPLE; }
        bar = Bukkit.createBossBar(ph(getConfig().getString("bossbar.text", ""), null), col, BarStyle.SOLID);
        for (Player p : Bukkit.getOnlinePlayers()) bar.addPlayer(p);
    }

    public void reloadAll() {
        reloadConfig();
        initBar();
        for (Player p : Bukkit.getOnlinePlayers()) { if (inGame.contains(p.getUniqueId())) continue; giveItems(p); board(p); tab(p); }
    }

    /** Zdejmuje z gracza wszystko co lobby: przedmioty, scoreboard, bossbar, tryb przygodowy, latanie. */
    public void leaveLobby(Player p) {
        if (!getConfig().getBoolean("lobby.clear-on-leave", true)) return;
        inGame.add(p.getUniqueId());
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        p.setGameMode(GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (bar != null) bar.removePlayer(p);
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        p.setPlayerListHeaderFooter("", "");
        p.resetPlayerTime();
        p.resetPlayerWeather();
        p.setHealth(20); p.setFoodLevel(20); p.setFireTicks(0);
        if (hidden.remove(p.getUniqueId())) for (Player o : Bukkit.getOnlinePlayers()) p.showPlayer(this, o);
    }

    // ===== scoreboard / tab =====
    private void board(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sb.registerNewObjective("nh", Criteria.DUMMY, ph(getConfig().getString("scoreboard.title", "&5&lNEMO HUB"), p));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        try { o.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank()); } catch (Throwable ignored) {}
        int n = Math.min(15, getConfig().getStringList("scoreboard.lines").size());
        for (int i = 0; i < n; i++) {
            String entry = "§" + Integer.toHexString(i) + "§r";
            Team t = sb.registerNewTeam("l" + i);
            t.addEntry(entry);
            o.getScore(entry).setScore(n - i);
        }
        p.setScoreboard(sb);
        updateBoard(p);
    }

    private void updateBoard(Player p) {
        Scoreboard sb = p.getScoreboard();
        Objective o = sb.getObjective("nh");
        if (o == null) { board(p); return; }
        List<String> lines = getConfig().getStringList("scoreboard.lines");
        o.setDisplayName(ph(getConfig().getString("scoreboard.title", "&5&lNEMO HUB"), p));
        for (int i = 0; i < Math.min(15, lines.size()); i++) {
            Team t = sb.getTeam("l" + i);
            if (t != null) t.setPrefix(ph(lines.get(i), p));
        }
    }

    private void tab(Player p) {
        p.setPlayerListHeaderFooter(joinLines(getConfig().getStringList("tab.header"), p), joinLines(getConfig().getStringList("tab.footer"), p));
    }

    // ===== zadania =====
    private void fast() {
        tick++;
        World w = lobbyWorld();
        if (w == null) return;
        Location sp = spawn();
        List<Mode> ms = modes();
        long now = System.currentTimeMillis();
        boolean dj = getConfig().getBoolean("lobby.double-jump", true);
        for (Player p : w.getPlayers()) {
            Location l = p.getLocation();
            if (l.getY() < sp.getY() - 40) {
                p.teleport(sp);
                p.playSound(sp, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            }
            GameMode gm = p.getGameMode();
            if (dj && gm != GameMode.CREATIVE && gm != GameMode.SPECTATOR && !p.getAllowFlight() && p.isOnGround()) p.setAllowFlight(true);
            for (Mode m : ms) {
                Location pad = U.loc(m.pad());
                if (pad == null || pad.getWorld() != w) continue;
                double dx = l.getX() - pad.getX(), dz = l.getZ() - pad.getZ();
                if (dx * dx + dz * dz <= 5.0 && Math.abs(l.getY() - pad.getY()) < 2.5 && now - cd.getOrDefault(p.getUniqueId(), 0L) > 4000) {
                    cd.put(p.getUniqueId(), now);
                    connect(p, m);
                }
            }
        }
        if (tick % 2 == 0 && !w.getPlayers().isEmpty())
            for (Mode m : ms) {
                Location pad = U.loc(m.pad());
                if (pad == null || pad.getWorld() != w) continue;
                w.spawnParticle(Particle.END_ROD, pad.clone().add(0, 1.3, 0), 3, 0.6, 1.0, 0.6, 0.01);
                w.spawnParticle(Particle.PORTAL, pad.clone().add(0, 1.0, 0), 8, 0.8, 0.8, 0.8, 0.2);
            }
    }

    private void slow() {
        World w = lobbyWorld();
        if (w != null) w.setTime(getConfig().getInt("lobby.night-time", 18000));
        for (Player p : Bukkit.getOnlinePlayers()) { if (inGame.contains(p.getUniqueId())) continue; updateBoard(p); tab(p); }
        if (bar != null) bar.setTitle(ph(getConfig().getString("bossbar.text", ""), null));
    }

    private void netTask() {
        Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        if (any == null) return;
        send(any, "PlayerCount", "ALL");
        for (Mode m : modes()) if (m.type().equals("BUNGEE") && !m.server().isEmpty()) send(any, "PlayerCount", m.server());
    }

    private void send(Player p, String... parts) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream o = new DataOutputStream(b);
            for (String s : parts) o.writeUTF(s);
            p.sendPluginMessage(this, "BungeeCord", b.toByteArray());
        } catch (IOException ignored) {}
    }

    @Override
    public void onPluginMessageReceived(String ch, Player p, byte[] msg) {
        if (!ch.equals("BungeeCord")) return;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(msg));
            if (in.readUTF().equals("PlayerCount")) {
                String s = in.readUTF();
                int c = in.readInt();
                if (s.equals("ALL")) net = c; else counts.put(s.toLowerCase(), c);
            }
        } catch (IOException ignored) {}
    }

    // ===== tryby =====
    public List<Mode> modes() {
        List<Mode> l = new ArrayList<>();
        ConfigurationSection s = getConfig().getConfigurationSection("modes");
        if (s == null) return l;
        for (String id : s.getKeys(false)) {
            ConfigurationSection m = s.getConfigurationSection(id);
            if (m == null) continue;
            Material ic = Material.matchMaterial(m.getString("icon", "COMPASS"));
            l.add(new Mode(id, m.getString("name", id), ic == null ? Material.COMPASS : ic, m.getInt("slot", 13), m.getStringList("lore"),
                    m.getString("type", "BUNGEE").toUpperCase(), m.getString("server", ""), m.getString("location", ""),
                    m.getString("command", ""), m.getString("pad", "")));
        }
        return l;
    }

    public Mode mode(String id) {
        for (Mode m : modes()) if (m.id().equalsIgnoreCase(id)) return m;
        return null;
    }

    private String online(Mode m) {
        if (m.type().equals("BUNGEE")) { Integer c = counts.get(m.server().toLowerCase()); return c == null ? "?" : String.valueOf(c); }
        if (m.type().equals("LOCATION")) { Location l = U.loc(m.location()); return l == null ? "-" : String.valueOf(l.getWorld().getPlayers().size()); }
        return "-";
    }

    public void openSelector(Player p) {
        int rows = Math.max(1, Math.min(6, getConfig().getInt("selector.rows", 3)));
        SelHolder h = new SelHolder();
        Inventory inv = Bukkit.createInventory(h, rows * 9, U.c(getConfig().getString("selector.title", "&5&lWybierz tryb")));
        h.inv = inv;
        ItemStack filler = item(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), null);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
        for (Mode m : modes()) {
            if (m.slot() < 0 || m.slot() >= inv.getSize()) continue;
            List<String> lore = new ArrayList<>();
            for (String s : m.lore()) lore.add(s.replace("%online%", online(m)));
            inv.setItem(m.slot(), item(m.icon(), m.name(), lore, null));
            h.slots.put(m.slot(), m.id());
        }
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);
    }

    public void connect(Player p, Mode m) {
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
        switch (m.type()) {
            case "BUNGEE" -> {
                if (m.server().isEmpty()) { p.sendMessage(U.c("&cTryb nie ma ustawionego serwera. Admin: /lobby mode set " + m.id() + " bungee <serwer>")); return; }
                p.sendMessage(U.c("&5» &dŁączenie z trybem &f" + U.c(m.name()) + "&d..."));
                send(p, "Connect", m.server());
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (p.isOnline()) p.sendMessage(U.c("&cNie udało się połączyć. Sprawdź, czy serwer '" + m.server() + "' istnieje w BungeeCord/Velocity i działa."));
                }, 60L);
            }
            case "LOCATION" -> {
                Location l = U.loc(m.location());
                if (l == null) { p.sendMessage(U.c("&cTeleport nie jest ustawiony. Admin: stań w miejscu i wpisz /lobby mode set " + m.id() + " location")); return; }
                leaveLobby(p);
                p.teleport(l);
                p.sendTitle(U.c(m.name()), U.c("&7Powodzenia!"), 5, 30, 10);
            }
            case "COMMAND" -> {
                if (m.command().isEmpty()) { p.sendMessage(U.c("&cKomenda nie jest ustawiona.")); return; }
                leaveLobby(p);
                p.performCommand(m.command().replace("%player%", p.getName()));
            }
            default -> p.sendMessage(U.c("&cNieznany typ trybu."));
        }
    }
}
