
package com.example.addon.modules;

import com.example.addon.AddonTemplate;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

public class OreHunter extends Module {

    // =========================================================
    // SETTINGS
    // =========================================================

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");
    private final SettingGroup sgAutomation = settings.createGroup("Automation");
    private final SettingGroup sgRoute = settings.createGroup("Route");

    private final Setting<Integer> range = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-range")
            .defaultValue(32)
            .range(4, 48)
            .sliderRange(8, 40)
            .build()
    );

    private final Setting<Integer> scanDelay = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-delay")
            .defaultValue(10)
            .range(2, 40)
            .build()
    );

    private final Setting<Integer> espRange = sgRender.add(
        new IntSetting.Builder()
            .name("esp-range")
            .defaultValue(64)
            .range(8, 128)
            .sliderRange(16, 96)
            .build()
    );

    private final Setting<Boolean> diamond = oreSetting("diamond", true);
    private final Setting<Boolean> debris = oreSetting("ancient-debris", true);
    private final Setting<Boolean> gold = oreSetting("gold", true);
    private final Setting<Boolean> iron = oreSetting("iron", true);
    private final Setting<Boolean> emerald = oreSetting("emerald", true);
    private final Setting<Boolean> redstone = oreSetting("redstone", true);

    private final Setting<Boolean> lavaGuard = sgGeneral.add(
        new BoolSetting.Builder()
            .name("lava-guard")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> showAll = sgRender.add(
        new BoolSetting.Builder()
            .name("show-all-ores")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> showTarget = sgRender.add(
        new BoolSetting.Builder()
            .name("target-esp")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> showRoute = sgRender.add(
        new BoolSetting.Builder()
            .name("show-route")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> showSurvey = sgRender.add(
        new BoolSetting.Builder()
            .name("show-survey")
            .defaultValue(false)
            .build()
    );

    private final Setting<SettingColor> oreColor = sgRender.add(
        new ColorSetting.Builder()
            .name("ore-color")
            .defaultValue(new SettingColor(0, 220, 255, 255))
            .build()
    );

    private final Setting<SettingColor> targetColor = sgRender.add(
        new ColorSetting.Builder()
            .name("target-color")
            .defaultValue(new SettingColor(255, 35, 35, 255))
            .build()
    );

    private final Setting<SettingColor> routeColor = sgRender.add(
        new ColorSetting.Builder()
            .name("route-color")
            .defaultValue(new SettingColor(255, 190, 0, 255))
            .build()
    );

    private final Setting<Boolean> autoTool = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-tool")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> autoMiner = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-miner")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> autoEat = sgAutomation.add(
        new BoolSetting.Builder()
            .name("auto-eat")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> eatThreshold = sgAutomation.add(
        new IntSetting.Builder()
            .name("eat-threshold")
            .defaultValue(14)
            .range(1, 20)
            .build()
    );

    private final Setting<Integer> routeRadius = sgRoute.add(
        new IntSetting.Builder()
            .name("route-radius")
            .defaultValue(24)
            .range(4, 64)
            .build()
    );

    private final Setting<Integer> maxNodes = sgRoute.add(
        new IntSetting.Builder()
            .name("max-path-nodes")
            .defaultValue(1800)
            .range(200, 5000)
            .build()
    );

    // =========================================================
    // DATA
    // =========================================================

    private final Set<BlockPos> foundOres = new HashSet<>();
    private final Set<BlockPos> surveyedOres = new LinkedHashSet<>();
    private final List<BlockPos> route = new ArrayList<>();

    private BlockPos target;
    private BlockPos miningTarget;

    private int scanTimer;
    private int routeTimer;

    private boolean lavaNearby;
    private boolean routeFound;

    private String hudStatus = "Initializing";
    private String seedStatus = "Unavailable";

    private static final int MAX_SURVEY_SIZE = 3000;

    public OreHunter() {
        super(
            AddonTemplate.CATEGORY,
            "orex",
            "OREX advanced mining assistant."
        );
    }

    private Setting<Boolean> oreSetting(String name, boolean enabled) {
        return sgGeneral.add(
            new BoolSetting.Builder()
                .name(name)
                .defaultValue(enabled)
                .build()
        );
    }

    // =========================================================
    // ACTIVATION
    // =========================================================

    @Override
    public void onActivate() {
        foundOres.clear();
        surveyedOres.clear();
        route.clear();

        target = null;
        miningTarget = null;

        scanTimer = 0;
        routeTimer = 0;

        lavaNearby = false;
        routeFound = false;

        hudStatus = "Scanning";
        seedStatus = "Unavailable";
    }

    @Override
    public void onDeactivate() {
        stopMovement();
        foundOres.clear();
        surveyedOres.clear();
        route.clear();

        target = null;
        miningTarget = null;

        routeFound = false;
    }

    // =========================================================
    // MAIN TICK
    // =========================================================

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        if (++scanTimer >= scanDelay.get()) {
            scanTimer = 0;

            scanOres();
            checkLava();
            updateHUD();
        }

        if (++routeTimer >= 10) {
            routeTimer = 0;
            calculateRoute();
        }

        if (autoTool.get() && target != null) {
            selectBestTool(target);
        }

        if (autoEat.get()) {
            handleAutoEat();
        }

        if (autoMiner.get()) {
            handleAutoMiner();
        } else {
            miningTarget = null;
        }
    }

    // =========================================================
    // ORE SCANNER
    // =========================================================

    private void scanOres() {
        foundOres.clear();

        BlockPos center = mc.player.blockPosition();
        int r = range.get();

        long radiusSq = (long) r * r;
        for (BlockPos pos : BlockPos.betweenClosed(
            center.offset(-r, -r, -r),
            center.offset(r, r, r)
        )) {
            long dx = pos.getX() - center.getX();
            long dy = pos.getY() - center.getY();
            long dz = pos.getZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz > radiusSq) continue;
            if (!mc.level.hasChunkAt(pos)) continue;
            Block block = mc.level.getBlockState(pos).getBlock();

            if (!isOre(block)) continue;

            BlockPos immutable = pos.immutable();

            foundOres.add(immutable);

            if (surveyedOres.size() < MAX_SURVEY_SIZE) {
                surveyedOres.add(immutable);
            }
        }

        target = foundOres.stream()
            .min(Comparator.comparingDouble(pos ->
                mc.player.distanceToSqr(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5
                )
            ))
            .orElse(null);
    }

    private boolean isOre(Block block) {
        return
            (diamond.get() &&
                (block == Blocks.DIAMOND_ORE ||
                 block == Blocks.DEEPSLATE_DIAMOND_ORE))

            || (debris.get() &&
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

    // =========================================================
    // SURVEYOR
    // =========================================================

    private void survey() {
        if (surveyedOres.size() >= MAX_SURVEY_SIZE) return;

        for (BlockPos pos : foundOres) {
            surveyedOres.add(pos.immutable());

            if (surveyedOres.size() >= MAX_SURVEY_SIZE) {
                break;
            }
        }
    }

    // =========================================================
    // LAVA GUARD
    // =========================================================

    private void checkLava() {
        lavaNearby = false;

        if (!lavaGuard.get()) return;

        BlockPos center = mc.player.blockPosition();

        for (BlockPos pos : BlockPos.betweenClosed(
            center.offset(-4, -3, -4),
            center.offset(4, 3, 4)
        )) {
            Block block = mc.level.getBlockState(pos).getBlock();

            if (block == Blocks.LAVA) {
                lavaNearby = true;
                return;
            }
        }
    }

    private boolean isDangerous(BlockPos pos) {
        Block block = mc.level.getBlockState(pos).getBlock();

        return block == Blocks.LAVA ||
            block == Blocks.FIRE ||
            block == Blocks.SOUL_FIRE;
    }

    // =========================================================
    // A* ROUTE PLANNER
    // =========================================================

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

    private double heuristic(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX())
            + Math.abs(a.getY() - b.getY())
            + Math.abs(a.getZ() - b.getZ());
    }

    private boolean safeNode(BlockPos feet) {
        BlockPos head = feet.above();
        BlockPos floor = feet.below();
        if (isDangerous(feet) || isDangerous(head) || isDangerous(floor)) return false;
        if (!mc.level.hasChunkAt(feet) || !mc.level.hasChunkAt(head) || !mc.level.hasChunkAt(floor)) return false;
        if (!isPassableOrMineable(feet) || !isPassableOrMineable(head)) return false;
        BlockState floorState = mc.level.getBlockState(floor);
        return !floorState.isAir() && floorState.getFluidState().isEmpty();
    }

    private boolean isPassableOrMineable(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return true;
        if (!state.getFluidState().isEmpty()) return false;
        if (mc.level.getBlockEntity(pos) != null) return false;
        if (state.getBlock() == Blocks.BEDROCK || state.getBlock() == Blocks.BARRIER
            || state.getBlock() == Blocks.END_PORTAL || state.getBlock() == Blocks.END_PORTAL_FRAME
            || state.getBlock() == Blocks.NETHER_PORTAL) return false;
        return state.getDestroySpeed(mc.level, pos) >= 0;
    }

    private BlockPos blockingBlock(BlockPos feet) {
        if (!mc.level.getBlockState(feet).isAir()) return feet;
        BlockPos head = feet.above();
        if (!mc.level.getBlockState(head).isAir()) return head;
        return null;
    }

    private List<BlockPos> getNeighbors(BlockPos pos) {
        List<BlockPos> result = new ArrayList<>();

        int[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
        };

        for (int[] direction : directions) {
            int x = direction[0];
            int z = direction[1];

            BlockPos same = pos.offset(x, 0, z);
            BlockPos up = pos.offset(x, 1, z);
            BlockPos down = pos.offset(x, -1, z);

            if (safeNode(same)) result.add(same);
            else if (safeNode(up)) result.add(up);
            else if (safeNode(down)) result.add(down);
        }

        return result;
    }

    private void calculateRoute() {
        route.clear();
        routeFound = false;

        if (target == null || mc.player == null) return;

        BlockPos start = mc.player.blockPosition();

        BlockPos goal = findGoalNearTarget();

        if (goal == null) {
            hudStatus = "No safe destination";
            return;
        }

        PriorityQueue<PathNode> open = new PriorityQueue<>(
            Comparator.comparingDouble(node -> node.f)
        );

        Map<BlockPos, BlockPos> cameFrom = new HashMap<>();
        Map<BlockPos, Double> costs = new HashMap<>();

        open.add(new PathNode(start, 0, heuristic(start, goal)));
        costs.put(start, 0.0);

        int visited = 0;
        boolean reached = false;

        while (!open.isEmpty() && visited < maxNodes.get()) {
            PathNode current = open.poll();
            visited++;

            if (current.pos.equals(goal)) {
                reached = true;
                break;
            }

            for (BlockPos neighbor : getNeighbors(current.pos)) {
                if (Math.abs(neighbor.getX() - start.getX()) > routeRadius.get()) continue;
                if (Math.abs(neighbor.getZ() - start.getZ()) > routeRadius.get()) continue;
                if (Math.abs(neighbor.getY() - start.getY()) > routeRadius.get()) continue;

                double newCost = costs.get(current.pos) + 1;

                if (newCost < costs.getOrDefault(neighbor, Double.MAX_VALUE)) {
                    costs.put(neighbor, newCost);
                    cameFrom.put(neighbor, current.pos);

                    double f = newCost + heuristic(neighbor, goal);

                    open.add(new PathNode(neighbor, newCost, f));
                }
            }
        }

        if (!reached) {
            hudStatus = "Route unavailable";
            return;
        }

        BlockPos current = goal;

        while (current != null && !current.equals(start)) {
            route.add(current);
            current = cameFrom.get(current);
        }

        Collections.reverse(route);

        routeFound = true;
        hudStatus = "Route found: " + route.size() + " nodes";
    }

    private BlockPos findGoalNearTarget() {
        if (target == null) return null;

        BlockPos[] candidates = {
            target.north(),
            target.south(),
            target.east(),
            target.west(),
            target.above()
        };

        for (BlockPos candidate : candidates) {
            if (safeNode(candidate)) return candidate;
        }

        return null;
    }

    // =========================================================
    // AUTO TOOL
    // =========================================================

    private void selectBestTool(BlockPos pos) {
        if (mc.player == null || mc.level == null) return;

        BlockState state = mc.level.getBlockState(pos);

        int bestSlot = -1;
        float bestSpeed = 1.0f;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);

            if (stack.isEmpty()) continue;

            float speed = stack.getDestroySpeed(state);

            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }

        if (bestSlot >= 0) {
            mc.player.getInventory().setSelectedSlot(bestSlot);
        }
    }

    // =========================================================
    // AUTO MINER
    // =========================================================

    private void handleAutoMiner() {
        if (mc.player == null || mc.level == null || mc.gameMode == null || target == null) {
            stopMovement();
            return;
        }
        if (!isOre(mc.level.getBlockState(target).getBlock())) {
            miningTarget = null;
            stopMovement();
            return;
        }

        // Mine only the next obstruction on the planned walking route.
        if (routeFound && !route.isEmpty()) {
            BlockPos next = route.get(0);
            BlockPos obstruction = blockingBlock(next);
            if (obstruction != null) {
                double ox = obstruction.getX() + 0.5 - mc.player.getX();
                double oy = obstruction.getY() + 0.5 - (mc.player.getY() + mc.player.getEyeHeight() * 0.5);
                double oz = obstruction.getZ() + 0.5 - mc.player.getZ();
                if (ox * ox + oy * oy + oz * oz > 4.5 * 4.5) {
                    walkToward(obstruction);
                } else {
                    stopMovement();
                    mineWithinVanillaReach(obstruction);
                }
                hudStatus = "Tunneling: " + obstruction.getX() + ", " + obstruction.getY() + ", " + obstruction.getZ();
                return;
            }
            walkToward(next);
            return;
        }

        // If already close enough, mine the ore using normal block interaction range.
        stopMovement();
        mineWithinVanillaReach(target);
    }

    private void mineWithinVanillaReach(BlockPos pos) {
        if (mc.player == null || mc.gameMode == null || !mc.level.hasChunkAt(pos)) return;
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || isDangerous(pos)) return;

        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - (mc.player.getY() + mc.player.getEyeHeight() * 0.5);
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        // Conservative vanilla-sized interaction distance; never extend reach.
        if (dx * dx + dy * dy + dz * dz > 4.5 * 4.5) {
            miningTarget = null;
            return;
        }
        if (autoTool.get()) selectBestTool(pos);

        Direction face = Direction.getNearest(
            (int) Math.round(dx * 1000),
            (int) Math.round(dy * 1000),
            (int) Math.round(dz * 1000),
            Direction.UP
        );
        if (!pos.equals(miningTarget)) {
            miningTarget = pos.immutable();
            mc.gameMode.startDestroyBlock(pos, face);
        } else {
            mc.gameMode.continueDestroyBlock(pos, face);
        }
    }

    private void walkToward(BlockPos next) {
        if (mc.player == null) return;
        double dx = next.getX() + 0.5 - mc.player.getX();
        double dz = next.getZ() + 0.5 - mc.player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 0.22 && Math.abs(next.getY() - mc.player.blockPosition().getY()) <= 1) {
            stopMovement();
            return;
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYRot(yaw);
        mc.player.setXRot(0.0f);
        mc.options.keyUp.setDown(true);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(next.getY() > mc.player.blockPosition().getY());
        mc.options.keyShift.setDown(false);
    }

    private void stopMovement() {
        if (mc == null || mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    // =========================================================
    // AUTO EAT
    // =========================================================

    private void handleAutoEat() {
        if (mc.player == null || mc.gameMode == null) return;

        if (mc.player.getFoodData().getFoodLevel() > eatThreshold.get()) {
            return;
        }

        int foodSlot = -1;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);

            if (!stack.isEmpty() && stack.get(DataComponents.FOOD) != null) {
                foodSlot = slot;
                break;
            }
        }

        if (foodSlot == -1) return;

        mc.player.getInventory().setSelectedSlot(foodSlot);

        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
    }

    // =========================================================
    // HUD
    // =========================================================

    private void updateHUD() {
        if (mc.player == null) return;

        if (target == null) {
            info("OREX | No ore found");
            return;
        }

        double dx = target.getX() + 0.5 - mc.player.getX();
        double dy = target.getY() + 0.5 - mc.player.getY();
        double dz = target.getZ() + 0.5 - mc.player.getZ();

        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        String name = mc.level.getBlockState(target)
            .getBlock()
            .getName()
            .getString();

        info(String.format(
            "OREX | %s | %.1f blocks | X:%d Y:%d Z:%d | %s",
            name,
            distance,
            target.getX(),
            target.getY(),
            target.getZ(),
            directionName(dx, dz)
        ));
    }

    private String directionName(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));

        if (angle < 0) angle += 360;

        String[] directions = {
            "East", "South-East", "South", "South-West",
            "West", "North-West", "North", "North-East"
        };

        int index = (int) Math.round(angle / 45.0) % 8;

        return directions[index];
    }

    // =========================================================
    // SEED INTELLIGENCE
    // =========================================================

    private void updateSeedStatus() {
        /*
         * Multiplayer clients generally cannot read the world seed.
         * OREX therefore surveys actual loaded blocks instead of
         * pretending to predict ore positions from an unknown seed.
         */
        seedStatus = "Seed unavailable - survey mode active";
    }

    // =========================================================
    // RENDER
    // =========================================================

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;

        if (showAll.get()) {
            for (BlockPos pos : foundOres) {
                if (pos.equals(target)) continue;
                if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > (double) espRange.get() * espRange.get()) continue;

                event.renderer.box(
                    pos,
                    oreColor.get(),
                    oreColor.get(),
                    ShapeMode.Lines,
                    0
                );
            }
        }

        if (showSurvey.get()) {
            for (BlockPos pos : surveyedOres) {
                if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > (double) espRange.get() * espRange.get()) continue;
                event.renderer.box(
                    pos,
                    oreColor.get(),
                    oreColor.get(),
                    ShapeMode.Lines,
                    0
                );
            }
        }

        if (showTarget.get() && target != null) {
            event.renderer.box(
                target,
                targetColor.get(),
                targetColor.get(),
                ShapeMode.Lines,
                0
            );
        }

        if (showRoute.get() && routeFound) {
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
    }

    // =========================================================
    // INFORMATION
    // =========================================================

    public int getFoundOreCount() {
        return foundOres.size();
    }

    public int getSurveyedOreCount() {
        return surveyedOres.size();
    }

    public boolean isLavaNearby() {
        return lavaNearby;
    }

    public boolean hasRoute() {
        return routeFound;
    }

    public String getSeedStatus() {
        return seedStatus;
    }
}
