
package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

public class OreHunter extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name("scan-range")
        .description("Maximum distance to scan for ores.")
        .defaultValue(16)
        .range(4, 64)
        .sliderRange(4, 32)
        .build()
    );

    private final Setting<Boolean> diamond = oreSetting("diamond", true);
    private final Setting<Boolean> ancientDebris = oreSetting("ancient-debris", true);
    private final Setting<Boolean> gold = oreSetting("gold", true);
    private final Setting<Boolean> iron = oreSetting("iron", true);
    private final Setting<Boolean> emerald = oreSetting("emerald", true);
    private final Setting<Boolean> redstone = oreSetting("redstone", true);

    private final Setting<Boolean> showTarget = sgRender.add(new BoolSetting.Builder()
        .name("target-esp")
        .description("Highlights the nearest target ore in red.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showDirection = sgRender.add(new BoolSetting.Builder()
        .name("direction")
        .description("Shows the direction and distance to the target.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> targetColor = sgRender.add(new ColorSetting.Builder()
        .name("target-color")
        .defaultValue(new SettingColor(255, 35, 35, 255))
        .build()
    );

    private final Set<BlockPos> foundOres = new HashSet<>();
    private BlockPos target;
    private int scanTimer;

    public OreHunter() {
        super(AddonTemplate.CATEGORY, "orex", "OREX ore scanner and target finder.");
    }

    private Setting<Boolean> oreSetting(String name, boolean defaultValue) {
        return sgGeneral.add(new BoolSetting.Builder()
            .name(name)
            .defaultValue(defaultValue)
            .build()
        );
    }

    @Override
    public void onActivate() {
        foundOres.clear();
        target = null;
        scanTimer = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.level == null || mc.player == null) return;

        if (++scanTimer < 10) return;
        scanTimer = 0;

        foundOres.clear();

        BlockPos center = mc.player.blockPosition();
        int r = range.get();

        for (BlockPos pos : BlockPos.betweenClosed(
            center.offset(-r, -r, -r),
            center.offset(r, r, r)
        )) {
            Block block = mc.level.getBlockState(pos).getBlock();

            if (isTargetOre(block)) {
                foundOres.add(pos.immutable());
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

    private boolean isTargetOre(Block block) {
        return (diamond.get() &&
            (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE))
            || (ancientDebris.get() && block == Blocks.ANCIENT_DEBRIS)
            || (gold.get() &&
            (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE
                || block == Blocks.NETHER_GOLD_ORE))
            || (iron.get() &&
            (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE))
            || (emerald.get() &&
            (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE))
            || (redstone.get() &&
            (block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE));
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (target == null || mc.level == null || mc.player == null) return;

        if (showTarget.get()) {
            event.renderer.box(
                target,
                targetColor.get(),
                targetColor.get(),
                meteordevelopment.meteorclient.renderer.ShapeMode.Lines,
                0
            );
        }

        if (showDirection.get()) {
            double dx = target.getX() + 0.5 - mc.player.getX();
            double dy = target.getY() + 0.5 - mc.player.getY();
            double dz = target.getZ() + 0.5 - mc.player.getZ();

            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

            info(String.format(
                "OREX: %s | %.1f blocks | X:%d Y:%d Z:%d",
                getTargetName(),
                distance,
                target.getX(),
                target.getY(),
                target.getZ()
            ));
        }
    }

    private String getTargetName() {
        if (target == null || mc.level == null) return "None";

        return mc.level.getBlockState(target).getBlock()
            .getName().getString();
    }

    @Override
    public void onDeactivate() {
        foundOres.clear();
        target = null;
    }
}
