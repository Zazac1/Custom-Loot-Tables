package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import net.minecraft.client.renderer.texture.NativeImage;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/** Custom Recipes' world picker, adapted for loot-table targets. */
final class LootTargetSelectScreen extends StyledScreen {
    private static final int ROW = 42;
    private static final DateTimeFormatter LAST_PLAYED =
            DateTimeFormatter.ofPattern("M/d/yy, h:mm a", Locale.US).withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final ConfigScreen source;
    private final BiFunction<String, String, Screen> selectedScreen;
    private final List<LocalWorld> worlds = new ArrayList<>();
    private EditBox search;
    private int scroll;
    private boolean draggingScrollbar;

    LootTargetSelectScreen(ConfigScreen parent) {
        this(parent, parent, (id, name) -> {
            parent.selectTargetFieldsOnly(id, name);
            return parent;
        });
    }

    @Override
    protected boolean usesVanillaBackground() { return true; }

    static LootTargetSelectScreen forSettings(Screen parent, ConfigScreen source,
                                               BiFunction<String, String, Screen> selectedScreen) {
        return new LootTargetSelectScreen(parent, source, selectedScreen);
    }

    private LootTargetSelectScreen(Screen parent, ConfigScreen source,
                                   BiFunction<String, String, Screen> selectedScreen) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.target.select"));
        this.parent = parent;
        this.source = source;
        this.selectedScreen = selectedScreen;
    }

    @Override
    protected void init() {
        scanWorlds();
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global"),
                button -> select("", new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global").getString()))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.target.global")))
                .bounds(width / 2 - 110, 26, 220, 20).build());
        search = new EditBox(font, width / 2 - 100, 52, 200, 18,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.target.search"));
        search.setHint(new net.minecraft.util.text.TranslationTextComponent("customloottables.search"));
        search.setResponder(value -> scroll = 0);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.back"), button -> onClose())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.back")))
                .bounds(width / 2 - 55, height - 28, 110, 20).build());
    }

    private void select(String id, String name) {
        minecraft.setScreen(selectedScreen.apply(id, name));
    }

    private void scanWorlds() {
        worlds.clear();
        if (source.serverManaged()) {
            if (!source.activeWorldId().trim().isEmpty()) worlds.add(new LocalWorld(source.activeWorldId(),
                    source.activeWorldName(), source.activeWorldName(),
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.target.current").getString(), null));
            return;
        }
        try {
            Path saves = minecraft.getLevelSource().getBaseDir();
            if (!Files.isDirectory(saves)) return;
            try (Stream<Path> entries = Files.list(saves)) {
                entries.filter(Files::isDirectory)
                        .filter(path -> Files.isRegularFile(path.resolve("level.dat")))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                        .forEach(path -> worlds.add(createWorld(path)));
            }
        } catch (Exception ignored) {}
    }

    private LocalWorld createWorld(Path directory) {
        String id = WorldLootTableAssignments.worldId(directory);
        String fallback = directory.getFileName().toString();
        WorldDetails details = readWorldDetails(directory, fallback);
        String name = id.equals(source.activeWorldId()) && !source.activeWorldName().trim().isEmpty()
                ? source.activeWorldName() : details.name();
        return new LocalWorld(id, name, details.lastPlayed(), details.description(), loadIcon(directory, id));
    }

    private WorldDetails readWorldDetails(Path directory, String fallback) {
        try {
            CompoundNBT data = CompressedStreamTools.readCompressed(directory.resolve("level.dat").toFile()).getCompound("Data");
            String name = data.contains("LevelName", 8) ? data.getString("LevelName") : fallback;
            long played = data.contains("LastPlayed", 4) ? data.getLong("LastPlayed") : 0L;
            int gameType = data.contains("GameType", 3) ? data.getInt("GameType") : 0;
            String mode = new net.minecraft.util.text.TranslationTextComponent(switch (gameType) {
                case 1 -> "customloottables.world.creative";
                case 2 -> "customloottables.world.adventure";
                case 3 -> "customloottables.world.spectator";
                default -> "customloottables.world.survival";
            }).getString();
            String commands = data.contains("allowCommands", 1) && data.getBoolean("allowCommands")
                    ? new net.minecraft.util.text.TranslationTextComponent("customloottables.world.commands").getString() : "";
            CompoundNBT versionData = data.contains("Version", 10) ? data.getCompound("Version") : new CompoundNBT();
            String version = versionData.contains("Name", 8) ? versionData.getString("Name") : "?";
            String lastPlayed = played > 0 ? name + " (" + LAST_PLAYED.format(Instant.ofEpochMilli(played)) + ")" : name;
            return new WorldDetails(name, lastPlayed, mode + commands
                    + new net.minecraft.util.text.TranslationTextComponent("customloottables.world.version", version).getString());
        } catch (Exception ignored) {
            return new WorldDetails(fallback, fallback, new net.minecraft.util.text.TranslationTextComponent("customloottables.world.local").getString());
        }
    }

    private WorldIcon loadIcon(Path directory, String id) {
        Path iconPath = directory.resolve("icon.png");
        if (!Files.isRegularFile(iconPath)) return null;
        try (InputStream input = Files.newInputStream(iconPath)) {
            NativeImage image = NativeImage.read(input);
            ResourceLocation texture = new ResourceLocation("customloottables", "dynamic/target_worlds/"
                    + id.replaceAll("[^a-z0-9_./-]", "_"));
            minecraft.getTextureManager().register(texture, new DynamicTexture(image));
            return new WorldIcon(texture, image.getWidth(), image.getHeight());
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<LocalWorld> visibleWorlds() {
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        return query.isEmpty() ? worlds : worlds.stream()
                .filter(world -> world.name().toLowerCase(Locale.ROOT).contains(query)).collect(java.util.stream.Collectors.toList());
    }

    private int rowsTop() { return 78; }
    private int rowsBottom() { return height - 36; }
    private int visibleRows() { return Math.max(1, (rowsBottom() - rowsTop()) / ROW); }
    private int listW() { return 320; }
    private int listX() { return width / 2 - listW() / 2; }
    private int scrollbarX() { return listX() + listW() + 4; }
    private int maxScroll() { return Math.max(0, visibleWorlds().size() - visibleRows()); }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && maxScroll() > 0 && mouseX >= scrollbarX() - 2 && mouseX < scrollbarX() + 8
                && mouseY >= rowsTop() && mouseY < rowsBottom()) {
            draggingScrollbar = true;
            updateScrollbar(mouseY);
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        List<LocalWorld> shown = visibleWorlds();
        int row = ((int) mouseY - rowsTop()) / ROW;
        if (mouseX < listX() || mouseX >= listX() + listW() || mouseY < rowsTop()
                || row < 0 || row >= visibleRows() || scroll + row >= shown.size()) return false;
        LocalWorld world = shown.get(scroll + row);
        select(world.id(), world.name());
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingScrollbar) {
            updateScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollbar(double mouseY) {
        double progress = Math.max(0.0, Math.min(1.0,
                (mouseY - rowsTop()) / Math.max(1, rowsBottom() - rowsTop() - 1)));
        scroll = (int) Math.round(progress * maxScroll());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 8, ScreenStyle.TEXT);
        List<LocalWorld> shown = visibleWorlds();
        scroll = Math.min(scroll, maxScroll());
        int rows = Math.max(0, Math.min(visibleRows(), shown.size() - scroll));
        for (int row = 0; row < rows; row++) {
            LocalWorld world = shown.get(scroll + row);
            int y = rowsTop() + row * ROW;
            boolean hovered = mouseX >= listX() && mouseX < listX() + listW()
                    && mouseY >= y && mouseY < y + ROW;
            context.fill(listX(), y, listX() + listW(), y + ROW - 1, hovered ? 0x77335A42 : 0x66101010);
            context.renderOutline(listX(), y, listW(), ROW, hovered ? 0xFFFFFFFF : 0xFF505050);
            if (world.icon() != null) context.blit(world.icon().id(), listX() + 4, y + 5, 0, 0,
                    32, 32, world.icon().width(), world.icon().height());
            else context.renderItem(new ItemStack(Items.GRASS_BLOCK), listX() + 12, y + 13);
            context.drawString(font, world.name(), listX() + 42, y + 4, ScreenStyle.TEXT, true);
            context.drawString(font, world.lastPlayed(), listX() + 42, y + 16, ScreenStyle.MUTED, false);
            context.drawString(font, world.description(), listX() + 42, y + 28, ScreenStyle.MUTED, false);
        }
        if (shown.isEmpty()) context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.target.none"), width / 2, rowsTop() + 12, ScreenStyle.MUTED);
        if (maxScroll() > 0) drawScroll(context, shown.size());
    }

    private void drawScroll(GuiGraphics context, int size) {
        int h = rowsBottom() - rowsTop();
        int thumb = Math.max(12, h * visibleRows() / Math.max(visibleRows(), size));
        int y = rowsTop() + (h - thumb) * scroll / maxScroll();
        context.fill(scrollbarX(), rowsTop(), scrollbarX() + 6, rowsBottom(), 0xFF5A5A5A);
        context.fill(scrollbarX(), y, scrollbarX() + 6, y + thumb, 0xFFAAAAAA);
        context.renderOutline(scrollbarX(), y, 6, thumb, draggingScrollbar ? 0xFFFFFFFF : 0xFFEEEEEE);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return true; }

    @com.github.bsideup.jabel.Desugar
    private record WorldIcon(ResourceLocation id, int width, int height) {}
    @com.github.bsideup.jabel.Desugar
    private record WorldDetails(String name, String lastPlayed, String description) {}
    @com.github.bsideup.jabel.Desugar
    private record LocalWorld(String id, String name, String lastPlayed, String description, WorldIcon icon) {}
}
