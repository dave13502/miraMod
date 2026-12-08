package com.miramod;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** Mira folgt ihrem Besitzer, solange sie nicht feindlich ist. */
public class FollowOwnerGoal extends Goal {
    private final MiraEntity mira;
    private final double speed, startDist, stopDist;
    private Player owner;
    private int timer;

    public FollowOwnerGoal(MiraEntity mira, double speed, double startDist, double stopDist) {
        this.mira = mira;
        this.speed = speed;
        this.startDist = startDist;
        this.stopDist = stopDist;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        owner = mira.getOwner();
        return mira.getMood() != MiraEntity.Mood.HOSTILE
                && owner != null && !owner.isSpectator()
                && mira.distanceToSqr(owner) > startDist * startDist;
    }

    @Override
    public boolean canContinueToUse() {
        return mira.getMood() != MiraEntity.Mood.HOSTILE
                && owner != null && owner.isAlive()
                && mira.distanceToSqr(owner) > stopDist * stopDist;
    }

    @Override
    public void start() { timer = 0; }

    @Override
    public void stop() { mira.getNavigation().stop(); }

    @Override
    public void tick() {
        mira.getLookControl().setLookAt(owner, 10.0f, mira.getMaxHeadXRot());
        if (--timer <= 0) {
            timer = 10;
            if (mira.distanceToSqr(owner) > 24 * 24) {
                mira.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            } else {
                mira.getNavigation().moveTo(owner, speed);
            }
        }
    }
}
