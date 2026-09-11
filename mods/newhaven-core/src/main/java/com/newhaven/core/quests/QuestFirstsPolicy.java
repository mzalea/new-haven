package com.newhaven.core.quests;

import java.util.Set;

/**
 * Chapter filenames excluded from server-firsts tracking. Onboarding and guide chapters that
 * complete on orientation or client-only actions produce no record and emit no announcement.
 *
 * <p>Public and FTB-free so sibling feature branches (field-guide, good-pets) can add their
 * chapter filenames here and reference the constant from unit tests without the FTB runtime.
 */
public final class QuestFirstsPolicy {

    public static final Set<String> EXCLUDED_CHAPTER_FILENAMES = Set.of(
            "getting_settled"
            // field-guide: add "field_guide" when that chapter lands
            // good-pets: add pet-instruction chapter filename when that chapter lands
    );

    private QuestFirstsPolicy() {}
}
