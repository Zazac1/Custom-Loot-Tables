package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;

import static net.minecraft.commands.Commands.literal;

public final class ServerNetworking {
    private static final int MAX_JSON_CHARS = 1_000_000;
    private static final Gson GSON = new Gson();

    public static void initialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            if (environment.includeDedicated) {
                dispatcher.register(literal("customloottables_server")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> openEditor(context.getSource())));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(SaveConfigPayload.ID,
                (server, player, handler, buffer, responseSender) -> {
            String json = buffer.readUtf(MAX_JSON_CHARS);
            server.execute(() -> {
            if (!player.hasPermissions(2)) {
                sendResult(player, false, "permission_denied",
                        "You do not have permission to edit server loot tables.");
                return;
            }
            if (json.length() > MAX_JSON_CHARS) {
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
                sendResult(player, false, "validation_failed",
                        "The server could not validate this configuration.");
                return;
            }
            if (!problems.isEmpty()) {
                sendResult(player, false, "invalid_config", problems.get(0));
                return;
            }
            if (!ConfigLoader.saveAndInvalidate(config)) {
                sendResult(player, false, "write_failed",
                        "The server could not write its configuration to disk.");
                return;
            }
            try {
                server.getCommands().performPrefixedCommand(
                        player.createCommandSourceStack().withSuppressedOutput(), "reload");
            } catch (RuntimeException error) {
                CustomLootTablesMod.LOGGER.error("Could not reload loot tables", error);
                sendResult(player, false, "reload_failed",
                        "The configuration was saved, but loot tables could not be reloaded.");
                return;
            }
            sendResult(player, true, "ok", "Server loot tables were saved and the reload was started.");
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(LootTablePreviewRequestPayload.ID,
                (server, player, handler, buffer, responseSender) -> {
            String tableId = buffer.readUtf(512);
            server.execute(() -> {
            if (!player.hasPermissions(2)
                    || !canSend(player, LootTablePreviewPayload.ID)) return;
            try {
                LootTablePreview preview = LootTablePreviewService.preview(tableId);
                String json = LootTablePreviewService.toJson(preview);
                if (json.length() <= MAX_JSON_CHARS) {
                    sendString(player, LootTablePreviewPayload.ID, json, MAX_JSON_CHARS);
                }
            } catch (RuntimeException error) {
                CustomLootTablesMod.LOGGER.warn("Could not create loot-table preview for {}",
                        tableId, error);
            }
            });
        });
    }

    private static int openEditor(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!canSend(player, OpenEditorPayload.ID)) {
            source.sendFailure(Component.translatable("customloottables.chat.client_required"));
            return 0;
        }
        source.getServer().execute(() -> sendEditor(player));
        source.sendSuccess(() -> Component.translatable("customloottables.chat.opening_editor"), false);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendEditor(ServerPlayer player) {
        if (!player.hasPermissions(2) || !canSend(player, OpenEditorPayload.ID)) return;
        ConfigLoader.invalidate();
        EditorData data = new EditorData(ConfigLoader.copy(ConfigLoader.get()), LootTableInjector.loadedTableIds(),
                WorldLootTableAssignments.activeWorldId(), WorldLootTableAssignments.activeWorldName());
        String json = GSON.toJson(data);
        if (json.length() > MAX_JSON_CHARS) {
            player.displayClientMessage(Component.translatable("customloottables.chat.server_send_too_large"), false);
        } else {
            sendString(player, OpenEditorPayload.ID, json, MAX_JSON_CHARS);
        }
    }

    private static void sendResult(ServerPlayer player, boolean saved, String code, String message) {
        if (!canSend(player, SaveResultPayload.ID)) return;
        String safeMessage = message == null ? "" : message;
        if (safeMessage.length() > 1_500) safeMessage = safeMessage.substring(0, 1_500) + "…";
        sendString(player, SaveResultPayload.ID,
                GSON.toJson(new SaveResult(saved, code, safeMessage)), 2048);
    }

    private static void sendString(ServerPlayer player, ResourceLocation channel, String value, int maxLength) {
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeUtf(value, maxLength);
        ServerPlayNetworking.send(player, channel, buffer);
    }

    private static boolean canSend(ServerPlayer player, ResourceLocation channel) {
        if (player == null) return false;
        try {
            return ServerPlayNetworking.canSend(player, channel);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private record SaveResult(boolean saved, String code, String message) {}

    private ServerNetworking() {}
}
