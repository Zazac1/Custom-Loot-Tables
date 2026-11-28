package fr.zazac1.customloottables.mixin.client;

import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Supplies registry-backed suggestions to Minecraft's native chat suggestion window. */
@Mixin(CommandSuggestions.class)
public interface ChatInputSuggestorAccessor {
    @Accessor(value = "pendingSuggestions", remap = false)
    void customLootTables$setPendingSuggestions(CompletableFuture<Suggestions> suggestions);
}


