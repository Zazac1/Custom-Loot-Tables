package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

/**
 * Common strict modal base used by confirmation screens.
 *
 * <p>The 1.16 rendering API differs from modern Minecraft, so the actual
 * input capture and inert-parent rendering live in {@link InertParentModalScreen}.
 * Keeping this named layer makes the confirmation contract identical across
 * supported versions without leaking clicks to the editor behind it.</p>
 */
abstract class ModalConfirmationScreen extends InertParentModalScreen {
    ModalConfirmationScreen(ITextComponent title, Screen returnScreen) {
        super(title, returnScreen);
    }
}
