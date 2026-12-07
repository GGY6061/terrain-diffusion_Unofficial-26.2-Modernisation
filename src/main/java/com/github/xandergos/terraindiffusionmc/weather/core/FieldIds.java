package com.github.xandergos.terraindiffusionmc.weather.core;
/** Page field ids (weather_grid5) and kernel debug field ids. Encodings and page kinds. */
public final class FieldIds {
    private FieldIds() {}
    public static final short T2 = 1, TD2 = 2, U10 = 3, V10 = 4, U850 = 5, V850 = 6, U500 = 7, V500 = 8, U250 = 9, V250 = 10,
        CLOUD_LOW = 11, CLOUD_MID = 12, CLOUD_HIGH = 13, CAP = 14, FOG = 15, FOG_TOP = 16, PRECIP = 17, PTYPE = 18, THUNDER = 19,
        FREEZING_LEVEL = 20, FORM = 21, STREETS = 22, OPEN = 23, WAVES = 24, LENS = 25, ANVIL = 26, SNOW_DEPTH = 27, FRONT = 28,
        GUST_I = 29, SEA_FOG = 30, SEA_FOG_TOP = 31, CU_LINE = 32, SHELTER = 33, SPEED_UP = 34, WATER_KIND = 35, ZG = 36,
        THETA850 = 37, GAMMA_THETA = 38, BL_DEPTH = 39, CLOUD_BASE = 40, CLOUD_TOP = 41, RH_FREE = 42;
    // kernel-only (harness): conserved variables, solves, convection, surface state
    public static final short K_S = 100, K_QT = 101, K_S_DEP = 102, K_QT_DEP = 103, K_MOD_S = 104, K_MOD_QT = 105, K_QC = 106,
        K_QP = 107, K_P_ORO = 108, K_P_LS = 109, K_P_CONV = 110, K_LIFT = 111, K_FROUDE = 112, K_CAPE = 113, K_CIN = 114,
        K_SWE0 = 115, K_SWE1 = 116, K_SWE2 = 117, K_SWE3 = 118, K_SOIL = 119, K_LAKE_ICE = 120, K_LST = 121, K_SST = 122,
        K_T_SKIN = 123, K_H_SENS = 124, K_EPS = 125, K_RH_LIFT = 126, K_EVAP = 127;
    public static final byte ENC_INT8 = 0, ENC_UINT8 = 1, ENC_INT16 = 2, ENC_LOG2 = 3, ENC_BITS3 = 4;
    public static final byte PAGE_FAR = 0, PAGE_AIR = 1, PAGE_TERRAIN = 2;
}
