package dev.litematica.autobuilder.builder;

import dev.litematica.autobuilder.compatibility.RetryManager;
import dev.litematica.autobuilder.compatibility.ServerCompatibility;
import dev.litematica.autobuilder.config.AutoBuilderConfig;
import dev.litematica.autobuilder.core.ModInfo;
import dev.litematica.autobuilder.gui.AutoBuilderScreen;
import dev.litematica.autobuilder.inventory.InventoryManager;
import dev.litematica.autobuilder.networking.ServerFeedback;
import dev.litematica.autobuilder.placement.BlockStateValidator;
import dev.litematica.autobuilder.placement.PlacementPlan;
import dev.litematica.autobuilder.placement.PlacementPlanner;
import dev.litematica.autobuilder.placement.RotationHandler;
import dev.litematica.autobuilder.schematic.SchematicAccess;
import dev.litematica.autobuilder.schematic.SchematicRegion;
import dev.litematica.autobuilder.schematic.SchematicScanner;
import dev.litematica.autobuilder.utils.ChatUtils;
import dev.litematica.autobuilder.utils.Lang;
import fi.dy.masa.litematica.world.WorldSchematic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;

/**
 * Bộ điều khiển Auto Builder (singleton, chỉ chạy trên luồng client).
 * <p>
 * Mỗi tick chỉ làm một lượng việc nhỏ và có giới hạn:
 * quét (theo ngân sách thời gian) -> xử lý xác nhận từ server -> tối đa một thao tác đặt block.
 * Một lần đặt gồm các pha: chọn block -> đưa item lên tay -> lập kế hoạch + xoay nhìn -> (chờ 1 tick
 * để client gửi gói xoay) -> click bằng {@code MultiPlayerGameMode#useItemOn} -> chờ server xác nhận.
 */
public final class AutoBuilder {
    private static final AutoBuilder INSTANCE = new AutoBuilder();

    public static AutoBuilder get() {
        return INSTANCE;
    }

    private enum Phase {
        IDLE,
        HOLD_WAIT,
        AIM_WAIT
    }

    private record Pending(BuildEntry entry, BlockState before, long deadline) {
    }

    private record Recheck(BuildEntry entry, long at) {
    }

    private final BuildQueue queue = new BuildQueue();
    private final ProgressTracker progress = new ProgressTracker();
    private final InventoryManager inventory = new InventoryManager();
    private final PlacementPlanner planner = new PlacementPlanner();
    private final ServerCompatibility compat = new ServerCompatibility();
    private final RetryManager retry = new RetryManager();
    private final BuildQueue.SelectionStats stats = new BuildQueue.SelectionStats();
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private final ArrayDeque<Recheck> rechecks = new ArrayDeque<>();

    private BuildState state = BuildState.IDLE;
    private PlacementStatus placementStatus = PlacementStatus.IDLE;
    private String errorMessage = "";

    private SchematicRegion region;
    private SchematicScanner scanner;
    private AutoBuilderConfig.BuildOrder orderApplied;
    private int passStamp;
    private int passUnbuildable;
    private boolean initialPass;
    private long nextRescanTick;
    private long tick;

    private Phase phase = Phase.IDLE;
    private BuildEntry current;
    private PlacementPlan plan;
    private long phaseTick;
    private int replanCount;
    private int holdFailures;
    private long nextPlaceTick;
    private long lastMissingItemTick = Long.MIN_VALUE / 2;
    private boolean hasSavedView;
    private float savedYaw;
    private float savedPitch;

    private List<InventoryManager.MissingBlock> missingCache = List.of();
    private long missingCacheTick = Long.MIN_VALUE / 2;

    private AutoBuilder() {
    }

    // ------------------------------------------------------------------ điều khiển

    public boolean start(Minecraft mc) {
        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        if (!cfg.enabled) {
            ChatUtils.actionBar(Lang.t("msg.disabled"));
            return false;
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            return false;
        }
        Optional<SchematicRegion> found = SchematicAccess.findActiveRegion();
        if (found.isEmpty() || SchematicAccess.world() == null) {
            ChatUtils.actionBar(Lang.t("msg.no_schematic"));
            return false;
        }
        resetFor(found.get(), cfg);
        state = BuildState.RUNNING;
        placementStatus = PlacementStatus.SCANNING;
        ChatUtils.actionBar(Lang.t("msg.started", region.name()));
        return true;
    }

    public void pause() {
        if (state == BuildState.RUNNING) {
            state = BuildState.PAUSED;
            resetPhase();
            ChatUtils.actionBar(Lang.t("msg.paused"));
        }
    }

    public void resume() {
        if (state == BuildState.PAUSED) {
            if (!AutoBuilderConfig.get().enabled) {
                ChatUtils.actionBar(Lang.t("msg.disabled"));
                return;
            }
            compat.consumePauseRequest();
            state = BuildState.RUNNING;
            placementStatus = PlacementStatus.WORKING;
            ChatUtils.actionBar(Lang.t("msg.resumed"));
        }
    }

    public void stop() {
        if (state == BuildState.IDLE) {
            return;
        }
        state = BuildState.IDLE;
        placementStatus = PlacementStatus.IDLE;
        resetPhase();
        pending.clear();
        rechecks.clear();
        queue.clear();
        scanner = null;
        ChatUtils.actionBar(Lang.t("msg.stopped"));
    }

    public void stopForDisconnect() {
        state = BuildState.IDLE;
        placementStatus = PlacementStatus.IDLE;
        resetPhase();
        pending.clear();
        rechecks.clear();
        queue.clear();
        scanner = null;
        region = null;
        progress.reset();
    }

    public void forceRescan() {
        if (scanner != null && (state == BuildState.RUNNING || state == BuildState.PAUSED)) {
            nextRescanTick = tick;
        }
    }

    // ------------------------------------------------------------------ vòng lặp

    public void onClientTick(Minecraft mc) {
        tick++;
        compat.tick(tick);
        if (state != BuildState.RUNNING) {
            return;
        }

        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        if (!cfg.enabled) {
            pause();
            return;
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            stopForDisconnect();
            return;
        }

        try {
            tickInternal(mc, cfg);
        } catch (RuntimeException | LinkageError e) {
            ModInfo.LOGGER.error("Auto Builder gặp lỗi và đã dừng", e);
            errorMessage = e.toString();
            state = BuildState.ERROR;
            placementStatus = PlacementStatus.IDLE;
            resetPhase();
            ChatUtils.actionBar(Lang.t("msg.error", e.getClass().getSimpleName()));
        }
    }

    private void tickInternal(Minecraft mc, AutoBuilderConfig cfg) {
        if (orderApplied != cfg.buildOrder) {
            rebuildQueue(cfg);
        }
        if (compat.consumePauseRequest()) {
            state = BuildState.PAUSED;
            placementStatus = PlacementStatus.PAUSED_BY_SERVER;
            resetPhase();
            ChatUtils.actionBar(Lang.t("msg.paused_by_server", compat.lastServerMessage()));
            return;
        }

        runScanner(mc, cfg);
        if (state != BuildState.RUNNING) {
            return;
        }
        processPending(mc);
        processRechecks(mc);
        refreshMissing(mc);

        // Hàng đợi đã trống: quét xác minh ngay thay vì chờ chu kỳ quét lại.
        if (!initialPass && scanner != null && scanner.isFinished() && queue.size() == 0
                && pending.isEmpty() && rechecks.isEmpty() && phase == Phase.IDLE
                && nextRescanTick > tick) {
            nextRescanTick = tick;
        }

        if (!compat.canBuild(mc)) {
            placementStatus = PlacementStatus.CANNOT_BUILD;
            resetPhase();
            return;
        }
        if (mc.screen != null && !(mc.screen instanceof AutoBuilderScreen)) {
            placementStatus = PlacementStatus.GUI_OPEN;
            return;
        }
        runPlacement(mc, cfg);
    }

    // ------------------------------------------------------------------ quét

    private void resetFor(SchematicRegion newRegion, AutoBuilderConfig cfg) {
        region = newRegion;
        orderApplied = cfg.buildOrder;
        queue.configure(strategyFor(cfg.buildOrder), newRegion);
        progress.reset();
        compat.reset();
        pending.clear();
        rechecks.clear();
        resetPhase();
        scanner = new SchematicScanner(newRegion);
        passStamp = 1;
        passUnbuildable = 0;
        initialPass = true;
        nextRescanTick = 0;
        errorMessage = "";
        missingCache = List.of();
    }

    private void rebuildQueue(AutoBuilderConfig cfg) {
        orderApplied = cfg.buildOrder;
        resetPhase();
        pending.clear();
        queue.configure(strategyFor(cfg.buildOrder), region);
        passStamp++;
        passUnbuildable = 0;
        initialPass = true;
        if (scanner != null) {
            scanner.restart();
        }
    }

    private static BuildStrategy strategyFor(AutoBuilderConfig.BuildOrder order) {
        return switch (order) {
            case SEQUENTIAL -> new SequentialBuilder();
            case NEAREST_FIRST -> new LayerBuilder(false);
            default -> new LayerBuilder(true);
        };
    }

    private void runScanner(Minecraft mc, AutoBuilderConfig cfg) {
        if (scanner == null) {
            return;
        }
        WorldSchematic schematicWorld = SchematicAccess.world();
        if (schematicWorld == null) {
            return;
        }

        if (scanner.isFinished()) {
            if (tick < nextRescanTick) {
                return;
            }
            beginPass(cfg);
            if (state != BuildState.RUNNING) {
                return;
            }
        }

        scanner.scan(cfg.scanBudgetMicros * 1000L, mc.level, schematicWorld,
                hit -> onMissing(hit, cfg));
        if (initialPass) {
            progress.setPartial(scanner.total(), scanner.satisfied());
        }
        if (scanner.isFinished()) {
            endPass(cfg);
        }
    }

    private void beginPass(AutoBuilderConfig cfg) {
        Optional<SchematicRegion> now = SchematicAccess.findActiveRegion();
        if (now.isEmpty()) {
            stopForDisconnect();
            state = BuildState.ERROR;
            errorMessage = Lang.s("msg.schematic_gone");
            ChatUtils.actionBar(Lang.t("msg.schematic_gone"));
            return;
        }
        if (!now.get().equals(region)) {
            // Người dùng đã di chuyển/đổi placement: bắt đầu lại với vùng mới.
            resetFor(now.get(), cfg);
            return;
        }
        passStamp++;
        passUnbuildable = 0;
        scanner.restart();
    }

    private void onMissing(SchematicScanner.MissingHit hit, AutoBuilderConfig cfg) {
        long key = hit.pos().asLong();
        BuildEntry existing = queue.get(key);
        if (existing != null) {
            existing.passStamp = passStamp;
            return;
        }
        ItemStack stack = SchematicAccess.requiredItem(hit.want(), hit.pos());
        if (stack.isEmpty()) {
            passUnbuildable++;
            return;
        }
        BuildEntry entry = new BuildEntry(hit.pos(), hit.want(), stack,
                BlockStateValidator.itemCount(hit.want()), queue.orderKeyFor(hit.pos()), passStamp);
        queue.add(entry, tick, cfg.failedRetryCooldownTicks, cfg.maxQueueEntries);
    }

    private void endPass(AutoBuilderConfig cfg) {
        progress.setPassTotals(scanner.total(), scanner.satisfied(),
                scanner.blocked() + passUnbuildable, scanner.dependentWaiting());
        queue.pruneOlderThan(passStamp);
        initialPass = false;
        nextRescanTick = tick + cfg.rescanIntervalTicks;

        if (queue.size() == 0 && pending.isEmpty() && phase == Phase.IDLE) {
            state = BuildState.COMPLETED;
            placementStatus = PlacementStatus.DONE;
            ChatUtils.actionBar(Lang.t("msg.completed", progress.blocked() + queue.failedCount()));
        }
    }

    // ------------------------------------------------------------------ xác nhận từ server

    private void processPending(Minecraft mc) {
        ClientLevel level = mc.level;
        while (!pending.isEmpty() && pending.peekFirst().deadline() <= tick) {
            Pending item = pending.pollFirst();
            BuildEntry entry = item.entry();
            BlockState now = level.getBlockState(entry.pos);

            if (BlockStateValidator.isSatisfied(now, entry.want)) {
                compat.onAccepted(entry.pos);
                queue.remove(entry);
                progress.onBlockCompleted(tick);
                rechecks.addLast(new Recheck(entry, tick + ServerFeedback.recheckDelayTicks(mc)));
            } else if (BlockStateValidator.isPartialDoubleSlab(now, entry.want)) {
                // Nửa slab đầu đã được server chấp nhận; còn nửa thứ hai.
                compat.onAccepted(entry.pos);
                entry.attempts = 0;
                entry.nextTryTick = tick + 2;
                entry.passStamp = passStamp;
                queue.reinsert(entry);
            } else if (now == item.before() || now.isAir()) {
                // Trạng thái không đổi: client đã bị server hoàn tác => bị từ chối.
                compat.onRejected(entry.pos, tick);
                handleFailure(entry, RetryManager.Reason.SERVER_REJECTED);
            } else if (now.is(entry.want.getBlock())) {
                handleFailure(entry, RetryManager.Reason.WRONG_STATE);
            } else {
                // Một block khác đã xuất hiện (người chơi/thực thể khác): không đè lên.
                queue.remove(entry);
            }
        }
    }

    /** Kiểm tra lại lần nữa để bắt block "ma" (server hoàn tác muộn). */
    private void processRechecks(Minecraft mc) {
        while (!rechecks.isEmpty() && rechecks.peekFirst().at() <= tick) {
            Recheck recheck = rechecks.pollFirst();
            BuildEntry entry = recheck.entry();
            BlockState now = mc.level.getBlockState(entry.pos);
            if (!BlockStateValidator.isSatisfied(now, entry.want)) {
                progress.onBlockUndone();
                compat.onRejected(entry.pos, tick);
                handleFailure(entry, RetryManager.Reason.SERVER_REJECTED);
            }
        }
    }

    private void handleFailure(BuildEntry entry, RetryManager.Reason reason) {
        RetryManager.Verdict verdict = retry.onFailure(entry, reason, tick);
        if (verdict == RetryManager.Verdict.GIVE_UP) {
            queue.fail(entry, tick);
        } else {
            entry.passStamp = passStamp;
            queue.reinsert(entry);
        }
    }

    private void refreshMissing(Minecraft mc) {
        if (tick - missingCacheTick >= 10 && mc.player != null) {
            missingCache = inventory.computeMissing(mc.player, queue.neededByItem(), 8);
            missingCacheTick = tick;
        }
    }

    // ------------------------------------------------------------------ đặt block

    private void runPlacement(Minecraft mc, AutoBuilderConfig cfg) {
        if (tick < nextPlaceTick) {
            return;
        }
        if (pending.size() >= cfg.maxPendingConfirmations) {
            placementStatus = PlacementStatus.WAIT_CONFIRM;
            return;
        }
        switch (phase) {
            case IDLE -> pickCandidate(mc, cfg);
            case HOLD_WAIT -> {
                if (tick >= phaseTick) {
                    planAndAim(mc, cfg);
                }
            }
            case AIM_WAIT -> {
                if (tick >= phaseTick) {
                    fire(mc, cfg);
                }
            }
        }
    }

    private void pickCandidate(Minecraft mc, AutoBuilderConfig cfg) {
        LocalPlayer player = mc.player;
        if (queue.size() == 0) {
            if (scanner != null && !scanner.isFinished()) {
                placementStatus = PlacementStatus.SCANNING;
            } else {
                placementStatus = pending.isEmpty() ? PlacementStatus.IDLE : PlacementStatus.WAIT_CONFIRM;
            }
            return;
        }

        Vec3 eye = player.getEyePosition(1.0F);
        double reach = Math.max(1.0, player.blockInteractionRange() - cfg.reachMargin);
        List<BuildEntry> candidates = queue.candidates(eye, reach, tick, cfg.examineLimit,
                cfg.planBudgetPerTick, stats, compat);

        if (candidates.isEmpty()) {
            if (tick - lastMissingItemTick < 200) {
                placementStatus = PlacementStatus.MISSING_ITEMS;
            } else if (stats.outOfReach > 0) {
                placementStatus = PlacementStatus.OUT_OF_REACH;
            } else if (stats.protectedSkipped > 0) {
                placementStatus = PlacementStatus.PROTECTED_AREA;
            } else if (stats.waiting > 0) {
                placementStatus = PlacementStatus.WAIT_RETRY;
            } else {
                placementStatus = PlacementStatus.IDLE;
            }
            return;
        }

        int planned = 0;
        for (BuildEntry entry : candidates) {
            BlockState have = mc.level.getBlockState(entry.pos);
            if (BlockStateValidator.isSatisfied(have, entry.want)) {
                queue.remove(entry);
                progress.onBlockCompleted(tick);
                continue;
            }
            if (!BlockStateValidator.canBuildOver(have, entry.want)) {
                queue.remove(entry);
                continue;
            }

            InventoryManager.Result held = inventory.ensureHeld(mc, entry.stack);
            if (held == InventoryManager.Result.MISSING) {
                lastMissingItemTick = tick;
                handleFailure(entry, RetryManager.Reason.ITEM_UNAVAILABLE);
                continue;
            }
            if (held == InventoryManager.Result.BUSY) {
                placementStatus = PlacementStatus.WAIT_INVENTORY;
                return;
            }

            current = entry;
            replanCount = 0;
            holdFailures = 0;
            if (held == InventoryManager.Result.SWAPPING) {
                phase = Phase.HOLD_WAIT;
                phaseTick = tick + 2;
                placementStatus = PlacementStatus.WORKING;
                return;
            }
            if (planAndAim(mc, cfg)) {
                return;
            }
            if (++planned >= cfg.planBudgetPerTick) {
                return;
            }
        }
        if (tick - lastMissingItemTick < 5) {
            placementStatus = PlacementStatus.MISSING_ITEMS;
        }
    }

    /**
     * Lập kế hoạch và xoay nhìn cho {@link #current}.
     *
     * @return true nếu đã dùng hết lượt của tick này (đã xoay/chờ/click); false nếu kế hoạch thất bại
     * và có thể thử block khác ngay.
     */
    private boolean planAndAim(Minecraft mc, AutoBuilderConfig cfg) {
        LocalPlayer player = mc.player;
        BuildEntry entry = current;
        if (entry == null) {
            resetPhase();
            return false;
        }

        if (!inventory.isHeld(player, entry.stack)) {
            if (++holdFailures >= 3) {
                handleFailure(entry, RetryManager.Reason.ITEM_UNAVAILABLE);
                resetPhase();
                return false;
            }
            InventoryManager.Result held = inventory.ensureHeld(mc, entry.stack);
            if (held == InventoryManager.Result.SWAPPING) {
                phase = Phase.HOLD_WAIT;
                phaseTick = tick + 2;
                return true;
            }
            if (held != InventoryManager.Result.READY) {
                handleFailure(entry, RetryManager.Reason.ITEM_UNAVAILABLE);
                resetPhase();
                return false;
            }
        }

        Optional<PlacementPlan> planned = planner.plan(mc, entry.pos, entry.want);
        if (planned.isEmpty()) {
            handleFailure(entry, RetryManager.Reason.NO_PLAN);
            resetPhase();
            return false;
        }

        plan = planned.get();
        if (!hasSavedView) {
            savedYaw = player.getYRot();
            savedPitch = player.getXRot();
            hasSavedView = true;
        }

        if (RotationHandler.isAimed(player, plan.yaw(), plan.pitch())) {
            fire(mc, cfg);
            return true;
        }

        // Xoay ở tick này; client sẽ gửi gói xoay hợp lệ ở tick sau, rồi mới click.
        RotationHandler.apply(player, plan.yaw(), plan.pitch());
        phase = Phase.AIM_WAIT;
        phaseTick = tick + 1;
        placementStatus = PlacementStatus.WORKING;
        return true;
    }

    private void fire(Minecraft mc, AutoBuilderConfig cfg) {
        LocalPlayer player = mc.player;
        BuildEntry entry = current;
        PlacementPlan chosen = plan;
        if (entry == null || chosen == null) {
            resetPhase();
            return;
        }

        BlockState have = mc.level.getBlockState(entry.pos);
        if (BlockStateValidator.isSatisfied(have, entry.want)) {
            queue.remove(entry);
            progress.onBlockCompleted(tick);
            resetPhase();
            return;
        }
        if (!BlockStateValidator.canBuildOver(have, entry.want)) {
            queue.remove(entry);
            resetPhase();
            return;
        }
        if (!inventory.isHeld(player, entry.stack)) {
            entry.nextTryTick = tick + 2;
            resetPhase();
            return;
        }

        Vec3 eye = player.getEyePosition(1.0F);
        double reach = Math.max(1.0, player.blockInteractionRange() - cfg.reachMargin);
        boolean moved = eye.distanceToSqr(chosen.eye()) > 0.0025;
        if (moved || !RotationHandler.isAimed(player, chosen.yaw(), chosen.pitch())) {
            // Người chơi đã di chuyển/xoay chuột: lập kế hoạch lại (tối đa 2 lần).
            if (++replanCount > 2) {
                entry.nextTryTick = tick + 10;
                resetPhase();
            } else {
                planAndAim(mc, cfg);
            }
            return;
        }
        if (eye.distanceTo(chosen.hit()) > reach
                || !PlacementPlanner.hasLineOfSight(mc.level, player, eye, chosen.hit(),
                chosen.clickPos(), chosen.face())) {
            entry.nextTryTick = tick + 10;
            resetPhase();
            return;
        }

        BlockHitResult hitResult = new BlockHitResult(chosen.hit(), chosen.face(), chosen.clickPos(), false);
        InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hitResult);

        if (result.consumesAction()) {
            if (cfg.swingHand) {
                player.swing(InteractionHand.MAIN_HAND);
            }
            pending.addLast(new Pending(entry, have, tick + ServerFeedback.confirmDelayTicks(mc)));
            compat.onPlacementSent(entry.pos, tick);
            nextPlaceTick = tick + compat.effectiveInterval(cfg.placeIntervalTicks);
            placementStatus = PlacementStatus.WORKING;
        } else {
            handleFailure(entry, RetryManager.Reason.INTERACT_FAILED);
            nextPlaceTick = tick + cfg.placeIntervalTicks;
        }

        if (cfg.restoreViewAfterPlace && hasSavedView) {
            RotationHandler.apply(player, savedYaw, savedPitch);
        }
        resetPhase();
    }

    private void resetPhase() {
        phase = Phase.IDLE;
        current = null;
        plan = null;
        hasSavedView = false;
    }

    // ------------------------------------------------------------------ truy vấn cho GUI

    public BuildState state() {
        return state;
    }

    public PlacementStatus placementStatus() {
        return placementStatus;
    }

    public SchematicRegion region() {
        return region;
    }

    public ProgressTracker progress() {
        return progress;
    }

    public ServerCompatibility compat() {
        return compat;
    }

    public int queueSize() {
        return queue.size();
    }

    public int failedCount() {
        return queue.failedCount();
    }

    public int pendingCount() {
        return pending.size();
    }

    public boolean isScanning() {
        return scanner != null && !scanner.isFinished();
    }

    public double scanFraction() {
        return scanner == null ? 0.0 : scanner.fraction();
    }

    public long currentTick() {
        return tick;
    }

    public String errorMessage() {
        return errorMessage;
    }

    public List<InventoryManager.MissingBlock> missingBlocks() {
        return missingCache;
    }

    public boolean isActive() {
        return state == BuildState.RUNNING || state == BuildState.PAUSED;
    }
}
