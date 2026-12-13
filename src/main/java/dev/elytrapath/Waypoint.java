package dev.elytrapath;

/**
 * 一个航线点。targetY 是该点建议的巡航高度（已做维度上下限裁剪）。
 */
public record Waypoint(int x, int z, int targetY) {

    public double distanceSq(double px, double pz) {
        double dx = this.x - px;
        double dz = this.z - pz;
        return dx * dx + dz * dz;
    }

    public double distance(double px, double pz) {
        return Math.sqrt(this.distanceSq(px, pz));
    }

    @Override
    public String toString() {
        return "(" + x + ", " + targetY + ", " + z + ")";
    }
}
