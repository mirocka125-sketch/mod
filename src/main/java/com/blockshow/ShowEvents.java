package com.blockshow;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class ShowEvents {
    private static final double RADIUS = 4;

    /** Данные игрока, сохраняются после смерти и перезахода. */
    static CompoundTag data(Player p) {
        CompoundTag root = p.getPersistentData();
        CompoundTag saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        CompoundTag show = saved.getCompound("blockshow");
        saved.put("blockshow", show);
        return show;
    }

    static Challenge current(CompoundTag d) {
        return d.contains("active") ? Challenge.values()[d.getInt("active")] : null;
    }

    static void sync(ServerPlayer p, String line, boolean menu) {
        CompoundTag d = data(p);
        Net.toClient(p, new Net.State(d.getInt("money"), d.contains("active") ? d.getInt("active") : -1,
                d.getInt("progress"), d.getInt("done"), line, menu));
    }

    static void start(ServerPlayer p, int index) {
        CompoundTag d = data(p);
        if (!d.getBoolean("arrived") || index < 0 || index >= Challenge.values().length) return;
        if (d.contains("active")) { sync(p, "Сначала закончи текущий! (/show stop)", false); return; }
        Challenge c = Challenge.values()[index];
        d.putInt("active", index);
        d.putInt("progress", 0);
        d.putDouble("x", p.getX());
        d.putDouble("z", p.getZ());
        d.putString("dim", p.level().dimension().location().toString());
        sync(p, "Поехали! " + c.text + ". Приз: $" + c.reward, false);
    }

    static void fail(ServerPlayer p, String why) {
        data(p).remove("active");
        sync(p, "Провал! " + why + " Попробуй ещё раз.", false);
    }

    private static void win(ServerPlayer p, Challenge c) {
        CompoundTag d = data(p);
        d.remove("active");
        d.putInt("money", d.getInt("money") + c.reward);
        d.putInt("done", d.getInt("done") | (1 << c.ordinal()));
        ItemStack prize = new ItemStack(Items.EMERALD, Math.min(64, c.reward / 10000));
        if (!p.getInventory().add(prize)) p.drop(prize, false);
        p.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 150, 1, 1, 1, 0.3);
        sync(p, "НЕВЕРОЯТНО! Ты выиграл $" + c.reward + "!", false);
    }

    static void spawnHost(ServerPlayer p) {
        var level = p.serverLevel();
        level.getEntitiesOfClass(HostEntity.class, p.getBoundingBox().inflate(128)).forEach(HostEntity::discard);
        HostEntity host = BlockShow.HOST.get().create(level);
        if (host == null) return;
        BlockPos spot = p.blockPosition();
        // свободное место в паре блоков от игрока
        for (BlockPos pos : BlockPos.withinManhattan(p.blockPosition(), 4, 1, 4)) {
            if (pos.distSqr(p.blockPosition()) >= 4 && level.getBlockState(pos.below()).isSolid()
                    && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                spot = pos.immutable();
                break;
            }
        }
        host.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
        level.addFreshEntity(host);
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p, "", false);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var block = e.getPlacedBlock().getBlock();
        if (block instanceof BedBlock) data(p).putLong("bed", e.getPos().asLong());
        if (block instanceof DoorBlock) data(p).putLong("door", e.getPos().asLong());
    }

    /** Дом = твоя кровать под крышей и твоя дверь рядом. */
    private static boolean hasHouse(ServerPlayer p, CompoundTag d) {
        if (!d.contains("bed") || !d.contains("door")) return false;
        BlockPos bed = BlockPos.of(d.getLong("bed"));
        BlockPos door = BlockPos.of(d.getLong("door"));
        var level = p.serverLevel();
        return p.blockPosition().closerThan(bed, 24) && bed.closerThan(door, 16)
                && level.getBlockState(bed).getBlock() instanceof BedBlock
                && level.getBlockState(door).getBlock() instanceof DoorBlock
                && !level.canSeeSky(bed.above());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !p.isAlive()) return;
        CompoundTag d = data(p);
        if (!d.getBoolean("arrived")) {
            if (p.tickCount % 40 == 0 && hasHouse(p, d)) {
                d.putBoolean("arrived", true);
                spawnHost(p);
                sync(p, "Вот это дом! Я Мистер Джекпот. Нажми на меня правой кнопкой!", false);
            }
            return;
        }
        Challenge c = current(d);
        if (c == null) return;
        int progress = d.getInt("progress");
        if (c == Challenge.CIRCLE) {
            double dx = p.getX() - d.getDouble("x"), dz = p.getZ() - d.getDouble("z");
            boolean sameDim = p.level().dimension().location().toString().equals(d.getString("dim"));
            if (!sameDim || dx * dx + dz * dz > RADIUS * RADIUS) { fail(p, "Ты вышел из круга."); return; }
            if (p.tickCount % 5 == 0) {
                for (int i = 0; i < 48; i++) {
                    double a = i * Math.PI / 24;
                    p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, false,
                            d.getDouble("x") + Math.cos(a) * RADIUS, p.getY() + 0.2,
                            d.getDouble("z") + Math.sin(a) * RADIUS, 1, 0, 0, 0, 0);
                }
            }
        }
        if (c.timed) progress++;
        else if (c == Challenge.LOGS) progress = p.getInventory().countItem(Items.OAK_LOG);
        else if (c == Challenge.DIAMONDS) progress = p.getInventory().countItem(Items.DIAMOND);
        else if (c == Challenge.SKY) progress = Math.max(0, p.getBlockY());
        d.putInt("progress", progress);
        if (progress >= c.goal) win(p, c);
        else if (p.tickCount % 10 == 0) sync(p, "", false);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getAmount() > 0 && current(data(p)) == Challenge.NO_DAMAGE)
            fail(p, "Ты получил урон.");
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && current(data(p)) == Challenge.NO_JUMP)
            fail(p, "Ты прыгнул.");
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Challenge c = current(data(p));
            if (c != null && c.timed) fail(p, "Ты погиб.");
        } else if (e.getEntity() instanceof Zombie && e.getSource().getEntity() instanceof ServerPlayer p) {
            CompoundTag d = data(p);
            if (current(d) == Challenge.ZOMBIES) d.putInt("progress", d.getInt("progress") + 1);
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("show")
                .then(Commands.literal("come").executes(ShowEvents::come))
                .then(Commands.literal("stop").executes(ShowEvents::stop)));
    }

    private static int come(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (!data(p).getBoolean("arrived")) { sync(p, "Сначала построй дом с кроватью и дверью!", false); return 0; }
        spawnHost(p);
        sync(p, "Я тут!", false);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        data(p).remove("active");
        sync(p, "Челлендж отменён.", false);
        return 1;
    }
}
