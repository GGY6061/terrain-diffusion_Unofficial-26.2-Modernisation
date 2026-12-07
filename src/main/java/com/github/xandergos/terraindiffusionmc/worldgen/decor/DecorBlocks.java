package com.github.xandergos.terraindiffusionmc.worldgen.decor;

import com.github.xandergos.terraindiffusionmc.worldgen.decor.GroundDecorBlock.Kind;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ground decoration blocks: pebbles, rocks and boulders of each rock, sticks of each wood, and a few
 * single objects. Their ids, models, names and loot tables are written by {@code tools/worldgen/decor.py};
 * the material and wood names here must match the ones there.
 */
public final class DecorBlocks {
    public static final String MOD_ID = "terrain-diffusion-mc";

    /** Rock materials, each with the vanilla block whose look and sound it takes. */
    public enum Rock {
        STONE("stone", SoundType.STONE, MapColor.STONE),
        ANDESITE("andesite", SoundType.STONE, MapColor.STONE),
        DIORITE("diorite", SoundType.STONE, MapColor.QUARTZ),
        GRANITE("granite", SoundType.STONE, MapColor.DIRT),
        TUFF("tuff", SoundType.TUFF, MapColor.TERRACOTTA_GRAY),
        DEEPSLATE("deepslate", SoundType.DEEPSLATE, MapColor.DEEPSLATE),
        CALCITE("calcite", SoundType.CALCITE, MapColor.TERRACOTTA_WHITE),
        BASALT("basalt", SoundType.BASALT, MapColor.COLOR_BLACK),
        BLACKSTONE("blackstone", SoundType.STONE, MapColor.COLOR_BLACK),
        SANDSTONE("sandstone", SoundType.STONE, MapColor.SAND),
        RED_SANDSTONE("red_sandstone", SoundType.STONE, MapColor.COLOR_ORANGE),
        TERRACOTTA("terracotta", SoundType.STONE, MapColor.COLOR_ORANGE),
        MOSSY("mossy", SoundType.STONE, MapColor.STONE);

        public final String id;
        final SoundType sound;
        final MapColor color;

        Rock(String id, SoundType sound, MapColor color) {
            this.id = id;
            this.sound = sound;
            this.color = color;
        }

        private static final Map<String, Rock> BY_ID = new HashMap<>();

        static {
            for (Rock r : values()) BY_ID.put(r.id, r);
        }

        public static Rock byId(String id) {
            return BY_ID.get(id);
        }

        /** The rock a decoration lying on (or broken from) this block is made of, or null. */
        public static Rock of(BlockState s) {
            Block b = s.getBlock();
            if (b == Blocks.STONE || b == Blocks.COBBLESTONE || b == Blocks.SMOOTH_STONE) return STONE;
            if (b == Blocks.ANDESITE) return ANDESITE;
            if (b == Blocks.DIORITE) return DIORITE;
            if (b == Blocks.GRANITE) return GRANITE;
            if (b == Blocks.TUFF) return TUFF;
            if (b == Blocks.DEEPSLATE || b == Blocks.COBBLED_DEEPSLATE) return DEEPSLATE;
            if (b == Blocks.CALCITE) return CALCITE;
            if (b == Blocks.BASALT || b == Blocks.SMOOTH_BASALT) return BASALT;
            if (b == Blocks.BLACKSTONE) return BLACKSTONE;
            if (b == Blocks.SANDSTONE || b == Blocks.SMOOTH_SANDSTONE || b == Blocks.CUT_SANDSTONE) return SANDSTONE;
            if (b == Blocks.RED_SANDSTONE || b == Blocks.SMOOTH_RED_SANDSTONE || b == Blocks.CUT_RED_SANDSTONE) {
                return RED_SANDSTONE;
            }
            if (b == Blocks.MOSSY_COBBLESTONE) return MOSSY;
            if (s.is(net.minecraft.tags.BlockTags.TERRACOTTA)) return TERRACOTTA;
            return null;
        }
    }

    /** Woods for sticks, named as the vanilla log they look like. */
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry", "pale_oak");

    private static final Map<Rock, EnumMap<Kind, GroundDecorBlock>> ROCKS = new EnumMap<>(Rock.class);
    private static final Map<String, GroundDecorBlock> STICKS = new HashMap<>();
    private static final Map<String, GroundDecorBlock> ALL = new LinkedHashMap<>();
    public static GroundDecorBlock PINECONE, SEASHELL, DRIFTWOOD, BONES;
    private static final List<Item> ITEMS = new ArrayList<>();

    private DecorBlocks() {
    }

    public static GroundDecorBlock rock(Rock rock, Kind kind) {
        return ROCKS.get(rock).get(kind);
    }

    public static GroundDecorBlock sticks(String wood) {
        GroundDecorBlock b = STICKS.get(wood);
        return b != null ? b : STICKS.get("oak");
    }

    public static Map<String, GroundDecorBlock> all() {
        return ALL;
    }

    /** Registers the blocks, their items and the creative tab. Called once from the mod initializer. */
    public static void register() {
        for (Rock r : Rock.values()) {
            EnumMap<Kind, GroundDecorBlock> m = new EnumMap<>(Kind.class);
            for (Kind k : new Kind[]{Kind.PEBBLES, Kind.ROCK, Kind.BOULDER}) {
                m.put(k, block(r.id + "_" + k.id, k, r.sound, r.color));
            }
            ROCKS.put(r, m);
        }
        for (String w : WOODS) {
            STICKS.put(w, block(w + "_sticks", Kind.STICKS, w.equals("cherry") ? SoundType.CHERRY_WOOD : SoundType.WOOD,
                    MapColor.WOOD));
        }
        PINECONE = block("pinecone", Kind.PINECONE, SoundType.WOOD, MapColor.PODZOL);
        SEASHELL = block("seashell", Kind.SEASHELL, SoundType.CALCITE, MapColor.TERRACOTTA_WHITE);
        DRIFTWOOD = block("driftwood", Kind.DRIFTWOOD, SoundType.WOOD, MapColor.WOOL);
        BONES = block("bones", Kind.BONES, SoundType.BONE_BLOCK, MapColor.SAND);

        Identifier tab = Identifier.fromNamespaceAndPath(MOD_ID, "ground_decorations");
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tab, FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + MOD_ID + ".ground_decorations"))
                .icon(() -> new ItemStack(rock(Rock.ANDESITE, Kind.ROCK)))
                .displayItems((params, out) -> ITEMS.forEach(out::accept))
                .build());
    }

    private static GroundDecorBlock block(String name, Kind kind, SoundType sound, MapColor color) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .setId(ResourceKey.create(Registries.BLOCK, id))
                .mapColor(color).sound(sound).instabreak().noOcclusion()
                .pushReaction(PushReaction.DESTROY);
        if (!kind.collides) p = p.noCollision();
        if (kind.offset) p = p.offsetType(BlockBehaviour.OffsetType.XZ);
        GroundDecorBlock block = Registry.register(BuiltInRegistries.BLOCK, id, new GroundDecorBlock(kind, p));
        Item item = Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
        ITEMS.add(item);
        ALL.put(name, block);
        return block;
    }
}
