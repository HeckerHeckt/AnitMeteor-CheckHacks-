package me.heckers.checkHacks.managers;

import me.heckers.checkHacks.CheckHacksPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BanManager {
    private static final Pattern DURATION_PATTERN = Pattern.compile("(\\d+)([dhm])");
    private final CheckHacksPlugin plugin;

    public BanManager(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Bans a player automatically when a hack is detected (respects config enabled flag).
     */
    public void banIfEnabled(Player player, String hackName) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!cfg.isBanEnabled()) return;
        banPlayer(player, hackName, cfg.getBanDuration(), cfg.getBanReason());
    }

    /**
     * Bans a player with an explicit duration and reason (used by /checkhacks ban).
     * Bypasses the config enabled flag.
     */
    public void banPlayer(Player player, String hackName, String duration, String reasonTemplate) {
        String rawReason = reasonTemplate
                .replace("{player}", player.getName())
                .replace("{hack}", hackName);

        // Strip MiniMessage tags — ban reason is plain text
        String plainReason = MiniMessage.miniMessage().stripTags(rawReason);

        if (duration.equalsIgnoreCase("permanent")) {
            banPermanently(player, plainReason);
        } else {
            Duration parsed = parseDuration(duration);
            if (parsed == null) {
                plugin.getLogger().warning("[CheckHacks] Invalid ban duration '" + duration + "' — banning permanently.");
                banPermanently(player, plainReason);
            } else {
                banTemporarily(player, plainReason, parsed);
            }
        }
    }

    private void banPermanently(Player player, String reason) {
        Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(), reason, (Date) null, "CheckHacks");
        kickAsync(player, reason);
        plugin.getLogger().info("[CheckHacks] Permanently banned " + player.getName() + " — " + reason);
    }

    private void banTemporarily(Player player, String reason, Duration duration) {
        Date expiry = Date.from(Instant.now().plus(duration));
        Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(), reason, expiry, "CheckHacks");
        // Show human-readable remaining time instead of a raw timestamp
        String kickMsg = reason + "\nBan duration: " + formatDuration(duration);
        kickAsync(player, kickMsg);
        plugin.getLogger().info("[CheckHacks] Temp-banned " + player.getName()
                + " for " + formatDuration(duration) + " — " + reason);
    }

    private void kickAsync(Player player, String reason) {
        Bukkit.getScheduler().runTask((Plugin) plugin, () -> {
            if (player.isOnline()) player.kickPlayer(reason);
        });
    }

    /**
     * Parses duration strings like "7d", "24h", "30m", "1d12h".
     * Returns null if the format is invalid.
     */
    public Duration parseDuration(String input) {
        Matcher m = DURATION_PATTERN.matcher(input.toLowerCase().trim());
        Duration total = Duration.ZERO;
        boolean found = false;
        while (m.find()) {
            found = true;
            long value = Long.parseLong(m.group(1));
            total = total.plus(switch (m.group(2)) {
                case "d" -> Duration.ofDays(value);
                case "h" -> Duration.ofHours(value);
                case "m" -> Duration.ofMinutes(value);
                default  -> Duration.ZERO;
            });
        }
        return found ? total : null;
    }

    /**
     * Formats a Duration as a human-readable string like "7d", "3h 30m", "45m".
     */
    public String formatDuration(Duration d) {
        long days    = d.toDays();
        long hours   = d.toHoursPart();
        long minutes = d.toMinutesPart();
        StringBuilder sb = new StringBuilder();
        if (days > 0)    sb.append(days).append("d ");
        if (hours > 0)   sb.append(hours).append("h ");
        if (minutes > 0) sb.append(minutes).append("m ");
        String result = sb.toString().trim();
        return result.isEmpty() ? "0m" : result;
    }
}
