package com.github.xandergos.terraindiffusionmc.weather.core;

/** Sun now. dir* is a unit vector in MC axes (+x east, +y up, +z south). dniClear W/m² normal; globalClear W/m² horizontal. */
public record SunState(double altitudeDeg, double azimuthDeg /*clockwise from north*/, double dirX, double dirY, double dirZ,
                       double dniClear, double globalClear, double dayLengthH, double kDay, double kNight,
                       double hourOfDay, double declinationDeg) {
    public boolean up() { return altitudeDeg > 0; }
    public double sinAltitude() { return Math.max(0, dirY); }
}
