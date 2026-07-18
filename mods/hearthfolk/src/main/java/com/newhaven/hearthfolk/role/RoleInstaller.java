package com.newhaven.hearthfolk.role;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.brain.BrainAuthority;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.resident.Resident;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Layers Hearthfolk roles onto vanilla villagers at join time (spec §3.2),
 * never replacing {@code Villager#makeBrain}. v1 installs the Farmer: it sets
 * the {@code role_state} attachment flag and lazily discovers the villager's
 * village (§3.1) — the {@link VillageRegistry} record whose stores back the
 * trading screen (§3.3/§3.4). The stand-claim step is parked with the shop
 * stand on the Farmer's Market branch (§6).
 *
 * <p>The live WORK behaviors (tend/deposit theater, driven by {@link
 * com.newhaven.hearthfolk.role.farmer.FarmPlan}) attach here in a follow-up pass
 * and land with their own GameTests; this installer establishes the flag and the
 * village record the economy depends on.
 *
 * <p>Professions with no working role are handled by the ambient tier, not here
 * (spec §5.7): {@link com.newhaven.hearthfolk.role.ambient.AmbientBeats} reads
 * {@link #isWorkingRoleProfession} so the two agree on who the economy owns and
 * who just gets a watchable beat. Absorbed professions install the same role as
 * their host (leatherworker → Shepherd, weaponsmith/armorer → Tinker), so a
 * structure village's extra smiths all read as one working smith.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class RoleInstaller {

    public static final ResourceLocation FARMER = HearthfolkMod.rl("farmer");
    /** Bump to force a reinstall of the Farmer layer on next join. */
    public static final int FARMER_VERSION = 2;

    public static final ResourceLocation FISHER = HearthfolkMod.rl("fisher");
    public static final int FISHER_VERSION = 1;

    /** §5.1: `minecraft:butcher` carries the role; the smoker POI is untouched. */
    public static final ResourceLocation BUTCHER = HearthfolkMod.rl("butcher");
    public static final int BUTCHER_VERSION = 1;

    /** §5.3: `minecraft:cleric` carries the role; the brewing-stand POI is untouched. */
    public static final ResourceLocation HERBALIST = HearthfolkMod.rl("herbalist");
    public static final int HERBALIST_VERSION = 1;

    public static final ResourceLocation SHEPHERD = HearthfolkMod.rl("shepherd");
    public static final int SHEPHERD_VERSION = 1;
    /** §4.3: `minecraft:fletcher` skins the Lumberjack; the fletching-table POI is untouched. */
    public static final ResourceLocation LUMBERJACK = HearthfolkMod.rl("lumberjack");
    public static final int LUMBERJACK_VERSION = 1;

    /** §5.5: `minecraft:cartographer` carries the role; the cartography-table POI is untouched. */
    public static final ResourceLocation CARTOGRAPHER = HearthfolkMod.rl("cartographer");
    public static final int CARTOGRAPHER_VERSION = 1;

    /**
     * §5.4: `minecraft:toolsmith` carries the Tinker; **weaponsmith and armorer
     * are absorbed** into the same role and stock table (roster ruling
     * 2026-07-10) — a smith doing anvil work reads correctly regardless of which
     * smith POI (smithing table / grindstone / blast furnace) anchors the beat.
     */
    public static final ResourceLocation TINKER = HearthfolkMod.rl("tinker");
    public static final int TINKER_VERSION = 1;

    /**
     * Every installed role's path — the keys {@code stock_tables/<role>.json}
     * files must use to be served ({@code StockLoader} warns on strays). Extend
     * this alongside the role constant when a new role lands.
     */
    private static final Set<String> ROLE_PATHS = Set.of(
            FARMER.getPath(), FISHER.getPath(), BUTCHER.getPath(), HERBALIST.getPath(),
            SHEPHERD.getPath(), LUMBERJACK.getPath(), TINKER.getPath());

    public static Set<String> rolePaths() {
        return ROLE_PATHS;
    }

    /**
     * Pathfinding range for roled residents (residents design §4): vanilla's
     * 48 is the real cap on how far a villager will path; raised so beats and
     * the walk home always cover the village leash (max radius 96).
     */
    public static final double RESIDENT_FOLLOW_RANGE = 96.0;

    private RoleInstaller() {}

    /**
     * True if this profession maps to a Hearthfolk working role (economy-bearing).
     * The single source of truth the ambient tier (§5.7) checks so it never
     * double-drives a villager the economy already owns.
     */
    public static boolean isWorkingRoleProfession(VillagerProfession profession) {
        return profession == VillagerProfession.FARMER
                || profession == VillagerProfession.FISHERMAN
                || profession == VillagerProfession.BUTCHER
                || profession == VillagerProfession.CLERIC
                || profession == VillagerProfession.SHEPHERD
                // Leatherworker is absorbed into the Shepherd role (roster ruling).
                || profession == VillagerProfession.LEATHERWORKER
                || profession == VillagerProfession.FLETCHER
                || profession == VillagerProfession.CARTOGRAPHER
                || profession == VillagerProfession.TOOLSMITH
                // Weaponsmith and Armorer are absorbed into the Tinker (roster ruling).
                || profession == VillagerProfession.WEAPONSMITH
                || profession == VillagerProfession.ARMORER;
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof Villager villager
                && event.getLevel() instanceof ServerLevel level) {
            install(level, villager);
        }
    }

    /** Idempotent: safe to call on every join, profession change, or cure. */
    public static void install(ServerLevel level, Villager villager) {
        VillagerProfession profession = villager.getVillagerData().getProfession();
        ResourceLocation roleId;
        int roleVersion;
        if (profession == VillagerProfession.FARMER) {
            roleId = FARMER;
            roleVersion = FARMER_VERSION;
        } else if (profession == VillagerProfession.FISHERMAN) {
            roleId = FISHER;
            roleVersion = FISHER_VERSION;
        } else if (profession == VillagerProfession.BUTCHER) {
            roleId = BUTCHER;
            roleVersion = BUTCHER_VERSION;
        } else if (profession == VillagerProfession.CLERIC) {
            roleId = HERBALIST;
            roleVersion = HERBALIST_VERSION;
        } else if (profession == VillagerProfession.SHEPHERD
                || profession == VillagerProfession.LEATHERWORKER) {
            // Leatherworker is absorbed (roster ruling 2026-07-10): its villagers
            // install the same Shepherd role — the cauldron POI just works and the
            // stock table already carries the leather line.
            roleId = SHEPHERD;
            roleVersion = SHEPHERD_VERSION;
        } else if (profession == VillagerProfession.FLETCHER) {
            roleId = LUMBERJACK;
            roleVersion = LUMBERJACK_VERSION;
        } else if (profession == VillagerProfession.CARTOGRAPHER) {
            roleId = CARTOGRAPHER;
            roleVersion = CARTOGRAPHER_VERSION;
        } else if (profession == VillagerProfession.TOOLSMITH
                || profession == VillagerProfession.WEAPONSMITH
                || profession == VillagerProfession.ARMORER) {
            // Weaponsmith and Armorer are absorbed (roster ruling 2026-07-10):
            // their villagers install the same Tinker role — the extra smith POIs
            // (grindstone, blast furnace) just work as the anvil-beat anchor and
            // the one stock table carries the iron-tool line.
            roleId = TINKER;
            roleVersion = TINKER_VERSION;
        } else {
            return; // professions without a role stay pure vanilla (§3.2)
        }
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (state.released()) {
            return; // released by the stolen-villager rule — frozen ambient forever (§3)
        }
        VillageRegistry registry = VillageRegistry.get(level);

        // Resident enrollment (residents design §1): the roster is authoritative.
        // Identity is resolved across ALL villages, never just the geometrically
        // nearest record — villages overlap and merge as they grow, and a
        // resident whose position resolves to a neighboring record must not be
        // mistaken for a stale duplicate of himself.
        if (state.residentId().isPresent()) {
            UUID residentId = state.residentId().get();
            Village home = null;
            Resident entry = null;
            for (Village v : registry.all()) {
                Resident r = v.roster().byId(residentId).orElse(null);
                if (r != null) {
                    home = v;
                    entry = r;
                    break;
                }
            }
            if (entry == null || state.generation() < entry.generation()) {
                // The role was recast while this copy was away (boated off, then
                // replaced) or the roster dropped him — stale duplicate. Strip to
                // ambient; his offers freeze on the entity (§3).
                villager.setData(HearthfolkAttachments.ROLE_STATE, state.strippedReleased());
                registry.setDirty();
                return;
            }
            if (!entry.entityUuid().equals(villager.getUUID())) {
                // Same generation, new UUID (conversion round-trip) — relink.
                home.roster().put(entry.withEntityUuid(villager.getUUID()));
                registry.setDirty();
            }
        } else {
            Resident adopted = null;
            for (Village v : registry.all()) {
                adopted = v.roster().byEntity(villager.getUUID()).orElse(null);
                if (adopted != null) {
                    break;
                }
            }
            if (adopted != null) {
                // The roster already tracks this entity (cure relink updated the
                // UUID before this join) — re-bind the attachment to the entry.
                state = state.withResident(adopted.residentId(), adopted.generation());
            } else {
                // Lazy village discovery (§3.1): a NEW role-bearing villager is
                // what brings a village record — stores + ledger — to life.
                // Known residents never create records, so a hauled-away trader
                // chunk-loading far from home spawns no bogus village there.
                long today = level.getDayTime() / DayClock.TICKS_PER_DAY;
                Village village = registry.getOrCreateAround(
                        villager.blockPosition(), LedgerConfig.DEFAULT, today);
                Resident enrolled = village.roster().enroll(
                        villager.getUUID(), professionKey(villager),
                        Optional.ofNullable(BuiltInRegistries.VILLAGER_TYPE
                                .getKey(villager.getVillagerData().getType())),
                        roleId, roleVersion,
                        brainPos(villager, MemoryModuleType.HOME),
                        brainPos(villager, MemoryModuleType.JOB_SITE));
                state = state.withResident(enrolled.residentId(), enrolled.generation());
            }
            villager.setData(HearthfolkAttachments.ROLE_STATE, state);
            registry.setDirty();
        }

        state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (!state.isInstalled(roleId, roleVersion)) {
            villager.setData(HearthfolkAttachments.ROLE_STATE, state.withRole(roleId, roleVersion));
        }
        raiseFollowRange(villager);
        // Brain authority (residents design Lane C): the role's schedule +
        // day package go on wherever the role does. Idempotent per brain.
        BrainAuthority.ensure(level, villager);
    }

    /** The registry key of the villager's current profession. */
    public static ResourceLocation professionKey(Villager villager) {
        return BuiltInRegistries.VILLAGER_PROFESSION
                .getKey(villager.getVillagerData().getProfession());
    }

    /** Raise the pathfinding cap for roled residents (design §4). Idempotent. */
    public static void raiseFollowRange(Villager villager) {
        AttributeInstance range = villager.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null && range.getBaseValue() < RESIDENT_FOLLOW_RANGE) {
            range.setBaseValue(RESIDENT_FOLLOW_RANGE);
        }
    }

    /** A claimed POI position from the villager's brain, if it has one. */
    private static Optional<BlockPos> brainPos(Villager villager,
                                               MemoryModuleType<GlobalPos> memory) {
        return villager.getBrain().getMemory(memory).map(GlobalPos::pos).map(BlockPos::immutable);
    }
}
