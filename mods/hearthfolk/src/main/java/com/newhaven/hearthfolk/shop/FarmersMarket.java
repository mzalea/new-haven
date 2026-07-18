package com.newhaven.hearthfolk.shop;

/**
 * Feature gate for the deferred Farmer's Market branch (spec §6): the shop-stand
 * block as a physical shopfront, stand claiming, and player-run stands. The
 * chassis ({@link ShopStandBlock}, {@link ShopStandBlockEntity},
 * {@link StandClaims}, the registry claim model) stays in-tree and compiling,
 * but while this is {@code false} none of it registers or runs — v1 ships fully
 * server-side with zero client content (Law 6), and the trading screen is the
 * shopfront (§3.3/§3.4).
 */
public final class FarmersMarket {

    /** Flip only on the Farmer's Market branch — never in v1. */
    public static final boolean ENABLED = false;

    private FarmersMarket() {}
}
