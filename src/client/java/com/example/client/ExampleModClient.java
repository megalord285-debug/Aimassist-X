package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class ExampleModClient implements ClientModInitializer {

    private static final double RANGE = 3.1;
    private static final double KEEP_RANGE = 3.6;      // lock is kept a bit beyond RANGE
    private static final float FOV = 120f;             // full angle (60 degrees each side)
    private static final float ROTATION_SPEED = 1200f; // max degrees per second
    private static final float SMOOTHING = 0.50f;      // lower = softer/slower approach
    private static final boolean TARGET_PLAYERS = true;
    private static final boolean TARGET_MOBS = true;

    private static boolean enabled = false;
    private static KeyMapping toggleKey;
    private static LivingEntity locked = null;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.aimassist.toggle",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                KeyMapping.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                onTick(mc);
            } catch (Throwable ignored) {
                // never crash the game
            }
        });
    }

    private void onTick(Minecraft mc) {
        while (toggleKey.consumeClick()) {
            enabled = !enabled; // silent toggle
            locked = null;
        }

        if (!enabled || mc.player == null || mc.level == null) {
            locked = null;
            return;
        }
        if (mc.screen != null) return;

        Player self = mc.player;
        Vec3 eyes = self.getEyePosition();

        if (locked != null && !stillValid(self, locked, eyes)) {
            locked = null;
        }
        if (locked == null) {
            locked = findTarget(mc, self, eyes);
        }
        if (locked == null) return;

        Vec3 center = locked.getBoundingBox().getCenter();
        float[] rot = rotationTo(eyes, center);

        float dYaw = Mth.wrapDegrees(rot[0] - self.getYRot());
        float dPitch = rot[1] - self.getXRot();

        float maxStep = ROTATION_SPEED / 20f;
        float stepYaw = Mth.clamp(dYaw * SMOOTHING, -maxStep, maxStep);
        float stepPitch = Mth.clamp(dPitch * SMOOTHING, -maxStep, maxStep);

        self.setYRot(self.getYRot() + stepYaw);
        self.setXRot(Mth.clamp(self.getXRot() + stepPitch, -90f, 90f));
    }

    private boolean stillValid(Player self, LivingEntity t, Vec3 eyes) {
        if (t.isRemoved() || !t.isAlive() || t.isSpectator() || t.isInvisible()) return false;
        AABB box = t.getBoundingBox();
        if (distanceToBox(box, eyes) > KEEP_RANGE) return false;
        if (!self.hasLineOfSight(t)) return false;
        return angleToLook(self, eyes, box.getCenter()) <= FOV / 2f;
    }

    private LivingEntity findTarget(Minecraft mc, Player self, Vec3 eyes) {
        LivingEntity best = null;
        float bestAngle = Float.MAX_VALUE;

        AABB area = self.getBoundingBox().inflate(RANGE + 1.0);
        List<Entity> nearby = mc.level.getEntities(self, area, e -> e instanceof LivingEntity);

        for (Entity e : nearby) {
            LivingEntity living = (LivingEntity) e;
            if (!living.isAlive() || living.isSpectator() || living.isInvisible()) continue;
            if (e instanceof ArmorStand) continue;
            if (e instanceof Player && !TARGET_PLAYERS) continue;
            if (!(e instanceof Player) && !TARGET_MOBS) continue;

            AABB box = e.getBoundingBox();
            if (distanceToBox(box, eyes) > RANGE) continue;
            if (!self.hasLineOfSight(e)) continue;

            float angle = angleToLook(self, eyes, box.getCenter());
            if (angle > FOV / 2f) continue; // only what is in front of you
            if (angle < bestAngle) {
                bestAngle = angle;
                best = living;
            }
        }
        return best;
    }

    private static float angleToLook(Player self, Vec3 eyes, Vec3 point) {
        Vec3 dir = point.subtract(eyes);
        if (dir.lengthSqr() < 1.0E-6) return 0f;
        dir = dir.normalize();
        double dot = Mth.clamp(self.getLookAngle().dot(dir), -1.0, 1.0);
        return (float) Math.toDegrees(Math.acos(dot));
    }

    private static double distanceToBox(AABB box, Vec3 p) {
        double x = Mth.clamp(p.x, box.minX, box.maxX);
        double y = Mth.clamp(p.y, box.minY, box.maxY);
        double z = Mth.clamp(p.z, box.minZ, box.maxZ);
        double dx = p.x - x;
        double dy = p.y - y;
        double dz = p.z - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float[] rotationTo(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new float[]{yaw, pitch};
    }
			}
