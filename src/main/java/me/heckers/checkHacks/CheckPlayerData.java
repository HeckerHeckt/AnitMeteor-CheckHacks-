package me.heckers.checkHacks;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.scheduler.BukkitTask;

public class CheckPlayerData {
    private final UUID targetUUID;
    private final UUID initiatorUUID;
    private final List<List<HackDefinition>> batches;
    private int currentBatch;
    private final Map<String, HackResult> results;
    private final boolean autoCheck;
    private final String reason;
    private final long startTime;
    private Location signLocation;
    private BlockState originalState;
    private boolean barrierPlaced;
    private Location barrierLocation;
    private BukkitTask signTimeoutTask;

    public CheckPlayerData(UUID targetUUID, UUID initiatorUUID, List<List<HackDefinition>> batches, boolean autoCheck, String reason) {
        this.targetUUID = targetUUID;
        this.initiatorUUID = initiatorUUID;
        this.batches = batches;
        this.currentBatch = 0;
        this.results = new LinkedHashMap<>();
        this.autoCheck = autoCheck;
        this.reason = reason;
        this.startTime = System.currentTimeMillis();
    }

    public UUID getTargetUUID() { return targetUUID; }
    public UUID getInitiatorUUID() { return initiatorUUID; }
    public List<List<HackDefinition>> getBatches() { return batches; }
    public int getCurrentBatch() { return currentBatch; }
    public void incrementBatch() { ++currentBatch; }
    public Map<String, HackResult> getResults() { return results; }
    public boolean isAutoCheck() { return autoCheck; }
    public String getReason() { return reason; }
    public long getStartTime() { return startTime; }
    public boolean hasMoreBatches() { return currentBatch < batches.size(); }
    public List<HackDefinition> getCurrentBatchHacks() { return batches.get(currentBatch); }
    public Location getSignLocation() { return signLocation; }
    public void setSignLocation(Location l) { signLocation = l; }
    public BlockState getOriginalState() { return originalState; }
    public void setOriginalState(BlockState s) { originalState = s; }
    public boolean isBarrierPlaced() { return barrierPlaced; }
    public void setBarrierPlaced(boolean b) { barrierPlaced = b; }
    public Location getBarrierLocation() { return barrierLocation; }
    public void setBarrierLocation(Location l) { barrierLocation = l; }
    public BukkitTask getSignTimeoutTask() { return signTimeoutTask; }
    public void setSignTimeoutTask(BukkitTask t) { signTimeoutTask = t; }
}
