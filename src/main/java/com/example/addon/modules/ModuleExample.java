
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

public class OreHunter extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");
    private final SettingGroup sgSurvey = settings.createGroup("Surveyor");

    // Scan settings
    private final Setting<Integer> range = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-range")
            .description("Radius used to scan loaded terrain.")
            .defaultValue(16)
            .range(4, 32)
            .sliderRange(4, 24)
            .build()
    );

    private final Setting<Integer> scanDelay = sgGeneral.add(
        new IntSetting.Builder()
            .name("scan-delay")
            .description("Ticks between scans.")
            .defaultValue(20)
            .range(5, 100)
            .build()
    );

    private final Setting<Boolean> diamond = oreSetting("diamond", true);
    private final Setting<Boolean> ancientDebris = oreSetting("ancient-debris", true);
    private final Setting<Boolean> gold = oreSetting("gold", true);
    private final Setting<Boolean> iron = oreSetting("iron", true);
    private final Setting<Boolean> emerald = oreSetting("emerald", true);
    private final Setting<Boolean> redstone = oreSetting("redstone", true);

    private final Setting<Boolean> lavaGuard = sgGeneral.add(
        new BoolSetting.Builder()
            .name("lava-guard")
            .description("Detect nearby lava and show a warning in module info.")
            .defaultValue(true)
            .build()
    );

    // Render settings
    private final Setting<Boolean> targetEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("target-esp")
            .description("Highlights the nearest ore.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> allOreEsp = sgRender.add(
        new BoolSetting.Builder()
            .name("all-ore-esp")
            .description("Highlights all currently detected ores.")
            .defaultValue(false)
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

    private final Setting<Boolean> showLava = sgRender.add(
        new BoolSetting.Builder()
            .name("lava-esp")
            .description("Highlights nearby lava blocks.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> lavaColor = sgRender.add(
        new ColorSetting.Builder()
            .name("lava-color")
            .defaultValue(new SettingColor(255, 100, 0, 180))
            .build()
    );

    // Surveyor settings
    private final Setting<Boolean> rememberOres = sgSurvey.add(
        new BoolSetting.Builder()
            .name("remember-ores")
            .description("Keeps discovered ore coordinates during this session.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> memoryLimit = sgSurvey.add(
        new IntSetting.Builder()
            .name("memory-limit")
            .description("Maximum number of remembered ore positions.")
            .defaultValue(3000)
            .range(100, 10000)
            .sliderRange(100, 5000)
            .build()
    );

    private final Set<BlockPos> visibleOres = new HashSet<>();
    private final Set<BlockPos> surveyMemory = new HashSet<>();
    private final Set<BlockPos> visibleLava = new HashSet<>();

    private BlockPos target;
    private int scanTimer;
    private int statusTimer;
    private boolean lavaNearby;

    public OreHunter() {
        super(
            AddonTemplate.CATEGORY,
            "orex",
            "OREX ore scanner, ESP, lava detection and terrain survey."
        );
    }

    private Setting<Boolean> oreSetting(String name, boolean defaultValue) {
        return sgGeneral.add(
            new BoolSetting.Builder()
                .name(name)
                .defaultValue(defaultValue)
                .build()
        );
    }

    @Override
    public void onActivate() {
        visibleOres.clear();
        surveyMemory.clear();
        visibleLava.clear();

        target = null;
        scanTimer = 0;
        statusTimer = 0;
        lavaNearby = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        if (++scanTimer < scanDelay.get()) return;
        scanTimer = 0;

        scanWorld();
        updateTarget();
        updateStatus();
    }

    private void scanWorld() {
        visibleOres.clear();
        visibleLava.clear();

        BlockPos center = mc.player.blockPosition();
        int r = range.get();

        for (BlockPos pos : BlockPos.betweenClosed(
            center.offset(-r, -r, -r),
            center.offset(r, r, r)
        )) {
            BlockPos immutablePos = pos.immutable();
            Block block = mc.level.getBlockState(pos).getBlock();

            if (isTargetOre(block)) {
                visibleOres.add(immutablePos);

                if (rememberOres.get()) {
                    remember(immutablePos);
                }
            }

            if (block == Blocks.LAVA) {
                visibleLava.add(immutablePos);
            }
        }

        lavaNearby = !visibleLava.isEmpty();
    }

    private void remember(BlockPos pos) {
        if (surveyMemory.contains(pos)) return;

        surveyMemory.add(pos);

        while (surveyMemory.size() > memoryLimit.get()) {
            Iterator<BlockPos> iterator = surveyMemory.iterator();

            if (!iterator.hasNext()) break;

            iterator.next();
            iterator.remove();
        }
    }

    private void updateTarget() {
        target = visibleOres.stream()
            .min(Comparator.comparingDouble(pos ->
                mc.player.distanceToSqr(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5
                )
            ))
            .orElse(null);
    }

    private void updateStatus() {
        if (++statusTimer < 20) return;
        statusTimer = 0;

        if (lavaGuard.get() && lavaNearby) {
            info("LAVA NEARBY!");
            return;
        }

        if (target == null) {
            info("No ore found | Memory: " + surveyMemory.size());
            return;
        }

        double distance = Math.sqrt(mc.player.distanceToSqr(
            target.getX() + 0.5,
            target.getY() + 0.5,
            target.getZ() + 0.5
        ));

        info(String.format(
            "%s | %.1fm | X:%d Y:%d Z:%d",
            getTargetName(),
            distance,
            target.getX(),
            target.getY(),
            target.getZ()
        ));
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

    private String getTargetName() {
        if (target == null || mc.level == null) return "None";

        return mc.level.getBlockState(target)
            .getBlock()
            .getName()
            .getString();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.level == null || mc.player == null) return;

        if (allOreEsp.get()) {
            for (BlockPos pos : visibleOres) {
                if (target != null && pos.equals(target)) continue;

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

        if (showLava.get()) {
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

    @Override
    public void onDeactivate() {
        visibleOres.clear();
        visibleLava.clear();
        surveyMemory.clear();

        target = null;
        lavaNearby = false;
    }
}
