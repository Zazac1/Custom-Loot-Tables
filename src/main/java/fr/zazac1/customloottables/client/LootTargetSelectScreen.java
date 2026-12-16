package fr.zazac1.customloottables.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    private String visibleWorldsCacheQuery;
    private List<LocalWorld> visibleWorldsCache = List.of();

    LootTargetSelectScreen(ConfigScreen parent) {
        this(parent, parent, (id, name) -> {
            parent.selectTargetFieldsOnly(id, name);
            return parent;
        });
    }

    static LootTargetSelectScreen forSettings(Screen parent, ConfigScreen source,
                                               BiFunction<String, String, Screen> selectedScreen) {
        return new LootTargetSelectScreen(parent, source, selectedScreen);
    }

    private LootTargetSelectScreen(Screen parent, ConfigScreen source,
                                   BiFunction<String, String, Screen> selectedScreen) {
        super(Component.translatable("customloottables.target.select"));
        this.parent = parent;
        this.source = source;
        this.selectedScreen = selectedScreen;
    }

    @Override
    protected void init() {
        // A resize or return from another screen cancels the previous mouse capture.
        draggingScrollbar = false;
        scanWorlds();
        addRenderableWidget(Button.builder(Component.translatable("customloottables.target.global"),
                button -> select("", Component.translatable("customloottables.target.global").getString()))
                .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.target.global")))
                 .bounds(width / 2 - 110, 26, 220, 20).build());
        search = new EditBox(font, width / 2 - 100, 52, 200, 18,
                Component.translatable("customloottables.target.search"));
        search .setHint(Component.translatable("customloottables.search"));
        search .setResponder(value -> { scroll = 0; visibleWorldsCacheQuery = null; });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.back"), button -> onClose())
                .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.back")))
                 .bounds(width / 2 - 55, height - 28, 110, 20).build());
    }

    private void select(String id, String name) {
        minecraft.gui.setScreen(selectedScreen.apply(id, name));
    }

    private void scanWorlds() {
        worlds.clear();
        if (source.serverManaged()) {
            if (!source.activeWorldId().isBlank()) worlds.add(new LocalWorld(source.activeWorldId(),
                    source.activeWorldName(), source.activeWorldName(),
                    Component.translatable("customloottables.target.current").getString(), null));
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
        String name = id.equals(source.activeWorldId()) && !source.activeWorldName().isBlank()
                ? source.activeWorldName() : details.name();
        return new LocalWorld(id, name, details.lastPlayed(), details.description(), loadIcon(directory, id));
    }

    private WorldDetails readWorldDetails(Path directory, String fallback) {
        try {
            CompoundTag data = NbtIo.readCompressed(directory.resolve("level.dat"),
                    NbtAccounter.create(104857600L)).getCompoundOrEmpty("Data");
            String name = data.getStringOr("LevelName", fallback);
            long played = data.getLongOr("LastPlayed", 0L);
            int gameType = data.getIntOr("GameType", 0);
            String mode = Component.translatable(switch (gameType) {
                case 1 -> "customloottables.world.creative";
                case 2 -> "customloottables.world.adventure";
                case 3 -> "customloottables.world.spectator";
                default -> "customloottables.world.survival";
            }).getString();
            String commands = data.getBooleanOr("allowCommands", false)
                    ? Component.translatable("customloottables.world.commands").getString() : "";
            CompoundTag versionData = data.getCompoundOrEmpty("Version");
            String version = versionData.getStringOr("Name", "?");
            String lastPlayed = played > 0 ? name + " (" + LAST_PLAYED.format(Instant.ofEpochMilli(played)) + ")" : name;
            return new WorldDetails(name, lastPlayed, mode + commands
                    + Component.translatable("customloottables.world.version", version).getString());
        } catch (Exception ignored) {
            return new WorldDetails(fallback, fallback, Component.translatable("customloottables.world.local").getString());
        }
    }

    private WorldIcon loadIcon(Path directory, String id) {
        Path iconPath = directory.resolve("icon.png");
        if (!Files.isRegularFile(iconPath)) return null;
        try (InputStream input = Files.newInputStream(iconPath); NativeImage image = NativeImage.read(input)) {
            Identifier texture = Identifier.fromNamespaceAndPath("customloottables", "dynamic/target_worlds/"
                    + id.replaceAll("[^a-z0-9_./-]", "_"));
            minecraft.getTextureManager().registerProvider(texture, new ExternalTextureProvider(TextureResources.from2dImage(texture::toString, image)));
            return new WorldIcon(texture, image.getWidth(), image.getHeight());
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<LocalWorld> visibleWorlds() {
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.equals(visibleWorldsCacheQuery)) return visibleWorldsCache;
        visibleWorldsCache = query.isEmpty() ? List.copyOf(worlds) : worlds.stream()
                .filter(world -> world.name().toLowerCase(Locale.ROOT).contains(query)).toList();
        visibleWorldsCacheQuery = query;
        return visibleWorldsCache;
    }

    private int rowsTop() { return 78; }
    private int rowsBottom() { return height - 36; }
    private int visibleRows() { return Math.max(1, (rowsBottom() - rowsTop()) / ROW); }
    private int listW() { return 320; }
    private int listX() { return width / 2 - listW() / 2; }
    private int scrollbarX() { return listX() + listW() + 4; }
    private int maxScroll() { return Math.max(0, visibleWorlds().size() - visibleRows()); }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == 0) {
            setDragging(false);
            draggingScrollbar = false;
        }
        if (button == 0 && maxScroll() > 0 && mouseX >= scrollbarX() - 2 && mouseX < scrollbarX() + 8
                && mouseY >= rowsTop() && mouseY < rowsBottom()) {
            draggingScrollbar = true;
            setFocused(null);
            setDragging(true);
            updateScrollbar(mouseY);
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (button != 0) return false;
        List<LocalWorld> shown = visibleWorlds();
        int row = ((int) mouseY - rowsTop()) / ROW;
        if (mouseX < listX() || mouseX >= listX() + listW() || mouseY < rowsTop()
                || row < 0 || row >= visibleRows() || scroll + row >= shown.size()) return false;
        LocalWorld world = shown.get(scroll + row);
        select(world.id(), world.name());
        return true;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button != 0 && (draggingScrollbar)) return false;
        if (button == 0 && draggingScrollbar) {
            updateScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() != 0 && (draggingScrollbar)) return false;
        if (event.button() != 0) return super.mouseReleased(event);
        boolean captured = draggingScrollbar;
        draggingScrollbar = false;
        boolean released = super.mouseReleased(event);
        return captured || released;
    }

    private void updateScrollbar(double mouseY) {
        double progress = Math.max(0.0, Math.min(1.0,
                (mouseY - rowsTop()) / Math.max(1, rowsBottom() - rowsTop() - 1)));
        scroll = (int) Math.round(progress * maxScroll());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        context .centeredText(font, title, width / 2, 8, ScreenStyle.TEXT);
        List<LocalWorld> shown = visibleWorlds();
        scroll = Math.min(scroll, maxScroll());
        int rows = Math.max(0, Math.min(visibleRows(), shown.size() - scroll));
        for (int row = 0; row < rows; row++) {
            LocalWorld world = shown.get(scroll + row);
            int y = rowsTop() + row * ROW;
            boolean hovered = mouseX >= listX() && mouseX < listX() + listW()
                    && mouseY >= y && mouseY < y + ROW;
            context.fill(listX(), y, listX() + listW(), y + ROW - 1, hovered ? 0x77335A42 : 0x66101010);
            context.outline(listX(), y, listW(), ROW, hovered ? 0xFFFFFFFF : 0xFF505050);
            if (world.icon() != null) context.blit(world.icon().id(), listX() + 4, y + 5,
                    listX() + 36, y + 37, 0.0F, 1.0F, 0.0F, 1.0F);
            else context.item(ClientLootStacks.stack(Items.GRASS_BLOCK), listX() + 12, y + 13);
            context.text(font, world.name(), listX() + 42, y + 4, ScreenStyle.TEXT, true);
            context.text(font, world.lastPlayed(), listX() + 42, y + 16, ScreenStyle.MUTED, false);
            context.text(font, world.description(), listX() + 42, y + 28, ScreenStyle.MUTED, false);
        }
        if (shown.isEmpty()) context.centeredText(font,
                Component.translatable("customloottables.target.none"), width / 2, rowsTop() + 12, ScreenStyle.MUTED);
        if (maxScroll() > 0) drawScroll(context, shown.size());
    }

    private void drawScroll(GuiGraphicsExtractor context, int size) {
        int h = rowsBottom() - rowsTop();
        int thumb = Math.max(12, h * visibleRows() / Math.max(visibleRows(), size));
        int y = rowsTop() + (h - thumb) * scroll / maxScroll();
        context.fill(scrollbarX(), rowsTop(), scrollbarX() + 6, rowsBottom(), 0xFF5A5A5A);
        context.fill(scrollbarX(), y, scrollbarX() + 6, y + thumb, 0xFFAAAAAA);
        context.outline(scrollbarX(), y, 6, thumb, draggingScrollbar ? 0xFFFFFFFF : 0xFFEEEEEE);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return true; }

    private record WorldIcon(Identifier id, int width, int height) {}
    private record WorldDetails(String name, String lastPlayed, String description) {}
    private record LocalWorld(String id, String name, String lastPlayed, String description, WorldIcon icon) {}
}

