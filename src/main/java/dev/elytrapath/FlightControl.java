package dev.elytrapath;

/**
 * 自动驾驶每 tick 计算出的控制量，由 mixin 在 ClientPlayerEntity.tick() 开头应用到玩家。
 */
public final class FlightControl {
    public boolean active;
    public float yaw;
    public float pitch;
    public boolean forward;
    public boolean sprint;
    public boolean jump;

    public void set(float yaw, float pitch, boolean forward) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.forward = forward;
        this.active = true;
    }

    public void clear() {
        this.active = false;
        this.forward = false;
        this.sprint = false;
        this.jump = false;
    }
}
