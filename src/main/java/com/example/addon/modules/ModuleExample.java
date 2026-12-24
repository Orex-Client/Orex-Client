
package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.HashSet;
import java.util.Set;

public class OreHunter extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name("scan-range")
        .description("Maximum distance to scan for ores.")
        .defaultValue(16)
        .range(4, 64)
        .sliderRange(4, 32)
        .build()
    );

    private final Setting<Boolean> diamond = sgGeneral.add(new BoolSetting.Builder()
        .name("diamond")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> ancientDebris = sgGeneral.add(new BoolSetting.Builder()
        .name("ancient-debris")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> gold = sgGeneral.add(new BoolSetting.Builder()
        .name("gold")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> iron = sgGeneral.add(new BoolSetting.Builder()
        .name("iron")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> emerald = sgGeneral.add(new BoolSetting.Builder()
        .name("emerald")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> redstone = sgGeneral.add(new BoolSetting.Builder()
        .name("redstone")
        .defaultValue(true)
        .build()
    );

    private final Set<BlockPos> foundOres = new HashSet<>();
    private int scanTimer;

    public OreHunter() {
        super(AddonTemplate.CATEGORY, "ore-hunter", "Finds nearby ores and records their positions.");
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
    }

    private boolean isTargetOre(Block block) {
        return (diamond.get() && (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE))
            || (ancientDebris.get() && block == Blocks.ANCIENT_DEBRIS)
            || (gold.get() && (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.NETHER_GOLD_ORE))
            || (iron.get() && (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE))
            || (emerald.get() && (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE))
            || (redstone.get() && (block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE));
    }
}
