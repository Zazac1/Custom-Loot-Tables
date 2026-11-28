package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

import static net.minecraft.commands.Commands.literal;

/** NeoForge payload registration plus the permission-checked server editor. */
public final class ServerNetworking {
    private static final int MAX_JSON_CHARS = 1_000_000;
    private static final Gson GSON = new Gson();
    private static final Permission.HasCommandLevel MANAGE_PERMISSION =
            new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS);

    public static void initialize(IEventBus modBus) {
        modBus.addListener(ServerNetworking::registerPayloads);
        NeoForge.EVENT_BUS.addListener(ServerNetworking::registerCommands);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToServer(SaveConfigPayload.ID, SaveConfigPayload.CODEC, ServerNetworking::handleSave);
        registrar.playToServer(LootTablePreviewRequestPayload.ID, LootTablePreviewRequestPayload.CODEC,
                ServerNetworking::handlePreview);
        registrar.playToClient(OpenEditorPayload.ID, OpenEditorPayload.CODEC,
                (payload, context) -> fr.zazac1.customloottables.client.ClientInit.receiveOpenEditor(payload));
        registrar.playToClient(SaveResultPayload.ID, SaveResultPayload.CODEC,
                (payload, context) -> fr.zazac1.customloottables.client.ClientInit.receiveSaveResult(payload));
        registrar.playToClient(LootTablePreviewPayload.ID, LootTablePreviewPayload.CODEC,
                (payload, context) -> fr.zazac1.customloottables.client.ClientInit.receivePreview(payload));
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        if (event.getCommandSelection() != net.minecraft.commands.Commands.CommandSelection.DEDICATED) return;
        event.getDispatcher().register(literal("customloottables_server")
                .requires(source -> source.permissions().hasPermission(MANAGE_PERMISSION))
                .executes(context -> openEditor(context.getSource())));
    }

    public static void handleSave(SaveConfigPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!canManage(player)) {
            sendResult(player, false, "permission_denied", "You do not have permission to edit server loot tables.");
            return;
        }
        if (payload.json() == null || payload.json().length() > MAX_JSON_CHARS) {
            sendResult(player, false, "too_large", "The submitted configuration is too large.");
            return;
        }
        ModConfig config = ConfigLoader.fromJson(payload.json());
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
            sendResult(player, false, "invalid_config", problems.getFirst());
            return;
        }
        if (!ConfigLoader.saveAndInvalidate(config)) {
            sendResult(player, false, "write_failed", "The server could not write its configuration to disk.");
            return;
        }
        try {
            player.level().getServer().getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withSuppressedOutput(), "reload");
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.error("Could not reload loot tables", error);
            sendResult(player, false, "reload_failed",
                    "The configuration was saved, but loot tables could not be reloaded.");
            return;
        }
        sendResult(player, true, "ok", "Server loot tables were saved and the reload was started.");
    }

    public static void handlePreview(LootTablePreviewRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !canManage(player)
                || payload.tableId() == null || payload.tableId().length() > 512
                || Identifier.tryParse(payload.tableId()) == null
                || !canSend(player, LootTablePreviewPayload.ID)) return;
        try {
            String json = LootTablePreviewService.toJson(LootTablePreviewService.preview(payload.tableId()));
            if (json.length() <= MAX_JSON_CHARS) {
                PacketDistributor.sendToPlayer(player, new LootTablePreviewPayload(json));
            }
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not create loot-table preview for {}", payload.tableId(), error);
        }
    }

    private static int openEditor(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!canSend(player, OpenEditorPayload.ID)) {
            source.sendFailure(Component.translatable("customloottables.chat.client_required"));
            return 0;
        }
        sendEditor(player);
        source.sendSuccess(() -> Component.translatable("customloottables.chat.opening_editor"), false);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendEditor(ServerPlayer player) {
        if (!canManage(player) || !canSend(player, OpenEditorPayload.ID)) return;
        ConfigLoader.invalidate();
        EditorData data = new EditorData(ConfigLoader.copy(ConfigLoader.get()), LootTableInjector.loadedTableIds(),
                WorldLootTableAssignments.activeWorldId(), WorldLootTableAssignments.activeWorldName());
        String json = GSON.toJson(data);
        if (json.length() > MAX_JSON_CHARS) {
            player.sendSystemMessage(Component.translatable("customloottables.chat.server_send_too_large"));
        } else {
            PacketDistributor.sendToPlayer(player, new OpenEditorPayload(json));
        }
    }

    private static void sendResult(ServerPlayer player, boolean saved, String code, String message) {
        if (!canSend(player, SaveResultPayload.ID)) return;
        String safe = message == null ? "" : message;
        if (safe.length() > 1_500) safe = safe.substring(0, 1_500) + "…";
        PacketDistributor.sendToPlayer(player,
                new SaveResultPayload(GSON.toJson(new SaveResult(saved, code, safe))));
    }

    /** Vanilla clients, fake players and incomplete connections expose no usable mod channel. */
    private static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> id) {
        try {
            return player != null && player.connection != null && player.connection.hasChannel(id);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean canManage(ServerPlayer player) {
        return player.permissions().hasPermission(MANAGE_PERMISSION);
    }

    private record SaveResult(boolean saved, String code, String message) {}
    private ServerNetworking() {}
}

