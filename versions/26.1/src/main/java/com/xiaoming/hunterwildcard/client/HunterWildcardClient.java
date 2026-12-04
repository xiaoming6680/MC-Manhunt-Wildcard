package com.xiaoming.hunterwildcard.client;

import com.xiaoming.hunterwildcard.client.hud.CombatFeed;
import com.xiaoming.hunterwildcard.client.hud.DeathWaitOverlay;
import com.xiaoming.hunterwildcard.client.hud.EffectPanels;
import com.xiaoming.hunterwildcard.client.hud.GameHud;
import com.xiaoming.hunterwildcard.client.hud.GameStatusHud;
import com.xiaoming.hunterwildcard.client.hud.WildcardDrawOverlay;
import com.xiaoming.hunterwildcard.client.intro.IntroGate;
import com.xiaoming.hunterwildcard.client.key.HunterWildcardKeyBindings;
import com.xiaoming.hunterwildcard.client.screen.CompassTargetScreen;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class HunterWildcardClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HunterWildcardPackets.registerPayloadTypes();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (HunterWildcardPackets.hasIncompatibleProtocol(ClientPlayNetworking.getSendable(),
                    HunterWildcardPackets.C2S_REQUEST_CONFIG.id())) {
                handler.getConnection().disconnect(HunterWildcardPackets.incompatibleProtocolMessage());
            }
            com.xiaoming.hunterwildcard.client.hud.ScreenFx.warm(client);
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> com.xiaoming.hunterwildcard.client.ui.ConfigDraft.tick());
        GameHud.register();
        com.xiaoming.hunterwildcard.client.music.MusicDirector.register();
        com.xiaoming.hunterwildcard.client.music.RoundMusic.register();
        com.xiaoming.hunterwildcard.client.render.SupplyDropsClient.register();
        com.xiaoming.hunterwildcard.client.render.WorldFxClient.register();
        com.xiaoming.hunterwildcard.client.render.BoundaryFenceClient.register();
        com.xiaoming.hunterwildcard.client.hud.CardHints.register();
        com.xiaoming.hunterwildcard.client.hud.TeamMarks.register();
        com.xiaoming.hunterwildcard.client.console.ShopScreen.register();
        com.xiaoming.hunterwildcard.client.shop.ClientShop.register();
        com.xiaoming.hunterwildcard.client.lobby.LobbyClient.register();
        com.xiaoming.hunterwildcard.client.title.TitleSkin.register();
        com.xiaoming.hunterwildcard.client.console.DebugPreviews.register();
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(com.xiaoming.hunterwildcard.block.RiftGate.ENTITY, com.xiaoming.hunterwildcard.client.render.RiftGateRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_ROUND_DETAILS, (payload, context) ->
                context.client().execute(() -> ClientGameStatus.details = payload));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_SYNC_CONFIG, (payload, context) ->
                context.client().execute(() -> {
                    ClientGameStatus.update(payload);
                    com.xiaoming.hunterwildcard.client.ui.ConfigDraft.sync(payload.config());
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientGameStatus.clear();
            com.xiaoming.hunterwildcard.client.console.ClientPoints.reset();
            com.xiaoming.hunterwildcard.client.console.ShopScreen.reset();
            com.xiaoming.hunterwildcard.client.lobby.LobbyClient.reset();
            com.xiaoming.hunterwildcard.client.ui.ConfigDraft.clear();
            GameHud.reset();
        });
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_DEATH_SPECTATE, (payload, context) ->
                context.client().execute(() -> DeathWaitOverlay.updateSpectating(payload.active(), payload.targetName(), payload.targetCount())));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_OPERATION_RESULT, (payload, context) ->
                context.client().execute(() -> {
                    com.xiaoming.hunterwildcard.client.ui.ConfigDraft.result(payload);
                    if (payload.requestId() == 0) {
                        com.xiaoming.hunterwildcard.client.console.ConsoleScreen.receiveOperationResult(payload);
                        com.xiaoming.hunterwildcard.client.console.ShopScreen.receiveOperationResult(payload);
                        com.xiaoming.hunterwildcard.client.shop.ClientShop.receiveOperationResult(payload);
                        com.xiaoming.hunterwildcard.client.lobby.LobbyScreen.receiveOperationResult(payload);
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_CLOSE_CONFIG_SCREEN, (payload, context) ->
                context.client().execute(com.xiaoming.hunterwildcard.client.console.ConsoleScreen::closeFromServer));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_CLEAR_CHAT, (payload, context) ->
                context.client().execute(() -> context.client().gui.getChat().clearMessages(false)));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_WILDCARD_DRAW, (payload, context) ->
                context.client().execute(() -> WildcardDrawOverlay.start(payload.wildcardName())));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_WILDCARD_INTRO, (payload, context) ->
                context.client().execute(() -> WildcardDrawOverlay.setIntro(
                        payload.visible(),
                        payload.wildcardName(),
                        payload.description()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_HUNTER_KILL_FEEDBACK, (payload, context) ->
                context.client().execute(() -> CombatFeed.kill(
                        payload.hunterName(),
                        payload.runnerName(),
                        payload.currentKills(),
                        payload.targetKills(),
                        com.xiaoming.hunterwildcard.util.HunterWildcardText.key("common.environment").equals(payload.hunterName())
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_HUD_FEEDBACK, (payload, context) ->
                context.client().execute(() -> {
                    if (HunterWildcardPackets.SWAP_STYLE.equals(payload.style())) {
                        com.xiaoming.hunterwildcard.client.hud.SwapCross.start();
                    } else if (HunterWildcardPackets.KILL_FLASH_STYLE.equals(payload.style())) {
                        com.xiaoming.hunterwildcard.client.hud.KillFlash.start();
                    } else if (HunterWildcardPackets.MOMENT_STYLE.equals(payload.style())) {
                        com.xiaoming.hunterwildcard.client.hud.MomentBanner.push(payload.title(), payload.line1());
                    } else {
                        CombatFeed.notice(payload.title(), payload.line1(), payload.line2(), payload.style());
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_OBJECTIVE_STATUS, (payload, context) ->
                context.client().execute(() -> GameStatusHud.setObjective(
                        payload.visible(),
                        payload.text(),
                        payload.style(),
                        payload.hunterText()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_DEATH_WAIT, (payload, context) ->
                context.client().execute(() -> DeathWaitOverlay.update(
                        payload.visible(),
                        payload.remainingSeconds(),
                        payload.line1(),
                        payload.line2()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_COMPASS_MENU, (payload, context) ->
                context.client().execute(() -> CompassTargetScreen.open(payload)));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_OBJECTIVE_NOTICE, (payload, context) ->
                context.client().execute(() -> CombatFeed.objectiveNotice(
                        payload.message(),
                        payload.style()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_WEAPON_OVERHEAT_STATUS, (payload, context) ->
                context.client().execute(() -> EffectPanels.setWeaponOverheat(
                        payload.heat(),
                        payload.maxHeat(),
                        payload.visible()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_CARD_METER, (payload, context) ->
                context.client().execute(() -> com.xiaoming.hunterwildcard.client.hud.CardMeters.set(
                        payload.card(),
                        payload.value(),
                        payload.max(),
                        payload.timerTicks(),
                        payload.timerTotalTicks(),
                        payload.visible()
                )));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_DUEL, (payload, context) ->
                context.client().execute(() -> com.xiaoming.hunterwildcard.client.hud.DuelHud.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_WORLD_TILT, (payload, context) ->
                context.client().execute(() -> WorldTiltClient.set(payload.active(), payload.transitionTicks(), payload.gravityX(), payload.gravityZ())));
        ClientPlayNetworking.registerGlobalReceiver(HunterWildcardPackets.S2C_BACKROOMS_PHASE, (payload, context) ->
                context.client().execute(() -> BackroomsClient.onPhase(payload.phase(), payload.holdTicks())));
        HunterWildcardKeyBindings.register();
        IntroGate.register();
        BackroomsClient.register();
        WorldTiltClient.register();
    }
}
