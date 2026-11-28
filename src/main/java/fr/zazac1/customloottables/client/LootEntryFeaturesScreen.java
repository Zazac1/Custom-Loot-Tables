package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.TranslationTextComponent;

/** Entry feature hub for conditions, weighted enchantments and exploration maps. */
final class LootEntryFeaturesScreen extends StyledScreen {
    private final Screen parent; private final LootEntryDefinition entry;
    LootEntryFeaturesScreen(Screen parent, LootEntryDefinition entry) { super(new TranslationTextComponent("customloottables.entry.edit")); this.parent=parent; this.entry=entry; }
    @Override protected void init() {
        int left=Math.max(12,width/2-250), w=Math.min(500,width-24);
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.conditions.entry_button", conditionCount()), b -> minecraft.setScreen(new LootConditionsEditorScreen(this,entry))).bounds(left,36,w,20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.enchantments.button"),
                b -> minecraft.setScreen(new EnchantmentEditorScreen(this, entry))).bounds(left,66,w,20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent(entry.map_generation != null && entry.map_generation.enabled
                        ? "customloottables.maps.button_active" : "customloottables.maps.button"),
                b -> minecraft.setScreen(new MapGenerationEditorScreen(this, entry))).bounds(left,96,w,20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.done"),b->onClose()).bounds(width/2-50,height-28,100,20).build());
    }
    private int conditionCount(){try{return new com.google.gson.JsonParser().parse(entry.conditions_json).getAsJsonArray().size();}catch(Exception ignored){return 0;}}
    @Override public void render(GuiGraphics c,int mx,int my,float d){super.render(c,mx,my,d);int left=Math.max(12,width/2-250);c.drawCenteredString(font,title,width/2,14,ScreenStyle.TEXT);c.drawString(font,new TranslationTextComponent("customloottables.enchantments.selected_count",entry.enchantments.size()),left,124,ScreenStyle.MUTED);}
    @Override public void onClose(){minecraft.setScreen(parent);}
}
