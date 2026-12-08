package com.miramod;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Mira. Stufen: FRIENDLY -> WARNED -> HOSTILE.
 * Jeder Schlag des Besitzers wird gezählt (und abgefangen). Nach 2 Treffern
 * kommt die letzte Warnung, beim nächsten wird sie feindlich und jagt dich.
 */
public class MiraEntity extends PathfinderMob {

    public enum Mood { FRIENDLY, WARNED, HOSTILE }

    // --- Stellschrauben zum Ausprobieren ---
    static final int HITS_UNTIL_WARNING = 2;          // ab dem 2. Treffer: letzte Warnung
    static final int HITS_UNTIL_HOSTILE = 3;          // ab dem 3. Treffer: tödlich
    static final long FORGIVE_TICKS = 20L * 60 * 10;  // 10 Minuten ohne Schlag -> Zähler zurück
    static final double HOSTILE_SPEED = 0.42;
    static final double HOSTILE_DAMAGE = 40.0;        // tötet im Überleben praktisch immer

    private UUID ownerUuid;
    private Mood mood = Mood.FRIENDLY;
    private int hitCount = 0;
    private long lastHitTick = 0;

    public MiraEntity(EntityType<? extends MiraEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, false)); // läuft nur, wenn ein Ziel gesetzt ist
        goalSelector.addGoal(2, new FollowOwnerGoal(this, 1.0, 4.0, 2.0));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    // ---------- Besitzer ----------
    public void setOwner(UUID uuid) { this.ownerUuid = uuid; }

    public Player getOwner() {
        return ownerUuid == null ? null : level().getPlayerByUUID(ownerUuid);
    }

    public Mood getMood() { return mood; }
    public UUID getOwnerUuid() { return ownerUuid; }
    public int getHitCount() { return hitCount; }

    // ---------- Eskalation ----------
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (mood != Mood.HOSTILE
                && source.getEntity() instanceof Player p
                && ownerUuid != null && p.getUUID().equals(ownerUuid)) {
            onOwnerHit(level, p);
            return false; // Schlag wird gezählt, richtet aber keinen Schaden an
        }
        return super.hurtServer(level, source, amount);
    }

    private void onOwnerHit(ServerLevel level, Player owner) {
        long now = level.getGameTime();
        if (now - lastHitTick > FORGIVE_TICKS) {
            hitCount = 0;
            mood = Mood.FRIENDLY;
        }
        lastHitTick = now;
        hitCount++;
        com.miramod.mind.Profiles.of(owner.getUUID()).hitsOnMira++;
        com.miramod.mind.Observer.event(owner.getUUID(), "schlug Mira (Treffer " + hitCount + ")", true);

        if (hitCount >= HITS_UNTIL_HOSTILE) {
            turnHostile(owner);
        } else if (hitCount >= HITS_UNTIL_WARNING) {
            mood = Mood.WARNED;
            say(owner, "Das ist deine letzte Chance.");
        } else {
            playSound(SoundEvents.PLAYER_HURT, 1.0f, 1.0f);
            say(owner, "Au... das war nicht nett.");
        }
    }

    private void turnHostile(Player owner) {
        mood = Mood.HOSTILE;
        say(owner, "Du hast es so gewollt.");
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(HOSTILE_SPEED);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(HOSTILE_DAMAGE);
        setTarget(owner);
    }

    private void say(Player to, String text) {
        to.sendSystemMessage(Component.literal("<Mira> " + text));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && mood == Mood.HOSTILE && getTarget() == null) {
            Player owner = getOwner();
            if (owner != null && owner.isAlive() && !owner.isCreative() && !owner.isSpectator()) {
                setTarget(owner);
            }
        }
    }

    // ---------- Speichern ----------
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Owner", ownerUuid == null ? "" : ownerUuid.toString());
        output.putInt("Mood", mood.ordinal());
        output.putInt("Hits", hitCount);
        output.putLong("LastHit", lastHitTick);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String o = input.getStringOr("Owner", "");
        ownerUuid = o.isEmpty() ? null : UUID.fromString(o);
        mood = Mood.values()[Math.max(0, Math.min(2, input.getIntOr("Mood", 0)))];
        hitCount = input.getIntOr("Hits", 0);
        lastHitTick = input.getLongOr("LastHit", 0L);
        if (mood == Mood.HOSTILE) {
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(HOSTILE_SPEED);
            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(HOSTILE_DAMAGE);
        }
    }
}
