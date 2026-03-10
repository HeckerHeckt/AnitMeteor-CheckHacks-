package me.heckers.checkHacks.managers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.heckers.checkHacks.CheckHacksPlugin;
import me.heckers.checkHacks.CheckPlayerData;
import me.heckers.checkHacks.DetectionMode;
import me.heckers.checkHacks.HackDefinition;
import me.heckers.checkHacks.HackResult;
import me.heckers.checkHacks.utils.MessageUtil;
import me.heckers.checkHacks.utils.WebhookUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

public class CheckManager {
    private static final String VANILLA_CTRL_KEY = "key.forward";
    private static final String VANILLA_CTRL_FALLBACK = "\u27e6VANILLA_CTRL\u27e7";
    private static final int LINES_PER_SIGN = 3;

    private final CheckHacksPlugin plugin;
    private final Map<UUID, CheckPlayerData> activeChecks = new ConcurrentHashMap<>();

    public CheckManager(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isChecking(UUID uuid) {
        return activeChecks.containsKey(uuid);
    }

    public void startCheck(Player target, Player initiator, List<HackDefinition> hacks, boolean autoCheck, String reason) {
        UUID uuid = target.getUniqueId();
        if (activeChecks.containsKey(uuid)) {
            if (initiator != null)
                initiator.sendMessage(MessageUtil.parse(plugin, "already-checking", Map.of("player", target.getName())));
            return;
        }

        List<List<HackDefinition>> batches = buildBatches(hacks);
        if (batches.isEmpty()) return;

        CheckPlayerData data = new CheckPlayerData(uuid, initiator != null ? initiator.getUniqueId() : null, batches, autoCheck, reason);
        activeChecks.put(uuid, data);
        if (initiator != null)
            initiator.sendMessage(MessageUtil.parse(plugin, "check-started", Map.of("player", target.getName())));
        processBatch(target, data);
    }

    private List<List<HackDefinition>> buildBatches(List<HackDefinition> hacks) {
        List<List<HackDefinition>> batches = new ArrayList<>();
        for (int i = 0; i < hacks.size(); i += LINES_PER_SIGN)
            batches.add(new ArrayList<>(hacks.subList(i, Math.min(i + LINES_PER_SIGN, hacks.size()))));
        return batches;
    }

    private void processBatch(Player target, CheckPlayerData data) {
        UUID uuid = target.getUniqueId();
        List<HackDefinition> batch = data.getCurrentBatchHacks();

        Location signLoc = findAirBlock(target);
        if (signLoc == null) {
            plugin.getLogger().warning("[CheckHacks] No sign location near " + target.getName());
            finishCheck(uuid);
            return;
        }

        Block block = signLoc.getBlock();
        BlockState originalState = block.getState();

        Location belowLoc = signLoc.clone().subtract(0, 1, 0);
        Block belowBlock = belowLoc.getBlock();
        boolean placedBarrier = belowBlock.getType().isAir();
        if (placedBarrier) belowBlock.setType(Material.BARRIER, false);

        block.setType(Material.OAK_SIGN, false);
        BlockState freshState = block.getState();
        if (!(freshState instanceof Sign sign)) {
            originalState.update(true, false);
            if (placedBarrier) belowBlock.setType(Material.AIR, false);
            plugin.getLogger().warning("[CheckHacks] Block not Sign for " + target.getName());
            finishCheck(uuid);
            return;
        }

        SignSide front = sign.getSide(Side.FRONT);
        for (int i = 0; i < 3; i++)
            front.line(i, i < batch.size() ? buildComponent(batch.get(i)) : Component.empty());
        front.line(3, Component.translatable(VANILLA_CTRL_KEY, VANILLA_CTRL_FALLBACK));
        sign.update(true, false);

        data.setSignLocation(signLoc);
        data.setOriginalState(originalState);
        data.setBarrierPlaced(placedBarrier);
        data.setBarrierLocation(belowLoc);
        setAllowedEditor(signLoc, uuid);

        Bukkit.getScheduler().runTask((Plugin) plugin, () -> {
            if (!activeChecks.containsKey(uuid)) return;
            sendBlockEntityPacket(target, signLoc);
            Bukkit.getScheduler().runTaskLater((Plugin) plugin, () -> {
                if (!activeChecks.containsKey(uuid)) return;
                sendOpenSignPacket(target, signLoc);
            }, 2L);
            Bukkit.getScheduler().runTaskLater((Plugin) plugin, () -> {
                if (!activeChecks.containsKey(uuid)) return;
                target.sendBlockChange(signLoc, Material.AIR.createBlockData());
            }, 4L);
        });

        BukkitTask timeout = Bukkit.getScheduler().runTaskLater((Plugin) plugin, () -> {
            CheckPlayerData d = activeChecks.get(uuid);
            if (d == null) return;
            plugin.getLogger().info("[CheckHacks] Timeout batch " + d.getCurrentBatch() + " for " + target.getName());
            restoreCurrentSign(d);
            for (HackDefinition h : batch)
                d.getResults().put(h.getId(), HackResult.PROTECTED);
            d.incrementBatch();
            scheduleNextOrFinish(uuid);
        }, plugin.getConfigManager().getTimeoutTicks());

        data.setSignTimeoutTask(timeout);
    }

    private Component buildComponent(HackDefinition hack) {
        return switch (hack.getMode()) {
            case METEOR, TRANSLATE -> Component.translatable(hack.getKey(), hack.getFallback());
            case KEYBIND -> Component.keybind(hack.getKey());
        };
    }

    public void handleBatchResponse(Player target, String[] lines) {
        UUID uuid = target.getUniqueId();
        CheckPlayerData data = activeChecks.get(uuid);
        if (data == null) return;

        BukkitTask timeout = data.getSignTimeoutTask();
        if (timeout != null) timeout.cancel();
        restoreCurrentSign(data);

        List<HackDefinition> batch = data.getCurrentBatchHacks();
        String ctrlResp = lines.length > 3 ? lines[3].strip() : "";
        boolean fullyProtected = ctrlResp.equalsIgnoreCase(VANILLA_CTRL_FALLBACK);

        plugin.getLogger().info("[CheckHacks] Batch " + data.getCurrentBatch() + " from " + target.getName()
                + " | L0='" + (lines.length > 0 ? lines[0] : "") + "'"
                + " L1='" + (lines.length > 1 ? lines[1] : "") + "'"
                + " L2='" + (lines.length > 2 ? lines[2] : "") + "'"
                + " CTRL='" + ctrlResp + "' protected=" + fullyProtected);

        for (int i = 0; i < batch.size(); i++) {
            HackDefinition hack = batch.get(i);
            String resp = i < lines.length ? lines[i].strip() : "";
            HackResult result = fullyProtected ? HackResult.PROTECTED : evaluateResponse(hack, resp);
            data.getResults().put(hack.getId(), result);
            plugin.getLogger().info("[CheckHacks] " + hack.getDisplayName() + " -> " + result + " (resp='" + resp + "')");
        }

        data.incrementBatch();
        scheduleNextOrFinish(uuid);
    }

    private void scheduleNextOrFinish(UUID uuid) {
        CheckPlayerData data = activeChecks.get(uuid);
        if (data == null) return;
        if (data.hasMoreBatches()) {
            Bukkit.getScheduler().runTaskLater((Plugin) plugin, () -> {
                Player t = Bukkit.getPlayer(uuid);
                if (t != null && t.isOnline()) processBatch(t, data);
                else finishCheck(uuid);
            }, plugin.getConfigManager().getBetweenSignTicks());
        } else {
            finishCheck(uuid);
        }
    }

    private HackResult evaluateResponse(HackDefinition hack, String resp) {
        if (resp.isEmpty()) return HackResult.NOT_DETECTED;
        return switch (hack.getMode()) {
            case METEOR    -> resp.equalsIgnoreCase(hack.getKey()) ? HackResult.DETECTED : HackResult.NOT_DETECTED;
            case TRANSLATE -> resp.equalsIgnoreCase(hack.getFallback()) ? HackResult.NOT_DETECTED : HackResult.DETECTED;
            case KEYBIND   -> resp.equalsIgnoreCase(hack.getKey()) ? HackResult.NOT_DETECTED : HackResult.DETECTED;
        };
    }

    private void finishCheck(UUID uuid) {
        CheckPlayerData data = activeChecks.remove(uuid);
        if (data == null) return;

        Player target = Bukkit.getPlayer(uuid);
        String targetName = target != null ? target.getName() : uuid.toString();
        String checkerName = data.getInitiatorUUID() != null
                ? Optional.ofNullable(Bukkit.getPlayer(data.getInitiatorUUID())).map(Player::getName).orElse("Console")
                : (data.isAutoCheck() ? "AutoCheck" : "Console");

        List<HackDefinition> allHacks = data.getBatches().stream().flatMap(Collection::stream).toList();
        boolean anyDetected = false;
        String firstDetectedHack = null;
        StringBuilder resultText = new StringBuilder();

        Component header = MessageUtil.parse(plugin, "check-complete", Map.of("player", targetName));
        MessageUtil.broadcastComponent(header, "checkhacks.results");
        notifyInitiator(data, header);

        for (HackDefinition hack : allHacks) {
            HackResult r = data.getResults().getOrDefault(hack.getId(), HackResult.SKIPPED);
            if (r == HackResult.DETECTED) {
                anyDetected = true;
                if (firstDetectedHack == null) firstDetectedHack = hack.getDisplayName();
            }
            resultText.append(hack.getDisplayName()).append(": ").append(r.name()).append("\n");

            String color = switch (r) {
                case DETECTED     -> "<red>";
                case NOT_DETECTED -> "<green>";
                case PROTECTED    -> "<yellow>";
                case SKIPPED      -> "<gray>";
            };
            Component line = MessageUtil.parseRaw(plugin,
                    plugin.getConfigManager().getPrefix() + "  <white>" + hack.getDisplayName() + ": " + color + r.name(),
                    Map.of());
            MessageUtil.broadcastComponent(line, "checkhacks.results");
            notifyInitiator(data, line);
        }

        ConfigManager cfg = plugin.getConfigManager();

        if (cfg.isDiscordEnabled()) {
            String hacksChecked = allHacks.stream().map(HackDefinition::getDisplayName).reduce((a, b) -> a + ", " + b).orElse("none");
            WebhookUtil.sendResult(cfg.getWebhookUrl(), cfg.getEmbedColor(), cfg.getDiscordMessage(),
                    targetName, checkerName, data.getReason(), hacksChecked, resultText.toString().trim());
        }

        // Built-in ban system
        if (anyDetected && target != null && cfg.isBanEnabled()) {
            final String hackName = firstDetectedHack;
            Bukkit.getScheduler().runTask((Plugin) plugin, () ->
                    plugin.getBanManager().banIfEnabled(target, hackName));
        }
    }

    private void notifyInitiator(CheckPlayerData data, Component msg) {
        if (data.getInitiatorUUID() == null) return;
        Player ini = Bukkit.getPlayer(data.getInitiatorUUID());
        if (ini != null && ini.isOnline() && !ini.hasPermission("checkhacks.results"))
            ini.sendMessage(msg);
    }

    private void restoreCurrentSign(CheckPlayerData data) {
        Location loc = data.getSignLocation();
        if (loc == null) return;
        Bukkit.getScheduler().runTask((Plugin) plugin, () -> {
            try {
                if (data.getOriginalState() != null) data.getOriginalState().update(true, false);
            } catch (Exception e) {
                plugin.getLogger().warning("[CheckHacks] Restore sign: " + e.getMessage());
            }
            if (data.isBarrierPlaced() && data.getBarrierLocation() != null) {
                try {
                    data.getBarrierLocation().getBlock().setType(Material.AIR, false);
                } catch (Exception e) {
                    plugin.getLogger().warning("[CheckHacks] Remove barrier: " + e.getMessage());
                }
            }
        });
        data.setSignLocation(null);
    }

    private void setAllowedEditor(Location loc, UUID playerUUID) {
        try {
            Object world = loc.getWorld().getClass().getMethod("getHandle").invoke(loc.getWorld());
            Class<?> bpClass = Class.forName("net.minecraft.core.BlockPos");
            Object bp = bpClass.getConstructor(int.class, int.class, int.class).newInstance(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            Method gbe = Arrays.stream(world.getClass().getMethods())
                    .filter(m -> m.getName().equals("getBlockEntity") && m.getParameterCount() == 1)
                    .findFirst().orElse(null);
            if (gbe == null) return;
            Object be = gbe.invoke(world, bp);
            if (be == null) return;
            for (Method m : be.getClass().getMethods()) {
                if (m.getName().equals("setAllowedPlayerEditor") && m.getParameterCount() == 1) {
                    m.invoke(be, playerUUID);
                    return;
                }
            }
            for (Field f : getAllFields(be.getClass())) {
                if (f.getType().equals(UUID.class)) {
                    f.setAccessible(true);
                    f.set(be, playerUUID);
                    return;
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[CheckHacks] setAllowedEditor: " + e.getMessage());
        }
    }

    private void sendBlockEntityPacket(Player player, Location loc) {
        try {
            Object world = loc.getWorld().getClass().getMethod("getHandle").invoke(loc.getWorld());
            Class<?> bpClass = Class.forName("net.minecraft.core.BlockPos");
            Object bp = bpClass.getConstructor(int.class, int.class, int.class).newInstance(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            Method gbe = Arrays.stream(world.getClass().getMethods())
                    .filter(m -> m.getName().equals("getBlockEntity") && m.getParameterCount() == 1)
                    .findFirst().orElse(null);
            if (gbe == null) return;
            Object be = gbe.invoke(world, bp);
            if (be == null) return;
            Class<?> pktClass = Class.forName("net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket");
            Method create = Arrays.stream(pktClass.getMethods())
                    .filter(m -> m.getName().equals("create") && m.getParameterCount() == 1)
                    .findFirst().orElse(null);
            if (create == null) return;
            sendPacket(player, create.invoke(null, be));
        } catch (Exception e) {
            plugin.getLogger().warning("[CheckHacks] sendBlockEntityPacket: " + e.getMessage());
        }
    }

    private void sendOpenSignPacket(Player player, Location loc) {
        try {
            Class<?> bpClass = Class.forName("net.minecraft.core.BlockPos");
            Class<?> pktClass = Class.forName("net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket");
            Object bp = bpClass.getConstructor(int.class, int.class, int.class).newInstance(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            Object packet = pktClass.getConstructor(bpClass, boolean.class).newInstance(bp, true);
            sendPacket(player, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("[CheckHacks] sendOpenSignPacket: " + e.getMessage());
        }
    }

    private void sendPacket(Player player, Object packet) throws Exception {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object conn = null;
        for (String name : new String[]{"connection", "networkManager", "playerConnection"}) {
            try {
                Field f;
                try { f = handle.getClass().getField(name); }
                catch (NoSuchFieldException ex) { f = handle.getClass().getDeclaredField(name); f.setAccessible(true); }
                Object v = f.get(handle);
                if (v != null) { conn = v; break; }
            } catch (Exception ignored) {}
        }
        if (conn == null) throw new IllegalStateException("connection not found");

        Method send = null;
        for (Method m : conn.getClass().getMethods()) {
            if (m.getName().equals("send") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(packet.getClass())) {
                send = m; break;
            }
        }
        if (send == null) {
            for (Method m : conn.getClass().getMethods()) {
                if (m.getName().equals("send") && m.getParameterCount() == 1) { send = m; break; }
            }
        }
        if (send == null) throw new IllegalStateException("send() not found");
        send.invoke(conn, packet);
    }

    private List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        while (clazz != null && clazz != Object.class) {
            fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
            clazz = clazz.getSuperclass();
        }
        return fields;
    }

    private Location findAirBlock(Player player) {
        Location base = player.getLocation().clone();
        for (int dy = 1; dy <= 5; dy++) {
            Location loc = base.clone().add(0, dy, 0);
            if (loc.getBlock().getType().isAir()) return loc;
        }
        int[][] offsets = {{1,1,0},{-1,1,0},{0,1,1},{0,1,-1},{1,0,0},{-1,0,0},{0,0,1},{0,0,-1},{2,1,0},{-2,1,0},{0,1,2},{0,1,-2}};
        for (int[] off : offsets) {
            Location loc = base.clone().add(off[0], off[1], off[2]);
            if (loc.getBlock().getType().isAir()) return loc;
        }
        return null;
    }

    public void cleanup() {
        for (CheckPlayerData d : activeChecks.values()) {
            if (d.getSignTimeoutTask() != null) d.getSignTimeoutTask().cancel();
            restoreCurrentSign(d);
        }
        activeChecks.clear();
    }
}
