package com.xiaoming.hunterwildcard.wildcard;

import com.xiaoming.hunterwildcard.duel.DuelRule;
import com.xiaoming.hunterwildcard.wildcard.rules.AirdropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BackroomsRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BloodRageRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BountyRule;
import com.xiaoming.hunterwildcard.wildcard.rules.BreakawayRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DeadlineRule;
import com.xiaoming.hunterwildcard.wildcard.rules.DropBombRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ExposureRule;
import com.xiaoming.hunterwildcard.wildcard.rules.HarvestRule;
import com.xiaoming.hunterwildcard.wildcard.rules.LoanerGearRule;
import com.xiaoming.hunterwildcard.wildcard.rules.RegroupRule;
import com.xiaoming.hunterwildcard.wildcard.rules.RubberBandRule;
import com.xiaoming.hunterwildcard.wildcard.rules.ShadowStepRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SignpostRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SilenceRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SneakFreezeRule;
import com.xiaoming.hunterwildcard.wildcard.rules.SupplyDropRule;
import com.xiaoming.hunterwildcard.wildcard.rules.UnderdogRule;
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
                new SupplyDropRule(),
                new AirdropRule(),
                new SignpostRule(),
                new DeadlineRule(),
                new HarvestRule(),
                new RubberBandRule(),
                new ExposureRule(),
                new RegroupRule(),
                new BountyRule(),
                new SilenceRule(),
                new BackroomsRule(),
                new WorldTiltRule(),
                new WindChargeBrawlRule(),
                new WhoAreYouRule(),
                new SneakFreezeRule(),
                new DropBombRule(),
                new LoanerGearRule(),
                new BloodRageRule(),
                new ShadowStepRule(),
                new WeaponOverheatRule(),
                new UnderdogRule(),
                new BreakawayRule(),
                new DuelRule()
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
