package dev.flintfall;

import java.util.*;
import java.util.function.*;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;

/** Something of Flintfall that gets registered when it is first asked for, or at the start at the latest. */
public final class Reg<T> implements Supplier<T> {
    private static final List<Reg<?>> ALL = new ArrayList<>();
    private static Identifier making;
    final String name; private final Function<Identifier, T> make; private T value;
    private Reg(String n, Function<Identifier, T> f) { name = n; make = f; ALL.add(this); }

    @Override public T get() {
        if (value != null) return value;
        Identifier was = making; making = Flintfall.id(name);
        try { return value = make.apply(making); } finally { making = was; }
    }
    @SuppressWarnings("unchecked") public Holder<T> holder(Registry<T> r) { return r.wrapAsHolder(get()); }
    /** Everything that has not been asked for yet. */
    static void all() { for (int i = 0; i < ALL.size(); i++) ALL.get(i).get(); }

    /** Block properties for the block that is being made right now. */
    static BlockBehaviour.Properties props() { return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, making)); }
    static ResourceKey<EntityType<?>> entityKey() { return ResourceKey.create(Registries.ENTITY_TYPE, making); }
    @SafeVarargs static <E extends BlockEntity> BlockEntityType<E> be(FabricBlockEntityTypeBuilder.Factory<E> f, Block... b) { return FabricBlockEntityTypeBuilder.<E>create(f, b).build(); }

    /** One kind of registry. */
    static class Of<B> {
        final Registry<B> to;
        Of(Registry<B> r) { to = r; }
        <T extends B> Reg<T> register(String n, Supplier<T> s) { return new Reg<>(n, id -> Registry.register(to, id, s.get())); }
    }
    static final class ItemsOf extends Of<Item> {
        final Map<String, Reg<Item>> entries = new LinkedHashMap<>();
        ItemsOf() { super(BuiltInRegistries.ITEM); }
        void registerItem(String n, Function<Item.Properties, Item> f) {
            if (Same.AS.containsKey(n) || entries.containsKey(n)) return;
            entries.put(n, new Reg<>(n, id -> { Item i = Registry.register(to, id, f.apply(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)))); if (i instanceof BlockItem b) b.registerBlocks(Item.BY_BLOCK, i); return i; }));
        }
        void registerSimpleItem(String n) { registerItem(n, Item::new); }
        void registerSimpleBlockItem(Reg<? extends Block> b) { registerItem(b.name, p -> new BlockItem(b.get(), p.useBlockDescriptionPrefix())); }
        Collection<Reg<Item>> getEntries() { return entries.values(); }
    }
}
