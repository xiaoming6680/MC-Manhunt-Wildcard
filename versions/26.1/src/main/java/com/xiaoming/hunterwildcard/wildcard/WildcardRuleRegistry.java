package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.wildcard.rules.AirdropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BackroomsRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DeadlineRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import com.xiaoming.hunterwildcard.wildcard.rules.LoanerGearRule;
import com.xiaoming.hunterwildcard.wildcard.rules.RubberBandRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SafetyNetRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule;
import com.xiaoming.hunterwildcard.wildcard.rules.UnderdogRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BlockDecayRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BloodRageRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ChainMiningRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import com.xiaoming.hunterwildcard.wildcard.rules.FlashRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HungerChaseRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HunterRadarRule;
import com.xiaoming.hunterwildcard.wildcard.rules.PearlFrenzyRule;
import com.xiaoming.hunterwildcard.wildcard.rules.PortalRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ShadowStepRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SneakFreezeRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SpaceShiftRule;
import com.xiaoming.hunterwildcard.wildcard.rules.StayAwayRule;
import com.xiaoming.hunterwildcard.wildcard.rules.StillGlowRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.TinyPlayersRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WeaponOverheatRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WhoAreYouRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WindChargeBrawlRule;
import com.xiaoming.hunterwildcard.wildcard.rules.WorldTiltRule;

import java.util.ArrayList;
import java.util.List;

final class WildcardRuleRegistry {
    private WildcardRuleRegistry() {
    }

    /** Same order as {@link WildcardIds#ALL}; a mismatch fails fast at startup. */
    static List<WildcardRule> createRegisteredRules() {
        List<WildcardRule> rules = List.of(
                new BloodRageRule(),
                new WeaponOverheatRule(),
                new StayAwayRule(),
                new com.xiaoming.hunterwildcard.duel.DuelRule(),
                new FlashRule(),
                new ShadowStepRule(),
                new SpaceShiftRule(),
                new PortalRule(),
                new PearlFrenzyRule(),
                new WindChargeBrawlRule(),
                new HungerChaseRule(),
                new StillGlowRule(),
                new SneakFreezeRule(),
                new HunterRadarRule(),
                new WhoAreYouRule(),
                new TinyPlayersRule(),
                new WorldTiltRule(),
                new SupplyDropRule(),
                new DropBombRule(),
                new ChainMiningRule(),
                new BlockDecayRule(),
                new BackroomsRule(),
                new RubberBandRule(),
                new AirdropRule(),
                new SignpostRule(),
                new LoanerGearRule(),
                new SafetyNetRule(),
                new UnderdogRule(),
                new DeadlineRule(),
                new HarvestRule()
        );
        List<String> ids = new ArrayList<>();
        for (WildcardRule rule : rules) {
            ids.add(rule.getName());
        }
        if (!ids.equals(WildcardIds.ALL)) {
            throw new IllegalStateException("Wildcard registry out of sync with WildcardIds: " + ids + " vs " + WildcardIds.ALL);
        }
        return rules;
    }
}
