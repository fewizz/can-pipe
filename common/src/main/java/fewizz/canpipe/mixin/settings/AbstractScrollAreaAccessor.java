package fewizz.canpipe.mixin.settings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractScrollArea.ScrollbarSettings;

@Mixin(AbstractScrollArea.class)
public interface AbstractScrollAreaAccessor {

    @Accessor("scrollbarSettings")
    ScrollbarSettings canpipe_getScrollbarSettings();

    @Accessor("scrolling")
    boolean canpipe_getScrolling();

}
