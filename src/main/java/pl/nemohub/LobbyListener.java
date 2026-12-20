package pl.nemohub;

import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class LobbyListener implements Listener {
    private final NemoHub pl;

    public LobbyListener(NemoHub pl) { this.pl = pl; }

    private boolean lobby(World w) { return w != null && w.getName().equals(pl.lobbyName()); }

    /** Admin w trybie kreatywnym może budować w lobby. */
    private boolean admin(Player p) { return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("nemohub.admin"); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.setJoinMessage(null);
        Player p = e.getPlayer();
        pl.setupPlayer(p);
        pl.welcome(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        e.setQuitMessage(null);
        pl.cleanup(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (pl.inGame.contains(e.getPlayer().getUniqueId())) return;
        e.setRespawnLocation(pl.spawn());
        org.bukkit.Bukkit.getScheduler().runTask(pl, () -> pl.giveItems(e.getPlayer()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncPlayerChatEvent e) {
        if (!pl.getConfig().getBoolean("chat.enabled", true)) return;
        String f = pl.getConfig().getString("chat.format", "&5{player} &8» &f{message}");
        f = U.c(f).replace("%", "%%").replace("{player}", "%1$s").replace("{message}", "%2$s");
        e.setFormat(f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() == EquipmentSlot.OFF_HAND) return;
        Player p = e.getPlayer();
        String tag = pl.tagOf(e.getItem());
        if (tag != null && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK
                || e.getAction() == Action.LEFT_CLICK_AIR || e.getAction() == Action.LEFT_CLICK_BLOCK)) {
            e.setCancelled(true);
            switch (tag) {
                case "selector" -> pl.openSelector(p);
                case "players" -> pl.togglePlayers(p);
                case "info" -> pl.sendInfo(p);
                default -> {}
            }
            return;
        }
        if (lobby(p.getWorld()) && !admin(p) && (e.getAction() == Action.PHYSICAL || e.getClickedBlock() != null)) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getInventory().getHolder() instanceof NemoHub.SelHolder h) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getInventory()) {
                String id = h.slots.get(e.getSlot());
                NemoHub.Mode m = id == null ? null : pl.mode(id);
                if (m != null) { p.closeInventory(); pl.connect(p, m); }
            }
            return;
        }
        if (lobby(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof NemoHub.SelHolder
                || (e.getWhoClicked() instanceof Player p && lobby(p.getWorld()) && !admin(p))) e.setCancelled(true);
    }

    @EventHandler public void onBreak(BlockBreakEvent e) { if (lobby(e.getBlock().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void onPlace(BlockPlaceEvent e) { if (lobby(e.getBlock().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void onDrop(PlayerDropItemEvent e) { if (lobby(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void onSwap(PlayerSwapHandItemsEvent e) { if (lobby(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && lobby(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && lobby(p.getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && lobby(p.getWorld())) { e.setCancelled(true); p.setFoodLevel(20); }
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) { if (lobby(e.getLocation().getWorld())) e.setCancelled(true); }

    @EventHandler
    public void onWeather(WeatherChangeEvent e) { if (lobby(e.getWorld()) && e.toWeatherState()) e.setCancelled(true); }

    /** Podwójny skok. */
    @EventHandler
    public void onFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!lobby(p.getWorld()) || !pl.getConfig().getBoolean("lobby.double-jump", true)) return;
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        e.setCancelled(true);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.setVelocity(p.getLocation().getDirection().multiply(1.1).setY(0.95));
        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.6f, 1.4f);
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation(), 25, 0.4, 0.1, 0.4, 0.3);
    }
}
