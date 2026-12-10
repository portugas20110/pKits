package pkits;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import pkits.commands.KitCommand;
import pkits.commands.KitsCommand;
import pkits.listeners.ChatInputListener;
import pkits.listeners.MenuListener;
import pkits.managers.CooldownManager;
import pkits.managers.InputManager;
import pkits.managers.KitManager;
import pkits.managers.MessageManager;
import pkits.managers.PlayerKitsImporter;
import pkits.utils.TimeFormat;

import java.util.List;
import java.util.Map;

public final class PKitsPlugin extends JavaPlugin {

    private MessageManager messageManager;
    private CooldownManager cooldownManager;
    private KitManager kitManager;
    private InputManager inputManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ensureMigrationConfig();
        messageManager = new MessageManager(this);
        cooldownManager = new CooldownManager(this);
        kitManager = new KitManager(this);
        inputManager = new InputManager(this);

        KitCommand kitCommand = new KitCommand(this);
        getCommand("kits").setExecutor(new KitsCommand(this));
        getCommand("kit").setExecutor(kitCommand);
        getCommand("kit").setTabCompleter(kitCommand);

        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new ChatInputListener(this), this);

        scheduleStartupImport();
    }

    /** Garante que servidores com config antiga também tenham as opções de migração. */
    private void ensureMigrationConfig() {
        boolean changed = false;
        if (!getConfig().contains("migration.import-on-start")) {
            getConfig().set("migration.import-on-start", true);
            changed = true;
        }
        if (!getConfig().contains("migration.sources")) {
            getConfig().set("migration.sources", List.of("PlayerKits", "PlayerKits2"));
            changed = true;
        }
        if (!getConfig().contains("migration.kit-map")) {
            getConfig().createSection("migration.kit-map");
            changed = true;
        }
        if (changed) {
            saveConfig();
        }
    }

    /** Importa os cooldowns antigos uma vez, sem sobrescrever resgates feitos no pKits. */
    private void scheduleStartupImport() {
        if (!getConfig().getBoolean("migration.import-on-start", true)) {
            return;
        }
        importPlayerKits(null);
    }

    /** Importação manual (/kit importar) ou automática no startup. */
    public void importPlayerKits(CommandSender sender) {
        if (sender != null) {
            messages().send(sender, "import.started");
        }
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            PlayerKitsImporter importer = new PlayerKitsImporter(this);
            PlayerKitsImporter.Result result = importer.collect();
            getServer().getScheduler().runTask(this, () -> {
                if (!result.found) {
                    if (sender != null) {
                        messages().send(sender, "import.no-data");
                    }
                    return;
                }
                Map<String, Map<String, Long>> claims = importer.convert(result);
                result.imported = cooldownManager.importClaims(claims, false);
                result.skipped = Math.max(0, result.candidates - result.imported);
                getLogger().info("pKits: cooldowns importados do PlayerKits: " + result.imported
                        + " aplicados, " + result.skipped + " ignorados.");
                for (String warning : result.warnings) {
                    getLogger().warning("pKits: " + warning);
                }
                if (sender != null) {
                    messages().send(sender, "import.done", Map.of(
                            "%imported%", String.valueOf(result.imported),
                            "%skipped%", String.valueOf(result.skipped)));
                }
            });
        });
    }

    @Override
    public void onDisable() {
        if (kitManager != null) {
            kitManager.save();
        }
        if (cooldownManager != null) {
            cooldownManager.saveNow();
        }
    }

    public void reloadAll() {
        reloadConfig();
        messageManager.reload();
        kitManager.load();
    }

    public String formatTime(long seconds) {
        return TimeFormat.format(
                seconds,
                getConfig().getString("time-format.days", "d"),
                getConfig().getString("time-format.hours", "h"),
                getConfig().getString("time-format.minutes", "m"),
                getConfig().getString("time-format.seconds", "s"));
    }

    public MessageManager messages() {
        return messageManager;
    }

    public CooldownManager cooldowns() {
        return cooldownManager;
    }

    public KitManager kitManager() {
        return kitManager;
    }

    public InputManager inputManager() {
        return inputManager;
    }
}
