package pkits.managers;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import pkits.PKitsPlugin;
import pkits.models.Kit;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Lê os cooldowns salvos pelo PlayerKits/PlayerKits2 e converte para o formato
 * do pKits (instante do resgate em millis). Não depende dos plugins estarem
 * instalados: basta a pasta de dados deles em plugins/.
 */
public final class PlayerKitsImporter {

    public static final class Result {
        /** uuid -> nome do kit de origem -> timestamp lido do PlayerKits */
        public final Map<String, Map<String, Long>> raw = new HashMap<>();
        /** nome do kit de origem -> duração do cooldown lá em segundos; -1 = formato v1 */
        public final Map<String, Long> sourceCooldowns = new HashMap<>();
        /** nome do kit de origem -> permissão configurada no PlayerKits */
        public final Map<String, String> sourcePermissions = new HashMap<>();
        public final List<String> warnings = new ArrayList<>();
        public int candidates;
        public int imported;
        public int skipped;
        public boolean found;
    }

    private final PKitsPlugin plugin;
    private final File pluginsFolder;

    public PlayerKitsImporter(PKitsPlugin plugin) {
        this.plugin = plugin;
        File dataFolder = plugin.getDataFolder();
        this.pluginsFolder = dataFolder.getParentFile() != null ? dataFolder.getParentFile() : dataFolder;
    }

    /** Executado fora da thread principal: apenas lê ficheiros, não toca nos managers. */
    public Result collect() {
        Result result = new Result();

        List<String> configured = plugin.getConfig().getStringList("migration.sources");
        if (configured.isEmpty()) {
            configured = List.of("PlayerKits", "PlayerKits2");
        }

        for (String source : configured) {
            File folder = resolveFolder(source);
            if (folder == null) {
                continue;
            }
            result.found = true;

            File playersYml = new File(folder, "players.yml");
            if (playersYml.isFile()) {
                readV1Permissions(new File(folder, "kits.yml"), result);
                importV1(playersYml, result);
            }

            File playersDir = new File(folder, "players");
            if (playersDir.isDirectory()) {
                importV2(folder, playersDir, result);
            }

            if (!playersYml.isFile() && !playersDir.isDirectory()) {
                warn(result, "Pasta " + folder.getName() + " encontrada, mas sem players.yml nem pasta players/.");
            }
        }
        return result;
    }

    /**
     * Converte os dados lidos para o formato do CooldownManager.
     * Deve ser chamado na thread principal porque consulta os kits carregados.
     */
    public Map<String, Map<String, Long>> convert(Result result) {
        Map<String, Map<String, Long>> claims = new HashMap<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, Map<String, Long>> playerEntry : result.raw.entrySet()) {
            for (Map.Entry<String, Long> kitEntry : playerEntry.getValue().entrySet()) {
                String sourceKit = kitEntry.getKey();
                String targetId = resolveKitId(sourceKit, result);
                if (targetId == null) {
                    warn(result, "Kit '" + sourceKit + "' ignorado (id inválido no mapeamento).");
                    continue;
                }

                // O kit ainda pode não existir no pKits: o registro fica salvo e é
                // usado automaticamente quando ele for criado com o mesmo id.
                Kit target = plugin.kitManager().getKit(targetId);
                long stored = kitEntry.getValue();
                long sourceCooldown = result.sourceCooldowns.getOrDefault(sourceKit, -1L);
                long configCooldown = target != null ? target.getCooldown() : 0L;
                long lastClaim;

                if (configCooldown < 0L) {
                    // Kit de uso único no pKits: qualquer resgate passado já basta.
                    lastClaim = Math.min(stored, now);
                } else if (sourceCooldown >= 0L) {
                    // PlayerKits 2 guarda o FIM do cooldown; o pKits guarda o INÍCIO.
                    long duration = sourceCooldown > 0L ? sourceCooldown : configCooldown;
                    // Sem duração conhecida, mantém o valor original: melhor bloquear
                    // um pouco tempo demais do que liberar o kit antes da hora.
                    lastClaim = duration > 0L ? stored - duration * 1000L : stored;
                } else {
                    // PlayerKits v1 já guarda o instante do resgate.
                    lastClaim = stored;
                }

                if (lastClaim <= 0L || lastClaim > now) {
                    warn(result, "Cooldown de " + sourceKit + " para " + playerEntry.getKey()
                            + " ignorado (data fora do intervalo).");
                    continue;
                }

                claims.computeIfAbsent(playerEntry.getKey(), key -> new HashMap<>())
                        .merge(targetId, lastClaim, Math::max);
            }
        }
        return claims;
    }

    private File resolveFolder(String configuredName) {
        if (configuredName == null || configuredName.isBlank()) {
            return null;
        }
        File direct = new File(pluginsFolder, configuredName.trim());
        if (direct.isDirectory()) {
            return direct;
        }
        File[] children = pluginsFolder.listFiles(File::isDirectory);
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(configuredName.trim())) {
                return child;
            }
        }
        return null;
    }

    /** PlayerKits v1: permissões em kits.yml -> Kits.<kit>.permission. */
    private void readV1Permissions(File kitsYml, Result result) {
        if (kitsYml == null || !kitsYml.isFile()) {
            return;
        }
        YamlConfiguration yaml = read(kitsYml);
        if (yaml == null) {
            return;
        }
        ConfigurationSection kits = yaml.getConfigurationSection("Kits");
        if (kits == null) {
            return;
        }
        for (String name : kits.getKeys(false)) {
            String permission = kits.getString(name + ".permission", "playerkits.kit." + name);
            result.sourcePermissions.putIfAbsent(name, permission);
        }
    }

    /** PlayerKits v1: players.yml -> Players.<uuid>.<kit>.cooldown = instante do resgate. */
    private void importV1(File file, Result result) {
        YamlConfiguration yaml = read(file);
        if (yaml == null) {
            return;
        }
        ConfigurationSection players = yaml.getConfigurationSection("Players");
        if (players == null) {
            warn(result, file.getName() + " sem a secção 'Players'.");
            return;
        }

        for (String uuidText : players.getKeys(false)) {
            UUID uuid = parseUuid(uuidText);
            if (uuid == null) {
                continue;
            }
            ConfigurationSection playerSection = players.getConfigurationSection(uuidText);
            if (playerSection == null) {
                continue;
            }
            for (String kitName : playerSection.getKeys(false)) {
                if (kitName.equalsIgnoreCase("name")) {
                    continue;
                }
                result.sourcePermissions.putIfAbsent(kitName, "playerkits.kit." + kitName);
                addRaw(result, uuid, kitName,
                        playerSection.getLong(kitName + ".cooldown", 0L), -1L);
            }
        }
    }

    /** PlayerKits 2: players/<uuid>.yml -> kits.<kit>.cooldown = fim do cooldown. */
    private void importV2(File sourceFolder, File playersDir, Result result) {
        File[] files = playersDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            return;
        }

        for (File file : files) {
            String name = file.getName();
            UUID uuid = parseUuid(name.substring(0, name.length() - 4));
            if (uuid == null) {
                continue;
            }
            YamlConfiguration yaml = read(file);
            if (yaml == null) {
                continue;
            }
            ConfigurationSection kits = yaml.getConfigurationSection("kits");
            if (kits == null) {
                continue;
            }
            for (String kitName : kits.getKeys(false)) {
                File kitConfig = findKitConfig(sourceFolder, kitName);
                String permission = null;
                if (kitConfig != null) {
                    YamlConfiguration kitYaml = read(kitConfig);
                    if (kitYaml != null) {
                        permission = kitYaml.getString("custom_permission", "");
                    }
                }
                if (permission == null || permission.isBlank()) {
                    permission = "playerkits.kit." + kitName;
                }
                result.sourcePermissions.putIfAbsent(kitName, permission);

                long sourceCooldown = 0L;
                if (kitConfig != null) {
                    YamlConfiguration kitYaml = read(kitConfig);
                    if (kitYaml != null) {
                        sourceCooldown = kitYaml.getLong("cooldown", 0L);
                    }
                }
                addRaw(result, uuid, kitName,
                        kits.getLong(kitName + ".cooldown", 0L), sourceCooldown);
            }
        }
    }

    private void addRaw(Result result, UUID uuid, String sourceKit, long stored, long sourceCooldownSeconds) {
        if (stored <= 0L) {
            return;
        }
        result.sourceCooldowns.merge(sourceKit, sourceCooldownSeconds,
                (oldValue, newValue) -> oldValue == -1L || newValue == -1L ? -1L : Math.max(oldValue, newValue));
        Map<String, Long> perPlayer = result.raw.computeIfAbsent(uuid.toString(), key -> new HashMap<>());
        if (!perPlayer.containsKey(sourceKit)) {
            result.candidates++;
        }
        perPlayer.merge(sourceKit, stored, Math::max);
    }

    /**
     * Descobre qual kit do pKits corresponde ao kit de origem.
     * Ordem: kit-map -> permissão igual -> nome/id igual.
     */
    private String resolveKitId(String sourceKit, Result result) {
        ConfigurationSection map = plugin.getConfig().getConfigurationSection("migration.kit-map");
        if (map != null) {
            for (String key : map.getKeys(false)) {
                if (key.equalsIgnoreCase(sourceKit)) {
                    String mapped = KitManager.sanitize(map.getString(key));
                    if (mapped.isEmpty()) {
                        plugin.getLogger().warning("migration.kit-map: '" + key + "' com id vazio.");
                        return null;
                    }
                    return mapped;
                }
            }
        }

        String sourcePermission = result.sourcePermissions.get(sourceKit);
        if (sourcePermission != null && !sourcePermission.isBlank()) {
            String normalized = normalizePermission(sourcePermission);
            if (!normalized.isEmpty()) {
                for (Kit kit : plugin.kitManager().getKits()) {
                    if (normalized.equals(normalizePermission(kit.getPermission()))) {
                        return kit.getId();
                    }
                }
            }
        }

        String sanitized = KitManager.sanitize(sourceKit);
        return sanitized.isEmpty() ? null : sanitized;
    }

    /** Remove prefixos conhecidos para comparar permissões de plugins diferentes. */
    private String normalizePermission(String permission) {
        if (permission == null) {
            return "";
        }
        String value = permission.toLowerCase(Locale.ROOT).trim();
        for (String prefix : List.of("playerkits.kit.", "pkits.kit.", "playerkits.", "pkits.")) {
            if (value.startsWith(prefix)) {
                return value.substring(prefix.length());
            }
        }
        return value;
    }

    private File findKitConfig(File sourceFolder, String kitName) {
        File kitsDir = new File(sourceFolder, "kits");
        for (String candidate : List.of(kitName + ".yml", KitManager.sanitize(kitName) + ".yml")) {
            File file = new File(kitsDir, candidate);
            if (file.isFile()) {
                return file;
            }
        }
        return null;
    }

    private YamlConfiguration read(File file) {
        try {
            return YamlConfiguration.loadConfiguration(file);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING, "Não foi possível ler "
                    + file.getName() + ": " + exception.getMessage());
            return null;
        }
    }

    private UUID parseUuid(String text) {
        try {
            return UUID.fromString(text.trim());
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return null;
        }
    }

    private void warn(Result result, String message) {
        if (result.warnings.size() < 20) {
            result.warnings.add(message);
        }
    }
}
