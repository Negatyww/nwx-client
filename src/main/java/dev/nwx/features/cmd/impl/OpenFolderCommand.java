package dev.nwx.features.cmd.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.command.CommandSource;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;
import dev.nwx.features.cmd.Command;


import static com.mojang.brigadier.Command.SINGLE_SUCCESS;

public class OpenFolderCommand extends Command {
    public OpenFolderCommand() {
        super("openfolder", "folder");
    }

    @Override
    public void executeBuild(@NotNull LiteralArgumentBuilder<CommandSource> builder) {
        builder.executes(context -> {
            Util.getOperatingSystem().open(dev.nwx.core.manager.client.ConfigManager.CONFIGS_FOLDER);
            return SINGLE_SUCCESS;
        });
    }
}
