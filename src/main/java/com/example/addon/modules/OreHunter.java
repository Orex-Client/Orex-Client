
package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public class OreHunter extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgAutomation = settings.createGroup("Automation");
    private final SettingGroup sgRender = settings.createGroup("Render");
    private final SettingGroup sgSurvey = settings.createGroup("Surveyor");

    // SCANNER

    private final Setting<Integer> range = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-range")
            .defaultValue(16)
            .range(4, 32)
            .sliderRange(4, 24)
            .build()
    );

    private final Setting<Integer> scanDelay = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-delay")
            .defaultValue(15)
            .range(5, 100)
            .build()
    );

    private final Setting<Boolean> diamond = oreSetting("diamond", true);
    private final Setting<Boolean> ancientDebris = oreSetting("ancient-debris", true);
    private final Setting<Boolean> gold = oreSetting("gold", true);
    private final Setting<Boolean> iron = oreSetting("iron", true);
    private final Setting<Boolean> emerald = oreSetting("emerald", true);
    private final Setting<Boolean> redstone = oreSetting("redstone", true);

    // AUTOMATION

    private final Setting<Boolean> autoRoute = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-route")
            .description("Automatically follows a calculated route to the target.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> autoMiner = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-miner")
            .description("Automatically mines the selected target when in reach.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> autoTool = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-tool")
            .description("Selects the best hotbar tool for the target block.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> autoEat = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-eat")
            .description("Automatically uses food when hunger is low.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> eatThreshold = sgAutomation.add(
        new IntSetting.Builder()
            .name("eat-threshold")
            .defaultValue(15)
            .range(1, 19)
            .build()
    );

    private final Setting<Boolean> lavaGuard = sgAutomation.add(
        new BoolSetting.Builder()
            .name("lava-guard")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> pathLimit = sgAutomation.add(
        new IntSetting.Builder()
            .name("path-search-limit")
            .defaultValue(4000)
            .range(500, 10000)
            .build()
    );

    // RENDER

    private final Setting<Boolean> targetEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("target-esp")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> allOreEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("all-ore-esp")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> routeEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("route-esp")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> lavaEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("lava-esp")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> targetColor = sgRender.add(
        new ColorSetting.Builder()
            .name("target-color")
            .defaultValue(new SettingColor(255, 35, 35, 255))
            .build()
    );

    private final Setting<SettingColor> oreColor = sgRender.add(
        new ColorSetting.Builder()
            .name("ore-color")
            .defaultValue(new SettingColor(30, 220, 255, 180))
            .build()
    );

    private final Setting<SettingColor> routeColor = sgRender.add(
        new ColorSetting.Builder()
            .name("route-color")
            .defaultValue(new SettingColor(40, 180, 255, 180))
            .build()
    );

    private final Setting<SettingColor> lavaColor = sgRender.add(
        new ColorSetting.Builder()
            .name("lava-color")
            .defaultValue(new SettingColor(255, 90, 0, 180))
            .build()
    );

    // SURVEYOR

    private final Setting<Boolean> rememberOres = sgSurvey.add(
        new BoolSetting.Builder()
            .name("remember-ores")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> memoryLimit = sgSurvey.add(
        new IntSetting.Builder()
            .name("memory-limit")
            .defaultValue(3000)
            .range(100, 10000)
            .build()
    );

    // DATA

    private final Set<BlockPos> visibleOres = new HashSet<>();
    private final Set<BlockPos> rememberedOres = new LinkedHashSet<>();
    private final Set<BlockPos> visibleLava = new HashSet<>();

    private final List<BlockPos> route = new ArrayList<>();

    private BlockPos target;
    private BlockPos miningTarget;

    private int scanTimer;
    private int statusTimer;
    private int routeIndex;

    private boolean lavaNearby;
    private boolean miningStarted;

    public OreHunter() {
        super(
            AddonTemplate.CATEGORY,
            "orex",
            "OREX autonomous ore survey and mining system."
        );
    }

    private Setting<Boolean> oreSetting(String name, boolean value) {
        return sgGeneral.add(
            new BoolSetting.Builder()
                .name(name)
                .defaultValue(value)
                .build()
        );
    }

    // LIFECYCLE

    @Override
    public void onActivate() {
        visibleOres.clear();
        visibleLava.clear();
        rememberedOres.clear();
        route.clear();

        target = null;
        miningTarget = null;

        scanTimer = 0;
        statusTimer = 0;
        routeIndex = 0;

        lavaNearby = false;
        miningStarted = false;

        releaseMovement();
    }

    @Override
    public void onDeactivate() {
        releaseMovement();

        visibleOres.clear();
        visibleLava.clear();
        rememberedOres.clear();
        route.clear();

        target = null;
        miningTarget = null;
        miningStarted = false;
    }

    // MAIN TICK

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            releaseMovement();
            return;
        }

        if (autoEat.get() && handleEating()) {
            releaseMovement();
            return;
        }

        if (++scanTimer >= scanDelay.get()) {
            scanTimer = 0;

            scanWorld();
            selectTarget();

            if (target != null && (autoRoute.get() || autoMiner.get())) {
                calculateRoute();
            } else {
                route.clear();
                routeIndex = 0;
            }
        }

        if (lavaGuard.get() && lavaNearby && autoRoute.get()) {
            releaseMovement();
        } else if (autoRoute.get() && target != null) {
            followRoute();
        } else {
            releaseMovement();
        }

        if (autoMiner.get()) {
            handleMining();
        } else {
            stopMining();
        }

        if (++statusTimer >= 20) {
            statusTimer = 0;
            updateInfo();
        }
    }

    // ORE SCANNER

    private void scanWorld() {
        visibleOres.clear();
        visibleLava.clear();

        BlockPos center = mc.player.blockPosition();
        int r = range.get();

        for (BlockPos pos : BlockPos.betweenClosed(
            center.offset(-r, -r, -r),
            center.offset(r, r, r)
        )) {
            Block block = mc.level.getBlockState(pos).getBlock();
            BlockPos p = pos.immutable();

            if (isTargetOre(block)) {
                visibleOres.add(p);

                if (rememberOres.get()) {
                    remember(p);
                }
            }

            if (block == Blocks.LAVA) {
                visibleLava.add(p);
            }
        }

        lavaNearby = !visibleLava.isEmpty();
    }

    private boolean isTargetOre(Block block) {
        return (diamond.get() &&
            (block == Blocks.DIAMOND_ORE ||
             block == Blocks.DEEPSLATE_DIAMOND_ORE))

            || (ancientDebris.get() &&
                block == Blocks.ANCIENT_DEBRIS)

            || (gold.get() &&
                (block == Blocks.GOLD_ORE ||
                 block == Blocks.DEEPSLATE_GOLD_ORE ||
                 block == Blocks.NETHER_GOLD_ORE))

            || (iron.get() &&
                (block == Blocks.IRON_ORE ||
                 block == Blocks.DEEPSLATE_IRON_ORE))

            || (emerald.get() &&
                (block == Blocks.EMERALD_ORE ||
                 block == Blocks.DEEPSLATE_EMERALD_ORE))

            || (redstone.get() &&
                (block == Blocks.REDSTONE_ORE ||
                 block == Blocks.DEEPSLATE_REDSTONE_ORE));
    }

    private void remember(BlockPos pos) {
        rememberedOres.add(pos);

        while (rememberedOres.size() > memoryLimit.get()) {
            Iterator<BlockPos> iterator = rememberedOres.iterator();

            if (!iterator.hasNext()) break;

            iterator.next();
            iterator.remove();
        }
    }

    private void selectTarget() {
        target = visibleOres.stream()
            .min(Comparator.comparingDouble(pos ->
                mc.player.distanceToSqr(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5
                )
            ))
            .orElse(null);

        if (target == null || !target.equals(miningTarget)) {
            stopMining();
            miningTarget = null;
        }
    }

    // A* PATHFINDING

    private static class PathNode {
        final BlockPos pos;
        final double g;
        final double f;

        PathNode(BlockPos pos, double g, double f) {
            this.pos = pos;
            this.g = g;
            this.f = f;
        }
    }

    private void calculateRoute() {
        route.clear();
        routeIndex = 0;

        if (target == null || mc.player == null || mc.level == null) {
            return;
        }

        BlockPos start = mc.player.blockPosition();

        PriorityQueue<PathNode> open = new PriorityQueue<>(
            Comparator.comparingDouble(n -> n.f)
        );

        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();

        costs.put(start, 0.0);
        open.add(new PathNode(start, 0, heuristic(start)));

        int examined = 0;
        BlockPos goal = null;

        while (!open.isEmpty() && examined < pathLimit.get()) {
            PathNode current = open.poll();
            examined++;

            if (isMiningPosition(current.pos)) {
                goal = current.pos;
                break;
            }

            Double best = costs.get(current.pos);

            if (best == null || current.g > best) {
                continue;
            }

            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos base = current.pos.relative(direction);

                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = base.offset(0, dy, 0);

                    if (!isStandable(next)) continue;

                    double stepCost = dy == 1 ? 1.5 : dy == -1 ? 1.2 : 1.0;
                    double newCost = current.g + stepCost;

                    if (newCost >= costs.getOrDefault(next, Double.MAX_VALUE)) {
                        continue;
                    }

                    costs.put(next, newCost);
                    parents.put(next, current.pos);

                    open.add(new PathNode(
                        next,
                        newCost,
                        newCost + heuristic(next)
                    ));
                }
            }
        }

        if (goal == null) return;

        BlockPos current = goal;

        while (!current.equals(start)) {
            route.add(current);

            current = parents.get(current);

            if (current == null) {
                route.clear();
                return;
            }
        }

        Collections.reverse(route);
    }

    private double heuristic(BlockPos pos) {
        int dx = Math.abs(pos.getX() - target.getX());
        int dy = Math.abs(pos.getY() - target.getY());
        int dz = Math.abs(pos.getZ() - target.getZ());

        return Math.max(0, dx + dy + dz - 1);
    }

    private boolean isMiningPosition(BlockPos pos) {
        int dx = Math.abs(pos.getX() - target.getX());
        int dy = Math.abs(pos.getY() - target.getY());
        int dz = Math.abs(pos.getZ() - target.getZ());

        return dx <= 1 && dy <= 1 && dz <= 1
            && !(dx == 0 && dy == 0 && dz == 0);
    }

    private boolean isStandable(BlockPos feet) {
        if (mc.level == null) return false;

        BlockPos head = feet.above();
        BlockPos floor = feet.below();

        var feetState = mc.level.getBlockState(feet);
        var headState = mc.level.getBlockState(head);
        var floorState = mc.level.getBlockState(floor);

        if (feetState.getBlock() == Blocks.LAVA ||
            headState.getBlock() == Blocks.LAVA ||
            floorState.getBlock() == Blocks.LAVA) {
            return false;
        }

        if (!feetState.getFluidState().isEmpty() ||
            !headState.getFluidState().isEmpty()) {
            return false;
        }

        if (!feetState.getCollisionShape(mc.level, feet).isEmpty()) {
            return false;
        }

        if (!headState.getCollisionShape(mc.level, head).isEmpty()) {
            return false;
        }

        return !floorState.getCollisionShape(mc.level, floor).isEmpty()
            && floorState.getFluidState().isEmpty();
    }

    // MOVEMENT

    private void followRoute() {
        if (route.isEmpty() || routeIndex >= route.size()) {
            releaseMovement();
            return;
        }

        if (lavaGuard.get() && lavaNearby) {
            releaseMovement();
            return;
        }

        BlockPos next = route.get(routeIndex);

        double x = next.getX() + 0.5 - mc.player.getX();
        double z = next.getZ() + 0.5 - mc.player.getZ();

        double distance = Math.sqrt(x * x + z * z);

        if (distance < 0.35) {
            routeIndex++;

            if (routeIndex >= route.size()) {
                releaseMovement();
                return;
            }

            next = route.get(routeIndex);

            x = next.getX() + 0.5 - mc.player.getX();
            z = next.getZ() + 0.5 - mc.player.getZ();
        }

        float yaw = (float) (Math.toDegrees(Math.atan2(z, x)) - 90.0);

        mc.player.setYRot(yaw);

        mc.options.keyUp.setDown(true);
        mc.options.keyDown.setDown(false);

        boolean needJump = next.getY() > mc.player.blockPosition().getY();

        mc.options.keyJump.setDown(
            needJump && mc.player.onGround()
        );
    }

    private void releaseMovement() {
        if (mc.options == null) return;

        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    // AUTO TOOL

    private void selectBestTool(BlockPos pos) {
        if (!autoTool.get() || mc.player == null || mc.level == null) {
            return;
        }

        var state = mc.level.getBlockState(pos);
        var inventory = mc.player.getInventory();

        int bestSlot = inventory.selected;
        float bestSpeed = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);

            float speed = stack.getDestroySpeed(state);

            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = i;
            }
        }

        inventory.selected = bestSlot;
    }

    // AUTO MINER

    private void handleMining() {
        if (target == null || mc.level == null || mc.player == null) {
            stopMining();
            return;
        }

        if (!isTargetOre(mc.level.getBlockState(target).getBlock())) {
            stopMining();
            return;
        }

        double distance = mc.player.distanceToSqr(
            target.getX() + 0.5,
            target.getY() + 0.5,
            target.getZ() + 0.5
        );

        if (distance > 20.25) {
            return;
        }

        selectBestTool(target);

        double dx = target.getX() + 0.5 - mc.player.getX();
        double dy = target.getY() + 0.5 - mc.player.getEyeY();
        double dz = target.getZ() + 0.5 - mc.player.getZ();

        float yaw = (float) (
            Math.toDegrees(Math.atan2(dz, dx)) - 90.0
        );

        float pitch = (float) -Math.toDegrees(
            Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))
        );

        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);

        if (!miningStarted || !target.equals(miningTarget)) {
            miningTarget = target;
            miningStarted = true;

            mc.gameMode.startDestroyBlock(target, Direction.UP);
        } else {
            mc.gameMode.continueDestroyBlock(target, Direction.UP);
        }
    }

    private void stopMining() {
        if (miningStarted && mc.gameMode != null && miningTarget != null) {
            mc.gameMode.stopDestroyBlock();
        }

        miningStarted = false;
        miningTarget = null;
    }

    // AUTO EAT

    private boolean handleEating() {
        if (mc.player == null || mc.gameMode == null) return false;

        int hunger = mc.player.getFoodData().getFoodLevel();

        if (hunger > eatThreshold.get()) return false;

        var inventory = mc.player.getInventory();

        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() || !stack.isEdible()) continue;

            inventory.selected = i;

            if (!mc.player.isUsingItem()) {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            }

            return true;
        }

        return false;
    }

    // STATUS

    private void updateInfo() {
        if (lavaGuard.get() && lavaNearby) {
            info("LAVA NEARBY!");
            return;
        }

        if (target == null) {
            info(
                "No target | Survey: " + rememberedOres.size()
            );
            return;
        }

        double distance = Math.sqrt(mc.player.distanceToSqr(
            target.getX() + 0.5,
            target.getY() + 0.5,
            target.getZ() + 0.5
        ));

        info(String.format(
            "%s | %.1fm | X:%d Y:%d Z:%d",
            mc.level.getBlockState(target)
                .getBlock()
                .getName()
                .getString(),
            distance,
            target.getX(),
            target.getY(),
            target.getZ()
        ));
    }

    // RENDER

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.level == null || mc.player == null) return;

        if (allOreEsp.get()) {
            for (BlockPos pos : visibleOres) {
                if (target != null && target.equals(pos)) continue;

                event.renderer.box(
                    pos,
                    oreColor.get(),
                    oreColor.get(),
                    ShapeMode.Lines,
                    0
                );
            }
        }

        if (targetEsp.get() && target != null) {
            event.renderer.box(
                target,
                targetColor.get(),
                targetColor.get(),
                ShapeMode.Lines,
                0
            );
        }

        if (routeEsp.get()) {
            for (BlockPos pos : route) {
                event.renderer.box(
                    pos,
                    routeColor.get(),
                    routeColor.get(),
                    ShapeMode.Lines,
                    0
                );
            }
        }

        if (lavaEsp.get()) {
            for (BlockPos pos : visibleLava) {
                event.renderer.box(
                    pos,
                    lavaColor.get(),
                    lavaColor.get(),
                    ShapeMode.Lines,
                    0
                );
            }
        }
    }
}
