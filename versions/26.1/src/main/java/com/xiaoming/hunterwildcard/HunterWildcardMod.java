package com.xiaoming.hunterwildcard;

import com.xiaoming.hunterwildcard.backrooms.BackroomsBlocks;
import com.xiaoming.hunterwildcard.backrooms.BackroomsDimension;
import com.xiaoming.hunterwildcard.backrooms.BackroomsSession;
import com.xiaoming.hunterwildcard.command.HunterWildcardCommand;
import com.xiaoming.hunterwildcard.game.GameManager;
import com.xiaoming.hunterwildcard.network.HunterWildcardPackets;
import com.xiaoming.hunterwildcard.sound.HunterWildcardSounds;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HunterWildcardMod implements ModInitializer {
    public static final String MOD_ID = "hunterwildcard";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        HunterWildcardSounds.register();
        BackroomsBlocks.register();
        com.xiaoming.hunterwildcard.block.RiftGate.register();
        com.xiaoming.hunterwildcard.duel.Arena.register();
        com.xiaoming.hunterwildcard.shop.ShopItems.register();
        BackroomsDimension.register();
        BackroomsSession.initialize();
        HunterWildcardPackets.registerPayloadTypes();
        com.xiaoming.hunterwildcard.network.CardHintsPayload.registerType();
        com.xiaoming.hunterwildcard.network.TeamMarksPayload.registerType();
        com.xiaoming.hunterwildcard.network.FxBurstPayload.registerType();
        com.xiaoming.hunterwildcard.network.FxMarksPayload.registerType();
        com.xiaoming.hunterwildcard.network.LobbyStatePayload.registerType();
        com.xiaoming.hunterwildcard.network.LobbyActionPayload.registerType();
        com.xiaoming.hunterwildcard.network.ShopPayloads.registerTypes();
        com.xiaoming.hunterwildcard.fx.FxMarks.register();
        HunterWildcardPackets.registerServerReceivers();
        com.xiaoming.hunterwildcard.network.ShopPayloads.registerServerReceivers();
        com.xiaoming.hunterwildcard.wildcard.rules.PearlFrenzyRule.registerEvents();
        SupplyDropRule.registerEvents();
        ServerTickEvents.END_SERVER_TICK.register(SupplyDropRule::tickTrackedDrops);
        ServerTickEvents.END_SERVER_TICK.register(com.xiaoming.hunterwildcard.wildcard.rules.BlockDecayRule::tickPending);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> com.xiaoming.hunterwildcard.wildcard.rules.BlockDecayRule.clearPending());
        ServerTickEvents.END_SERVER_TICK.register(com.xiaoming.hunterwildcard.wildcard.rules.WorldTiltPhysics::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> com.xiaoming.hunterwildcard.wildcard.rules.WorldTiltPhysics.clear());
        GameManager.getInstance().registerEvents();
        // After the game manager: the lobby's tick sees the state the game's tick left.
        com.xiaoming.hunterwildcard.lobby.LobbyManager.getInstance().register();
        // After the game manager: the signpost blocks the vanilla eye only once the card has handled the use.
        com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule.registerEvents();
        com.xiaoming.hunterwildcard.wildcard.rules.SafetyNetRule.registerEvents();
        com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule.registerEvents();
        com.xiaoming.hunterwildcard.wildcard.rules.ChainMiningRule.registerEvents();
        HunterWildcardCommand.register();
        LOGGER.info("Manhunt Wildcard loaded. Server commands registered.");
    }
}
