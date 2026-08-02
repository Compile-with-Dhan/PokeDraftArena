package com.rarecandy.rtourna.model;

public class Arena {
    private final String name;
    private final String dimension;
    private final double p1x, p1y, p1z;
    private final double p2x, p2y, p2z;
    private boolean inUse;

    public Arena(String name, String dimension, double p1x, double p1y, double p1z, double p2x, double p2y, double p2z) {
        this.name = name;
        this.dimension = dimension;
        this.p1x = p1x;
        this.p1y = p1y;
        this.p1z = p1z;
        this.p2x = p2x;
        this.p2y = p2y;
        this.p2z = p2z;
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
    public boolean isInUse() { return inUse; }
    public void setInUse(boolean inUse) { this.inUse = inUse; }
}