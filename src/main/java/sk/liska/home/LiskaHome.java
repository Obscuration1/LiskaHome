package sk.liska.home;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class LiskaHome extends JavaPlugin implements Listener {

    private File subor;
    private YamlConfiguration data;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        subor = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(subor);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player hrac)) return true;
        reloadConfig(); // zmeny cez FTP platia hned

        String prikaz = cmd.getName();
        String home = args.length > 0 ? args[0].toLowerCase() : "home";
        if (!home.matches("[a-z0-9_]{1,16}")) {
            sprava(hrac, "zly-nazov", home);
            return true;
        }
        String homes = "homes." + hrac.getUniqueId();
        String cesta = homes + "." + home;
        ConfigurationSection vsetky = data.getConfigurationSection(homes);
        Set<String> nazvy = vsetky == null ? Set.of() : vsetky.getKeys(false);

        switch (prikaz) {
            case "sethome" -> {
                int max = getConfig().getInt("max-homes", 5);
                if (!nazvy.contains(home) && nazvy.size() >= max) {
                    sprava(hrac, "limit", home);
                    return true;
                }
                zapis(cesta, hrac.getLocation());
                sprava(hrac, "potvrdenie", home);
                sprava(hrac, "nastaveny", home);
            }
            case "home" -> teleportuj(hrac, nacitaj(cesta), "neexistuje", home);
            case "back" -> teleportuj(hrac, nacitaj("back." + hrac.getUniqueId()), "nema-back", home);
            case "delhome" -> {
                if (!data.contains(cesta)) {
                    sprava(hrac, "neexistuje", home);
                    return true;
                }
                data.set(cesta, null);
                uloz();
                sprava(hrac, "potvrdenie", home);
                sprava(hrac, "zmazany", home);
            }
            case "homes" -> {
                sprava(hrac, "potvrdenie", home);
                sprava(hrac, "zoznam", String.join(", ", nazvy));
            }
            default -> { }
        }
        return true;
    }

    private void teleportuj(Player hrac, Location kam, String chyba, String home) {
        if (kam == null) {
            sprava(hrac, chyba, home);
        } else if (hrac.teleport(kam)) {
            sprava(hrac, "potvrdenie", home);
        }
    }

    // pamata miesto pred teleportom cez prikaz alebo plugin
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        var dovod = e.getCause();
        if (dovod == PlayerTeleportEvent.TeleportCause.COMMAND
                || dovod == PlayerTeleportEvent.TeleportCause.PLUGIN) {
            zapis("back." + e.getPlayer().getUniqueId(), e.getFrom());
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (getConfig().getBoolean("back-po-smrti")) {
            zapis("back." + e.getEntity().getUniqueId(), e.getEntity().getLocation());
        }
    }

    private void zapis(String cesta, Location l) {
        data.set(cesta + ".svet", l.getWorld().getUID().toString());
        data.set(cesta + ".x", l.getX());
        data.set(cesta + ".y", l.getY());
        data.set(cesta + ".z", l.getZ());
        data.set(cesta + ".yaw", l.getYaw());
        data.set(cesta + ".pitch", l.getPitch());
        uloz();
    }

    private Location nacitaj(String cesta) {
        String id = data.getString(cesta + ".svet");
        if (id == null) return null;
        World svet = Bukkit.getWorld(java.util.UUID.fromString(id));
        if (svet == null) return null;
        return new Location(svet, data.getDouble(cesta + ".x"), data.getDouble(cesta + ".y"),
                data.getDouble(cesta + ".z"), (float) data.getDouble(cesta + ".yaw"),
                (float) data.getDouble(cesta + ".pitch"));
    }

    private void uloz() {
        try {
            data.save(subor);
        } catch (IOException e) {
            getLogger().severe("Neda sa ulozit data.yml: " + e.getMessage());
        }
    }

    private void sprava(Player hrac, String kluc, String home) {
        String text = getConfig().getString("spravy." + kluc, "")
                .replace("%home%", home)
                .replace("%homes%", home)
                .replace("%max%", String.valueOf(getConfig().getInt("max-homes", 5)));
        hrac.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(text));
    }
}
