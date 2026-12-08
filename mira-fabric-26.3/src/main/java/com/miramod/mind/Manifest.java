package com.miramod.mind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;

/** Wie Mira im Spiel sichtbar/hörbar wird. Nichts davon zerstört etwas. */
public final class Manifest {
    private static final Deque<BlockPos> SIGNS = new ArrayDeque<>();

    // ---------- Geräusche (nur für diesen Spieler) ----------
    public static void sound(ServerPlayer p, String kind) {
        SoundEvent ev = switch (kind == null ? "" : kind) {
            case "heartbeat" -> SoundEvents.WARDEN_HEARTBEAT;
            case "footsteps" -> SoundEvents.STONE_STEP;
            case "creak" -> SoundEvents.WOODEN_DOOR_OPEN;
            default -> SoundEvents.WARDEN_NEARBY_CLOSE; // "whisper"
        };
        p.playNotifySound(ev, SoundSource.AMBIENT, 0.8f, 0.7f + p.getRandom().nextFloat() * 0.3f);
    }

    // ---------- Schild in der Nähe ----------
    public static boolean placeSign(ServerPlayer p, String text) {
        ServerLevel level = (ServerLevel) p.level();
        RandomSource rnd = level.getRandom();
        BlockPos base = p.blockPosition();
        for (int i = 0; i < 40; i++) {
            int dx = (rnd.nextInt(2) == 0 ? -1 : 1) * (3 + rnd.nextInt(6));
            int dz = (rnd.nextInt(2) == 0 ? -1 : 1) * (3 + rnd.nextInt(6));
            for (int dy = 2; dy >= -2; dy--) {
                BlockPos pos = base.offset(dx, dy, dz);
                if (level.getBlockState(pos).isAir()
                        && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                    BlockState st = Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rnd.nextInt(16));
                    level.setBlock(pos, st, 3);
                    BlockEntity be = level.getBlockEntity(pos);
                    if (be instanceof SignBlockEntity sign) {
                        SignText t = new SignText();
                        List<String> lines = wrap(text);
                        for (int l = 0; l < Math.min(4, lines.size()); l++) t = t.setMessage(l, Component.literal(lines.get(l)));
                        sign.setText(t, true);
                        sign.setChanged();
                        level.sendBlockUpdated(pos, st, st, 3);
                    }
                    SIGNS.addLast(pos);
                    int max = Math.max(1, MiraConfig.get().maxSigns);
                    while (SIGNS.size() > max) { // älteste Schilder wieder entfernen
                        BlockPos old = SIGNS.removeFirst();
                        if (level.getBlockState(old).getBlock() == Blocks.OAK_SIGN) level.removeBlock(old, false);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.trim().split("\\s+")) {
            if (cur.length() + w.length() + (cur.length() > 0 ? 1 : 0) > 15) {
                if (cur.length() > 0) { lines.add(cur.toString()); cur.setLength(0); }
                if (w.length() > 15) w = w.substring(0, 15);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return lines;
    }

    // ---------- Umgestellte Dinge: Item-Rahmen drehen oder Tür auf/zu ----------
    public static boolean tamper(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        var frames = level.getEntitiesOfClass(ItemFrame.class, p.getBoundingBox().inflate(24), f -> !f.getItem().isEmpty());
        if (!frames.isEmpty()) {
            ItemFrame f = frames.get(level.getRandom().nextInt(frames.size()));
            f.setRotation((f.getRotation() + 1 + level.getRandom().nextInt(3)) % 8);
            return true;
        }
        BlockPos base = p.blockPosition();
        List<BlockPos> doors = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-12, -4, -12), base.offset(12, 4, 12))) {
            BlockState s = level.getBlockState(pos);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                doors.add(pos.immutable());
            }
        }
        if (doors.isEmpty()) return false;
        BlockPos dp = doors.get(level.getRandom().nextInt(doors.size()));
        BlockState ds = level.getBlockState(dp);
        ((DoorBlock) ds.getBlock()).setOpen(null, level, ds, dp, !ds.getValue(DoorBlock.OPEN));
        return true;
    }
}
