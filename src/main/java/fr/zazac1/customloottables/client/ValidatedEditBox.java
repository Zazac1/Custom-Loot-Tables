package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import net.minecraft.client.gui.FontRenderer;
import fr.zazac1.customloottables.client.compat.EditBox;
import net.minecraft.util.text.ITextComponent;

import java.util.function.Predicate;

/** 26.2 replacement for the removed EditBox text-predicate API. */
final class ValidatedEditBox extends EditBox {
    private final Predicate<String> predicate;
    private boolean initialized;

    ValidatedEditBox(FontRenderer font, int x, int y, int width, int height,
                     ITextComponent message, Predicate<String> predicate) {
        super(font, x, y, width, height, message);
        this.predicate = predicate;
        this.initialized = true;
    }

    @Override
    public void setValue(String value) {
        if (!initialized || predicate.test(value)) super.setValue(value);
    }

    @Override
    public void insertText(String value) {
        String before = getValue();
        int cursor = getCursorPosition();
        int highlight = getHighlighted().length();
        super.insertText(value);
        if (!predicate.test(getValue())) {
            super.setValue(before);
            setCursorPosition(Math.min(cursor, before.length()));
            setHighlightPos(Math.max(0, Math.min(before.length(), cursor - highlight)));
        }
    }
}
