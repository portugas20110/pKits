package pkits.managers;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import pkits.PKitsPlugin;
import pkits.models.Kit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class CooldownManager {

    private static final Object LOCK = new Object();

    private final PKitsPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private long version;
    private long writtenVersion;

    public CooldownManager(PKitsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public long getLastClaim(UUID playerId, String kitId) {
        return data.getLong("players." + playerId + "." + kitId, 0L);
    }

    public long remainingSeconds(UUID playerId, Kit kit) {
        long last = getLastClaim(playerId, kit.getId());
        if (last <= 0L) {
            return 0L;
        }
        if (kit.getCooldown() < 0L) {
            return -1L;
        }
        long remaining = last + kit.getCooldown() * 1000L - System.currentTimeMillis();
        return remaining <= 0L ? 0L : (remaining + 999L) / 1000L;
    }

    public void markClaimed(UUID playerId, String kitId) {
        data.set("players." + playerId + "." + kitId, System.currentTimeMillis());
        saveAsync();
    }

    public void clearKit(String kitId) {
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String playerId : players.getKeys(false)) {
            data.set("players." + playerId + "." + kitId, null);
        }
        saveAsync();
    }

    /**
     * Importa resgates antigos vindos do PlayerKits. O valor guardado é o
     * instante do resgate em millis, igual ao formato usado aqui.
     *
     * @return quantidade de registos gravados
     */
    public int importClaims(Map<String, Map<String, Long>> claims, boolean overwrite) {
        int imported = 0;
        for (Map.Entry<String, Map<String, Long>> playerEntry : claims.entrySet()) {
            for (Map.Entry<String, Long> kitEntry : playerEntry.getValue().entrySet()) {
                String path = "players." + playerEntry.getKey() + "." + kitEntry.getKey();
                long current = data.getLong(path, 0L);
                if (!overwrite && current > 0L) {
                    continue;
                }
                data.set(path, kitEntry.getValue());
                imported++;
            }
        }
        if (imported > 0) {
            saveAsync();
        }
        return imported;
    }

    public void saveAsync() {
        long snapshotVersion;
        String snapshot;
        synchronized (LOCK) {
            snapshot = data.saveToString();
            snapshotVersion = ++version;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(snapshot, snapshotVersion));
    }

    public void saveNow() {
        long snapshotVersion;
        String snapshot;
        synchronized (LOCK) {
            snapshot = data.saveToString();
            snapshotVersion = ++version;
        }
        write(snapshot, snapshotVersion);
    }

    private void write(String content, long snapshotVersion) {
        synchronized (LOCK) {
            if (snapshotVersion < writtenVersion) {
                return;
            }
            try {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
                writtenVersion = snapshotVersion;
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Falha ao salvar data.yml", exception);
            }
        }
    }
}
