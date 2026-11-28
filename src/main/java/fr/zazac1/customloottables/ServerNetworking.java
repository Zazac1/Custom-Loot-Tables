package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;

import java.util.List;

import static net.minecraft.command.Commands.literal;

/** Permission-checked dedicated-server editor and preview endpoints. */
public final class ServerNetworking {
    private static final int MAX_JSON_CHARS = 1_000_000;
    private static final Gson GSON = new Gson();

    public static void initialize() {
        ModNetworking.initialize();
        MinecraftForge.EVENT_BUS.addListener(ServerNetworking::registerCommands);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("customloottables_server")
                .requires(source -> source.getServer().isDedicatedServer() && source.hasPermission(2))
                .executes(context -> openEditor(context.getSource())));
    }

    static void handleSave(ServerPlayerEntity player, String json) {
        if (player == null) return;
        if (!player.hasPermissions(2)) {
            sendResult(player, false, "permission_denied", "You do not have permission to edit server loot tables.");
            return;
        }
        if (json == null || json.length() > MAX_JSON_CHARS) {
            sendResult(player, false, "too_large", "The submitted configuration is too large.");
            return;
        }
        ModConfig config = ConfigLoader.fromJson(json);
        if (config == null) {
            sendResult(player, false, "invalid_config", "The submitted configuration is invalid.");
            return;
        }
        List<String> problems;
        try {
            problems = ConfigLoader.validate(config);
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.error("Could not validate a proposed server configuration", error);
            sendResult(player, false, "validation_failed", "The server could not validate this configuration.");
            return;
        }
        if (!problems.isEmpty()) {
            sendResult(player, false, "invalid_config", problems.get(0));
            return;
        }
        if (!ConfigLoader.saveAndInvalidate(config)) {
            sendResult(player, false, "write_failed", "The server could not write its configuration to disk.");
            return;
        }
        try {
            player.server.getCommands().performCommand(
                    player.createCommandSourceStack().withSuppressedOutput(), "reload");
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.error("Could not reload loot tables", error);
            sendResult(player, false, "reload_failed",
                    "The configuration was saved, but loot tables could not be reloaded.");
            return;
        }
        sendResult(player, true, "ok", "Server loot tables were saved and the reload was started.");
    }

    static void handlePreview(ServerPlayerEntity player, String tableId) {
        if (player == null || !player.hasPermissions(2) || tableId == null || tableId.length() > 512
                || ResourceLocation.tryParse(tableId) == null || !ModNetworking.canSend(player)) return;
        try {
            String json = LootTablePreviewService.toJson(LootTablePreviewService.preview(tableId));
            if (json.length() <= MAX_JSON_CHARS) ModNetworking.sendPreview(player, json);
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not create loot-table preview for {}", tableId, error);
        }
    }

    private static int openEditor(CommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrException();
        if (!ModNetworking.canSend(player)) {
            source.sendFailure(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.client_required"));
            return 0;
        }
        sendEditor(player);
        source.sendSuccess(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.opening_editor"), false);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendEditor(ServerPlayerEntity player) {
        if (!player.hasPermissions(2) || !ModNetworking.canSend(player)) return;
        ConfigLoader.invalidate();
        EditorData data = new EditorData(ConfigLoader.copy(ConfigLoader.get()), LootTableInjector.loadedTableIds(),
                WorldLootTableAssignments.activeWorldId(), WorldLootTableAssignments.activeWorldName());
        String json = GSON.toJson(data);
        if (json.length() > MAX_JSON_CHARS) {
            player.displayClientMessage(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.server_send_too_large"), false);
        } else {
            ModNetworking.sendOpenEditor(player, json);
        }
    }

    private static void sendResult(ServerPlayerEntity player, boolean saved, String code, String message) {
        if (!ModNetworking.canSend(player)) return;
        String safe = message == null ? "" : message;
        if (safe.length() > 1_500) safe = safe.substring(0, 1_500) + "…";
        ModNetworking.sendSaveResult(player, GSON.toJson(new SaveResult(saved, code, safe)));
    }

    @com.github.bsideup.jabel.Desugar

    private record SaveResult(boolean saved, String code, String message) {}
    private ServerNetworking() {}
}
