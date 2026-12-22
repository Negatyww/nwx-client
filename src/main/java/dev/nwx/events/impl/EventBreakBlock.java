package dev.nwx.events.impl;

import net.minecraft.util.math.BlockPos;
import dev.nwx.events.Event;

public class EventBreakBlock extends Event {
    private BlockPos bp;

    public EventBreakBlock(BlockPos bp) {
        this.bp = bp;
    }

    public BlockPos getPos() {
        return bp;
    }
}
