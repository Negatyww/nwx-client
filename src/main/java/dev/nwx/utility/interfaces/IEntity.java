package dev.nwx.utility.interfaces;

import net.minecraft.util.math.BlockPos;
import dev.nwx.features.modules.render.Trails;

import java.util.List;

public interface IEntity {
    List<Trails.Trail> getTrails();

    BlockPos nwx$getVelocityBP();
}
