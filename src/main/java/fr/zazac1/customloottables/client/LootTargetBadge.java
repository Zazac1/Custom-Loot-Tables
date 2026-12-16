package fr.zazac1.customloottables.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Persistent target marker, matching the one used by Custom Recipes. */
final class LootTargetBadge {
    private static final Map<String, WorldIcon> WORLD_ICONS = new HashMap<>();
    private static final Set<String> MISSING_WORLD_ICONS = new HashSet<>();

    static void draw(GuiGraphicsExtractor context, Minecraft minecraft, ConfigScreen screen, String label) {
        draw(context, minecraft, screen, label, screen.isGlobalTarget());
    }

    static void draw(GuiGraphicsExtractor context, Minecraft minecraft, ConfigScreen screen, String label,
                     boolean globalTarget) {
        int x = 9;
        int y = 3;
        context.fill(x - 1, y - 1, x + 25, y + 25, 0xFF505050);
        if (globalTarget) {
            CustomLootTableSprites.drawWorldGlobe(context, x + 4, y + 4, 16, 16);
        } else {
            WorldIcon icon = worldIcon(minecraft, screen.targetWorldId());
            if (icon != null) {
                context.blit(icon.id(), x, y, x + 24, y + 24, 0.0F, 1.0F, 0.0F, 1.0F);
            } else {
                context.item(ClientLootStacks.stack(Items.GRASS_BLOCK), x + 4, y + 4);
            }
        }
        context.text(minecraft.font, label, x + 31, y + 8, 0xFFFFFFFF, true);
    }

    private static WorldIcon worldIcon(Minecraft minecraft, String targetId) {
        if (minecraft == null || targetId == null || MISSING_WORLD_ICONS.contains(targetId)) return null;
        WorldIcon cached = WORLD_ICONS.get(targetId);
        if (cached != null) return cached;
        try {
            Path saves = minecraft.getLevelSource().getBaseDir();
            Path directory;
            try (Stream<Path> paths = Files.list(saves)) {
                directory = paths.filter(Files::isDirectory)
                        .filter(path -> targetId.equals(WorldLootTableAssignments.worldId(path)))
                        .findFirst().orElse(null);
            }
            if (directory == null || !Files.isRegularFile(directory.resolve("icon.png"))) return missing(targetId);
            try (InputStream input = Files.newInputStream(directory.resolve("icon.png")); NativeImage image = NativeImage.read(input)) {
                Identifier id = Identifier.fromNamespaceAndPath("customloottables", "dynamic/world_icons/"
                        + targetId.replaceAll("[^a-z0-9_./-]", "_"));
                minecraft.getTextureManager().registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(id::toString, image)));
                WorldIcon icon = new WorldIcon(id, image.getWidth(), image.getHeight());
                WORLD_ICONS.put(targetId, icon);
                return icon;
            }
        } catch (Exception ignored) {
            return missing(targetId);
        }
    }

    private static WorldIcon missing(String id) {
        MISSING_WORLD_ICONS.add(id);
        return null;
    }

    private record WorldIcon(Identifier id, int width, int height) {}
    private LootTargetBadge() {}
}

