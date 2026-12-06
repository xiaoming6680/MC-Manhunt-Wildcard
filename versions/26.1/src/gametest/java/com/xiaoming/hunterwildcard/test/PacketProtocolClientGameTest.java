package com.xiaoming.hunterwildcard.test;

import com.xiaoming.hunterwildcard.config.ModConfig;
import com.xiaoming.hunterwildcard.client.ClientGameStatus;
import com.xiaoming.hunterwildcard.client.ui.ConfigDraft;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.game.GameState;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets.*;
import com.xiaoming.hunterwildcard.config.RulePresets;
import com.xiaoming.hunterwildcard.network.LobbyActionPayload;
import com.xiaoming.hunterwildcard.network.LobbyStatePayload;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import java.util.List;
import java.util.Set;

/** Exercises the real Fabric-patched packet decoder; local integrated-server sends can bypass it. */
public final class PacketProtocolClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (TestOnly.skip("HW_NETWORK_TEST_ONLY", "HW_UI_TEST_ONLY")) {
            return;
        }
        ConfigSnapshot base = ConfigSnapshot.from(new ModConfig());
        ModConfig changed = base.toConfig();
        changed.environmentKillsEnabled = !changed.environmentKillsEnabled;
        changed.targetDimension = "minecraft:the_nether";
        changed.targetItemId = "minecraft:ender_pearl";
        changed.targetX = -12345;
        changed.blazeRodChanceEnabled = true;
        changed.blazeRodChancePercent = 87;
        changed.enabledWildcards.put("backrooms", false);
        changed.adaptiveWildcardDraw = false;
        changed.rubberBandFarSpeedLevel = 7;
        changed.exposureScanSeconds = 45;
        changed.encounterCards = false;
        changed.encounterTriggerBlocks = 12;
        ConfigSnapshot edited = ConfigSnapshot.from(changed);
        ModConfig received = edited.toConfig();
        check(!received.adaptiveWildcardDraw && !received.encounterCards && received.rubberBandFarSpeedLevel == 7
                        && received.exposureScanSeconds == 45 && received.encounterTriggerBlocks == 12,
                "Card settings travel in the config snapshot");
        ModConfig wide = new ModConfig();
        wide.encounterTriggerBlocks = 200;
        wide.validate();
        check(wide.encounterTriggerBlocks == wide.encounterJoinRadiusBlocks,
                "The trigger distance is kept within the join radius: " + wide.encounterTriggerBlocks);
        for (ConfigSnapshot config : List.of(base, edited)) {
            roundTripS2C(new SyncConfigPayload(GameState.WAITING, 2, 3, "地动山摇", "HUNTER",
                    true, false, 17, 0, 120, true, false, config, 754));
            roundTrip(UpdateConfigPayload.CODEC, new UpdateConfigPayload(config, base, 123456789L));
        }
        roundTripS2C(new OperationResultPayload(true, "hunterwildcard.msg.config.saved", 123456789L));
        roundTripS2C(new OperationResultPayload(false, "hunterwildcard.ui.save.conflict", 987654321L));
        roundTripS2C(new WorldTiltPayload(true, 60, 0.7, -0.3));
        roundTripS2C(new DeathSpectatePayload(true, "Teammate", 2));
        roundTripS2C(new DeathSpectatePayload(false, "", 0));
        roundTripS2C(new com.xiaoming.hunterwildcard.network.CardHintsPayload(List.of(
                new com.xiaoming.hunterwildcard.network.CardHintsPayload.Mark(com.xiaoming.hunterwildcard.network.CardHintsPayload.ROUTE,
                        "minecraft:the_nether", -120, 340, "Runner")), "hunterwildcard.hud.card_task.blaze_rods12"));
        roundTripS2C(com.xiaoming.hunterwildcard.network.CardHintsPayload.EMPTY);
        roundTrip(CycleDeathSpectatePayload.CODEC, new CycleDeathSpectatePayload(true));
        roundTrip(GameActionPayload.CODEC, new GameActionPayload(GameAction.OPEN_LOBBY));
        java.util.UUID host = java.util.UUID.randomUUID();
        roundTripS2C(new LobbyStatePayload(true, "", host, 2, 3, List.of(
                new LobbyStatePayload.Member(host, "QIAN996", "hunter", true, true, 1, List.of("backrooms", "world_tilt"), List.of(2, -1, 3, 1, -1)),
                new LobbyStatePayload.Member(java.util.UUID.randomUUID(), "Runner", "none", false, false, -1, List.of(), LobbyStatePayload.NO_PARAMS)),
                RulePresets.KEEP, List.of("backrooms"), List.of(-1, 0, 3, -1, 2), "hunterwildcard.msg.lobby.host_changed\u001fQIAN996"));
        roundTripS2C(LobbyStatePayload.closed("hunterwildcard.msg.lobby.closed.cancelled"));
        roundTrip(LobbyActionPayload.CODEC, new LobbyActionPayload(LobbyActionPayload.Kind.ASSIGN, 0, "runner", host));
        roundTrip(LobbyActionPayload.CODEC, new LobbyActionPayload(LobbyActionPayload.Kind.VOTE_PARAM, "pace", -1));

        // Old channels must never select the new codecs, even if an old peer sends without canSend().
        for (String name : List.of("sync_config", "operation_result", "world_tilt", "v2/sync_config", "v2/update_config")) {
            RegistryFriendlyByteBuf buffer = buffer();
            try {
                Identifier legacyId = Identifier.fromNamespaceAndPath("hunterwildcard", name);
                buffer.writeIdentifier(legacyId);
                buffer.writeZero(355);
                CustomPacketPayload payload = ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC.decode(buffer).payload();
                check(payload instanceof DiscardedPayload, "Legacy packet entered a current decoder: " + name);
                check(payload.type().id().equals(legacyId), "Legacy channel identity changed");
                check(!buffer.isReadable(), "Legacy packet bytes were left unread");
            } finally {
                buffer.release();
            }
        }

        for (Identifier required : List.of(HunterWildcardPackets.C2S_REQUEST_CONFIG.id(),
                HunterWildcardPackets.S2C_SYNC_CONFIG.id())) {
            check(HunterWildcardPackets.hasIncompatibleProtocol(Set.of(Identifier.fromNamespaceAndPath("hunterwildcard", "sync_config")), required),
                    "Old protocol must report mismatch");
            check(!HunterWildcardPackets.hasIncompatibleProtocol(Set.of(required), required), "Matching peer rejected");
            check(!HunterWildcardPackets.hasIncompatibleProtocol(Set.of(Identifier.fromNamespaceAndPath("othermod", "test")), required),
                    "A peer without this mod is not a protocol mismatch");
            check(HunterWildcardPackets.hasIncompatibleProtocol(Set.of(Identifier.fromNamespaceAndPath("hunterwildcard", "v999/test")), required),
                    "Future incompatible protocol must report mismatch");
        }

        // Also exercise channel negotiation, config delivery and a real save acknowledgement.
        try (TestSingleplayerContext world = context.worldBuilder()
                .adjustSettings(creator -> creator.setAllowCommands(true)).create()) {
            context.waitTicks(10);
            context.runOnClient(client -> {
                check(ClientGameStatus.hasSync(), "Compatible connection did not receive initial config");
                check(ClientPlayNetworking.canSend(HunterWildcardPackets.C2S_UPDATE_CONFIG), "Save channel not negotiated");
                ConfigSnapshot current = ClientGameStatus.latest().config();
                ModConfig update = current.toConfig();
                update.preparingSeconds = 37;
                update.blazeRodChanceEnabled = true;
                update.blazeRodChancePercent = 87;
                ConfigSnapshot submitted = ConfigSnapshot.from(update);
                ClientPlayNetworking.send(new UpdateConfigPayload(submitted, current, ConfigDraft.submit(submitted)));
            });
            context.waitTicks(15);
            world.getServer().runOnServer(server -> check(GameManager.getInstance().getConfig().preparingSeconds == 37,
                    "Server did not apply the config update"));
            context.runOnClient(client -> {
                check(ConfigDraft.pendingId == 0 && !ConfigDraft.failed, "Save acknowledgement was not accepted");
                check(ClientGameStatus.latest().config().preparingSeconds() == 37, "Updated config did not return to client");
                check(ClientGameStatus.latest().config().blazeRodChanceEnabled() && ClientGameStatus.latest().config().blazeRodChancePercent() == 87, "Blaze probability returns in saved config");
            });
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(client -> {
                client.options.guiScale().set(3);
                client.setScreen(com.xiaoming.hunterwildcard.client.console.ConsoleScreen.open());
            });
            context.waitTicks(10);
            context.runOnClient(client -> ((com.xiaoming.hunterwildcard.client.console.ConsoleScreen) client.screen).showTab("rules"));
            context.waitTicks(30);
            context.takeScreenshot("blaze-drop-config");
            context.runOnClient(client -> client.setScreen(null));
            world.getServer().runOnServer(server -> BlazeRodAssertions.run(server.getPlayerList().getPlayers().getFirst()));
            context.runOnClient(client -> client.setScreen(com.xiaoming.hunterwildcard.client.console.ConsoleScreen.open()));
            context.waitTicks(10);
            context.runOnClient(client -> {
                ClientGameStatus.update(new SyncConfigPayload(GameState.RUNNING, 2, 1, "", "hunterwildcard.role.hunter", true, false, 0, 0, 89, true, false, ClientGameStatus.latest().config(), 0));
                ClientGameStatus.details = new RoundDetailsPayload(List.of(
                        new MemberEntry("QIAN996", "hunterwildcard.role.hunter", "hunterwildcard.ui.member.respawning", -1, 14),
                        new MemberEntry("Teammate", "hunterwildcard.role.hunter", "hunterwildcard.ui.member.alive", -1, 0),
                        new MemberEntry("Runner", "hunterwildcard.role.runner", "hunterwildcard.ui.member.hidden", -2, 0)),
                        "", "", List.of(), "", "", "hunterwildcard.ui.member.alive", -1);
            });
            context.waitTicks(20);
            context.takeScreenshot("member-time-fixed");
            context.runOnClient(client -> client.setScreen(null));
        }
    }

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    private static void roundTripS2C(CustomPacketPayload payload) {
        roundTrip(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC, new ClientboundCustomPayloadPacket(payload));
    }

    private static <T> void roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            codec.encode(buffer, value);
            check(value.equals(codec.decode(buffer)), "Packet fields changed in transit: " + value);
            check(!buffer.isReadable(), "Packet decoder left trailing data");
        } finally {
            buffer.release();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
