package fr.zazac1.customloottables.mixin.client;

import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Registers non-interactive decorations in Screen's native rendering lifecycle. */
@Mixin(Screen.class)
public interface ScreenRenderablesAccessor {
    @Accessor("renderables")
    List<Renderable> customloottables$getRenderables();
}
