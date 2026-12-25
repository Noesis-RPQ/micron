package dev.micron;

import java.nio.file.Path;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.jar.JarFile;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Palette;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Compare the sorted vanilla records before and after replacing the private palette list. */
public final class StructureOracle {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static ArrayList<StructureBlockInfo> records(int count) {
        var list = new ArrayList<StructureBlockInfo>();
        for (int i = 0; i < count; i++) {
            var pos = new BlockPos(i - 128, -i % 3, i % 11);
            var state = (i % 5 == 0 ? Blocks.GOLD_BLOCK : Blocks.STONE).defaultBlockState();
            list.add(new StructureBlockInfo(pos, state, i % 17 == 0 ? new CompoundTag() : null));
        }
        return list;
    }

    private static void boundaries() throws Exception {
        var source = records(257);
        var list = (StructureBlocks)StructureBlocks.compact(source);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(5)) {
            var reads = new ArrayList<Future<Object[]>>();
            for (int i = 0; i < 5; i++) reads.add(pool.submit(() -> {
                start.await();
                return list.toArray();
            }));
            start.countDown();
            for (var read : reads) {
                var snapshot = read.get();
                for (int i = 0; i < snapshot.length; i++)
                    check(snapshot[i] == list.get(i), "unstable record identity");
            }
        }
        check(list.equals(source), "partial last page");
        check(list.get(0) == source.getFirst(), "tagged record copied");
        source.getFirst().nbt().putInt("live", 9);
        check(list.get(0).nbt() == source.getFirst().nbt(), "tag detached");
        list.add(64, source.get(2));
        source.add(64, source.get(2));
        check(list.set(0, list.get(3)).equals(source.set(0, source.get(3))), "set");
        check(list.remove(128).equals(source.remove(128)), "remove");
        list.subList(30, 94).clear();
        source.subList(30, 94).clear();
        check(list.equals(source), "write-through list");
        check(list.matching(Blocks.STONE).equals(source.stream().filter(i -> i.state().is(Blocks.STONE)).toList()),
                "filter after mutation");
        var edge = records(64);
        var stone = Blocks.STONE.defaultBlockState();
        edge.replaceAll(i -> new StructureBlockInfo(BlockPos.ZERO, stone, null));
        edge.set(1, new StructureBlockInfo(new BlockPos(Integer.MAX_VALUE, 0, 0), stone, null));
        var packed = StructureBlocks.compact(edge);
        check(packed != edge && packed.equals(edge), "31-bit coordinate");
        edge.set(2, new StructureBlockInfo(new BlockPos(-1, 0, 0), stone, null));
        check(StructureBlocks.compact(edge) == edge, "overflow");
        edge.set(2, new StructureBlockInfo(new BlockPos.MutableBlockPos(), stone, null));
        check(StructureBlocks.compact(edge) == edge, "mutable coordinate");
        edge.replaceAll(i -> new StructureBlockInfo(BlockPos.ZERO, stone, new CompoundTag()));
        check(StructureBlocks.compact(edge) == edge, "dense NBT");
        var small = records(63);
        check(StructureBlocks.compact(small) == small, "small palette");
        var external = List.copyOf(source);
        check(StructureBlocks.compact(external) == external, "foreign list");
    }

    @SuppressWarnings("unchecked")
    private static void corpus() throws Exception {
        var palettes = StructureTemplate.class.getDeclaredField("palettes");
        palettes.setAccessible(true);
        var constructor = Palette.class.getDeclaredConstructor(List.class);
        constructor.setAccessible(true);
        var templateConstructor = StructureTemplate.class.getDeclaredConstructor();
        templateConstructor.setAccessible(true);
        var load = StructureTemplate.class.getMethod("load", HolderGetter.class, CompoundTag.class);
        boolean factory = Modifier.isStatic(load.getModifiers());
        // Registry gained HolderGetter directly after 1.21.1.
        Object registry = BuiltInRegistries.BLOCK;
        var lookup = (HolderGetter<Block>)(registry instanceof HolderGetter<?> ? registry
                : Registry.class.getMethod("asLookup").invoke(registry));
        var path = Path.of(StructureTemplate.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        int files = 0, packed = 0, records = 0;
        try (var jar = new JarFile(path.toFile())) {
            for (var entry : jar.stream().filter(e -> e.getName().startsWith("data/minecraft/structure/")
                    && e.getName().endsWith(".nbt")).toList()) {
                StructureTemplate template = factory ? null : templateConstructor.newInstance();
                try (var in = jar.getInputStream(entry)) {
                    var result = load.invoke(template, lookup, NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()));
                    if (factory) template = (StructureTemplate)result;
                }
                var expected = template.save(new CompoundTag());
                var all = (List<Palette>)palettes.get(template);
                for (int i = 0; i < all.size(); i++) {
                    var original = all.get(i);
                    if (!(StructureBlocks.compact(original.blocks()) instanceof StructureBlocks list)) continue;
                    for (var block : List.of(Blocks.JIGSAW, Blocks.STRUCTURE_BLOCK, Blocks.AIR, Blocks.STONE))
                        check(list.matching(block).equals(original.blocks(block)), entry.getName() + " filter");
                    check(Arrays.equals(list.toArray(), original.blocks().toArray()), entry.getName() + " order");
                    all.set(i, constructor.newInstance(list));
                    packed++;
                    records += list.size();
                }
                check(expected.equals(template.save(new CompoundTag())), entry.getName() + " NBT");
                files++;
            }
        }
        check(packed > 0 && records > 0, "no vanilla palettes exercised");
        System.out.printf("StructureOracle passed %d templates, %d packed palettes, %d records%n", files, packed, records);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        boundaries();
        corpus();
    }
}
