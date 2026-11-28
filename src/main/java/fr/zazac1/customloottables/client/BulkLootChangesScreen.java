package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.BulkLootStateEditor;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.registry.Registry;

/** Finds one item/enchantment across the catalogue and stages selected removals. */
final class BulkLootChangesScreen extends StyledScreen {
    private final ConfigScreen parent;
    private EditBox search;
    private boolean enchantmentMode;
    private String targetId = "";
    private List<Result> results = new ArrayList<>();
    private int scroll;

    BulkLootChangesScreen(ConfigScreen parent) {
        super(new TranslationTextComponent("customloottables.bulk.title")); this.parent = parent;
    }
    @Override protected void init() {
        int left = 12, leftWidth = Math.max(170, Math.min(310, width * 2 / 5));
        addRenderableWidget(Button.builder(new TranslationTextComponent(enchantmentMode ? "customloottables.bulk.mode_enchantment" : "customloottables.bulk.mode_item"), button -> {
            enchantmentMode = !enchantmentMode; targetId = ""; results.clear(); rebuildWidgets();
        }).bounds(left, 38, leftWidth, 20).build());
        search = new EditBox(font, left, 64, leftWidth, 20, new TranslationTextComponent(enchantmentMode ? "customloottables.bulk.search_enchantment" : "customloottables.bulk.search_item"));
        search.setMaxLength(256); search.setResponder(value -> { targetId = value.trim(); results.clear(); scroll = 0; }); addRenderableWidget(search);
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.bulk.apply"), button -> scan())
                .bounds(left, 90, leftWidth, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.bulk.restore_item"), button -> {
            if (!targetId.isEmpty()) { parent.restoreBulkTarget(kind(), targetId); scan(); }
        }).bounds(left, height - 54, leftWidth, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.save"), button -> { parent.saveFromSubmenu(); })
                .bounds(width / 2 + 4, height - 28, 150, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("gui.back"), button -> onClose())
                .bounds(width / 2 - 154, height - 28, 150, 20).build());
    }
    private String kind() { return enchantmentMode ? BulkLootStateEditor.ENCHANTMENT : BulkLootStateEditor.ITEM; }
    private List<String> suggestions() {
        String query = search == null ? targetId : search.getValue().trim().toLowerCase(Locale.ROOT);
        return (enchantmentMode ? Registry.ENCHANTMENT.keySet() : Registry.ITEM.keySet()).stream().map(Object::toString)
                .filter(id -> query.isEmpty() || id.toLowerCase(Locale.ROOT).contains(query)).sorted().limit(12).collect(Collectors.toList());
    }
    private void scan() {
        targetId = search.getValue().trim(); results.clear();
        if (targetId.isEmpty()) return;
        List<String> excluded = parent.bulkExcludedTableIds(kind(), targetId);
        for (String tableId : parent.catalogTableIds()) {
            LootTablePreview preview = LootTablePreviewService.preview(tableId);
            if (!preview.available() || !matches(preview)) continue;
            results.add(new Result(tableId, preview, !excluded.contains(tableId)));
        }
        results.sort(java.util.Comparator.comparing(Result::tableId)); scroll = 0;
    }
    private boolean matches(LootTablePreview preview) {
        if (!enchantmentMode) return preview.entries().stream().anyMatch(entry -> targetId.equals(entry.itemId()));
        return preview.entries().stream().anyMatch(entry -> entry.enchantmentFunctions().stream().anyMatch(rule -> rule.contains(targetId)));
    }
    private LootTableDefinition base(Result result) {
        LootTableDefinition table = new LootTableDefinition(); table.id = result.tableId; table.mode = "replace"; table.type = result.preview.type();
        for (LootTablePreview.Pool source : result.preview.pools()) {
            LootPoolDefinition pool = new LootPoolDefinition(); pool.rolls_json = source.rolls(); pool.bonus_rolls_json = source.bonusRolls(); pool.conditions_json = source.conditionsJson(); pool.functions_json = source.functionsJson(); pool.raw_json = source.rawJson();
            for (LootTablePreview.Entry sourceEntry : source.entries()) {
                LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = sourceEntry.itemId(); entry.weight = sourceEntry.weight(); entry.min_count = sourceEntry.minCount(); entry.max_count = sourceEntry.maxCount(); entry.entry_type = sourceEntry.entryType(); entry.raw_json = sourceEntry.rawJson(); entry.conditions_json = sourceEntry.conditionsJson(); entry.functions_json = sourceEntry.functionsJson(); entry.source_reference = sourceEntry.sourceReference(); entry.detected_enchantment_functions.addAll(sourceEntry.enchantmentFunctions()); pool.entries.add(entry);
            }
            table.pools.add(pool);
        }
        return table;
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta); context.drawCenteredString(font, title, width / 2, 14, ScreenStyle.TEXT);
        int leftWidth = Math.max(170, Math.min(310, width * 2 / 5));
        List<String> suggestions = suggestions(); int y = 118;
        for (String id : suggestions) { boolean hovered = mouseX >= 12 && mouseX < 12 + leftWidth && mouseY >= y && mouseY < y + 18; context.fill(12,y,12+leftWidth,y+17,hovered?0x66335588:0x44000000); context.drawString(font, id, 16,y+5,ScreenStyle.TEXT); y+=18; }
        int right = 24 + leftWidth, rightWidth = width - right - 12; y = 42;
        context.drawString(font, new TranslationTextComponent("customloottables.bulk.matches", results.size()), right, 28, 0xFF8FC7E8);
        for (int i=scroll; i<Math.min(results.size(),scroll+Math.max(1,(height-84)/22)); i++) { Result result=results.get(i); boolean excluded=!result.included; context.fill(right,y,right+rightWidth,y+20,excluded?0x55330000:0x55335533); context.drawString(font,(excluded?"✕ ":"✓ ")+result.tableId,right+5,y+6,excluded?ScreenStyle.RED:ScreenStyle.GREEN); y+=22; }
    }
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button) {
        if (super.mouseClicked(mouseX,mouseY,button)) return true;
        int leftWidth=Math.max(170,Math.min(310,width*2/5)); int row=((int)mouseY-118)/18; List<String> suggestions=suggestions();
        if(mouseX>=12&&mouseX<12+leftWidth&&mouseY>=118&&row>=0&&row<suggestions.size()){ search.setValue(suggestions.get(row)); targetId=suggestions.get(row); scan(); return true; }
        int right=24+leftWidth; int resultRow=((int)mouseY-42)/22+scroll;
        if(mouseX>=right&&mouseY>=42&&resultRow>=0&&resultRow<results.size()){ Result result=results.get(resultRow); parent.setBulkIncluded(result.tableId,kind(),targetId,!result.included,base(result)); scan(); return true; }
        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){ scroll=Math.max(0,Math.min(Math.max(0,results.size()-1),scroll-(int)Math.signum(amount))); return true; }
    @Override public void onClose(){ minecraft.setScreen(parent); }
    @com.github.bsideup.jabel.Desugar private record Result(String tableId,LootTablePreview preview,boolean included) { }
}
