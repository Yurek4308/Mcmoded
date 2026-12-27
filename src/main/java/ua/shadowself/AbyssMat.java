package ua.shadowself;

/** З чого складена Безодня. Сам перелік про гру нічого не знає, тому світ можна роздивитися й без неї. */
public enum AbyssMat {
    AIR, SEA,
    /** Дно моря й стінки купола: темна плівка, крізь яку не пройти й яку не розбити. */
    FILM, STONE, TURF, SOIL, VEIN, TILE, MIRROR, BRICK, LOG, LOG_X, LOG_Z, LEAF, LEAF_PALE, LEAF_EMBER, GRASS, BLOOM, STRAND, LAMP,
    WELL, POOL, PILLAR, PILLAR_X, PILLAR_Z, SLAB, WALL, CANDLE,
    PLANK, BEAM, BEAM_X, BEAM_Z, WINDOW, BED_HEAD, BED_FOOT, TABLE, BENCH, DOOR_LOW, DOOR_TOP, ROOF_N, ROOF_S, ROOF_W, ROOF_E, RIDGE, FENCE, HAY, PUMPKIN,
    IRON, ANVIL, COAL, THIN, CHAIN, BELL, BANNER, GATE, CHEST, SAND, BOOKS, CARPET, POT,
    /** Рослини окремих країв. */
    SHARD, VEIL, BUD;

    public static final AbyssMat[] ALL = values();
}
