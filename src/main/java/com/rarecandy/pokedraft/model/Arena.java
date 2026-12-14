package com.rarecandy.pokedraft.model;

public class Arena {
    private final String name;
    private final String dimension;
    private final double p1x, p1y, p1z;
    private final double p2x, p2y, p2z;
    private final boolean hasSpec;
    private final double specX, specY, specZ;
    private boolean inUse;

    public Arena(String name, String dimension, double p1x, double p1y, double p1z, double p2x, double p2y, double p2z) {
        this(name, dimension, p1x, p1y, p1z, p2x, p2y, p2z, false, 0.0, 0.0, 0.0);
    }

    public Arena(
            String name,
            String dimension,
            double p1x, double p1y, double p1z,
            double p2x, double p2y, double p2z,
            boolean hasSpec,
            double specX, double specY, double specZ
    ) {
        this.name = name;
        this.dimension = dimension;
        this.p1x = p1x;
        this.p1y = p1y;
        this.p1z = p1z;
        this.p2x = p2x;
        this.p2y = p2y;
        this.p2z = p2z;
        this.hasSpec = hasSpec;
        this.specX = specX;
        this.specY = specY;
        this.specZ = specZ;
        this.inUse = false;
    }

    public String getName() { return name; }
    public String getDimension() { return dimension; }
    public double getP1x() { return p1x; }
    public double getP1y() { return p1y; }
    public double getP1z() { return p1z; }
    public double getP2x() { return p2x; }
    public double getP2y() { return p2y; }
    public double getP2z() { return p2z; }
    public boolean hasSpec() { return hasSpec; }
    public double getSpecX() { return specX; }
    public double getSpecY() { return specY; }
    public double getSpecZ() { return specZ; }
    public boolean isInUse() { return inUse; }
    public void setInUse(boolean inUse) { this.inUse = inUse; }
}
