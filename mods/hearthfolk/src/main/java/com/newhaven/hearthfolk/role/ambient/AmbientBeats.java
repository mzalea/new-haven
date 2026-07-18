package com.newhaven.hearthfolk.role.ambient;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.role.RoleInstaller;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;

/**
 * Which ambient behavior, if any, a villager runs (behaviors note §2, spec
 * §5.7). This is the installer wiring for the ambient tier: a single classifier
 * that {@link com.newhaven.hearthfolk.role.ambient.AmbientDriver} consults so the
 * working-role list ({@link RoleInstaller}) and the ambient floor never disagree.
 *
 * <p>The rule is exhaustive and mutually exclusive:
 * <ul>
 *   <li><b>Unemployed</b> ({@link VillagerProfession#NONE}) stays 100% untouched
 *       — vanilla job-block acquisition <em>is</em> the behavior, and a custom
 *       idle would fight profession pickup (behaviors note §2). Zero code.</li>
 *   <li><b>Nitwit</b> — the no-job-block case — runs the at-leisure chain
 *       ({@link NitwitLeisure}).</li>
 *   <li><b>A working role</b> (Farmer/Fisher today; absorbed professions are
 *       future mappings) runs its real role; the ambient tier leaves it alone.</li>
 *   <li><b>Every other profession</b> runs the generic {@link JobSiteBeat} — the
 *       cheapest whole-village win: one watchable beat, no economy.</li>
 * </ul>
 */
public final class AmbientBeats {

    public enum Kind {
        /** Unemployed: vanilla job-hunting is the behavior. */
        UNTOUCHED,
        /** Nitwit at-leisure (waterside idle / work-watch / loiter). */
        NITWIT_LEISURE,
        /** Generic job-site beat at the villager's claimed POI. */
        JOB_SITE_BEAT,
        /** A Hearthfolk working role owns this villager's WORK slot. */
        WORKING_ROLE
    }

    private AmbientBeats() {}

    /** Classify a live villager. */
    public static Kind classify(Villager villager) {
        VillagerProfession profession = villager.getVillagerData().getProfession();
        boolean hasRoleAttachment =
                villager.getData(HearthfolkAttachments.ROLE_STATE).role().isPresent();
        boolean workingRole =
                hasRoleAttachment || RoleInstaller.isWorkingRoleProfession(profession);
        return classify(profession == VillagerProfession.NONE,
                profession == VillagerProfession.NITWIT,
                workingRole);
    }

    /**
     * Pure classification core (unit-tested). {@code isNone} and {@code isNitwit}
     * are the two special professions; {@code isWorkingRole} folds both "profession
     * maps to a Hearthfolk role" and "a role is already installed".
     */
    public static Kind classify(boolean isNone, boolean isNitwit, boolean isWorkingRole) {
        if (isNone) {
            return Kind.UNTOUCHED;
        }
        if (isWorkingRole) {
            return Kind.WORKING_ROLE;
        }
        if (isNitwit) {
            return Kind.NITWIT_LEISURE;
        }
        return Kind.JOB_SITE_BEAT;
    }
}
