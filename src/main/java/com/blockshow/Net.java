package com.blockshow;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class Net {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            BlockShow.id("main"), () -> "1", "1"::equals, "1"::equals);

    public record State(int money, int active, int progress, int done, String line, boolean menu) {
        void write(FriendlyByteBuf b) {
            b.writeInt(money); b.writeInt(active); b.writeInt(progress); b.writeInt(done);
            b.writeUtf(line); b.writeBoolean(menu);
        }
        static State read(FriendlyByteBuf b) {
            return new State(b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readUtf(), b.readBoolean());
        }
    }

    public record Choose(int index) {}

    static void register() {
        CHANNEL.registerMessage(0, State.class, State::write, State::read, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.receive(msg)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(1, Choose.class, (m, b) -> b.writeInt(m.index()), b -> new Choose(b.readInt()),
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) ShowEvents.start(p, msg.index());
                    });
                    ctx.get().setPacketHandled(true);
                });
    }

    static void toClient(ServerPlayer p, State s) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), s);
    }

    static void choose(int index) {
        CHANNEL.sendToServer(new Choose(index));
    }
}
