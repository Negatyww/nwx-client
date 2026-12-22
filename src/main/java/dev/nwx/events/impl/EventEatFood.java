package dev.nwx.events.impl;

import net.minecraft.item.ItemStack;
import dev.nwx.events.Event;

public class EventEatFood extends Event {
    private final ItemStack stack;

    public EventEatFood(ItemStack stack){
        this.stack = stack;
    }

    public ItemStack getFood() {
        return stack;
    }
}
