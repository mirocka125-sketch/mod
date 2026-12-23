package com.blockshow;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(BlockShow.ID)
public class BlockShow {
    public static final String ID = "blockshow";
    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<HostEntity>> HOST = ENTITIES.register("host",
            () -> EntityType.Builder.of(HostEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).build("host"));

    public BlockShow() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(HOST.get(), HostEntity.attributes().build()));
        Net.register();
        MinecraftForge.EVENT_BUS.register(ShowEvents.class);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
