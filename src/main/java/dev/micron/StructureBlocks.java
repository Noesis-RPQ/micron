package dev.micron;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Cold, sorted structure records loaded from NBT. Exposed records keep their identity. */
public final class StructureBlocks extends AbstractList<StructureBlockInfo> implements RandomAccess {
    private static final int SHIFT = 6, PAGE = 1 << SHIFT;
    private static final VarHandle ELEMENT = MethodHandles.arrayElementVarHandle(Object[].class);
    private final int length, minX, minY, minZ, xBits, yBits, positionBits;
    private Object[] pages;
    private BlockState[] states;
    private StructureBlockInfo[] tagged;
    private ArrayList<StructureBlockInfo> mutable;

    public static List<StructureBlockInfo> compact(List<StructureBlockInfo> source) {
        if (source.getClass() != ArrayList.class || source.size() < PAGE) return source;
        var palette = new IdentityHashMap<BlockState, Integer>();
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0;
        int x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        int tags = 0;
        for (var info : source) {
            if (info == null || info.pos() == null || info.pos().getClass() != BlockPos.class
                    || info.state() == null) return source;
            if (info.nbt() != null) {
                tags++;
                continue;
            }
            BlockPos pos = info.pos();
            x0 = Math.min(x0, pos.getX()); x1 = Math.max(x1, pos.getX());
            y0 = Math.min(y0, pos.getY()); y1 = Math.max(y1, pos.getY());
            z0 = Math.min(z0, pos.getZ()); z1 = Math.max(z1, pos.getZ());
            if (!palette.containsKey(info.state())) palette.put(info.state(), palette.size());
        }
        // A negative word is an index into the sparse table of original records with live NBT.
        // Unsigned subtraction also handles coordinates on opposite sides of Integer.MIN_VALUE.
        int x = bits(x1 - x0), y = bits(y1 - y0), z = bits(z1 - z0);
        if (tags > source.size() / 2 || x + y + z + bits(palette.size() - 1) > 31) return source;
        return new StructureBlocks(source, palette, tags, x0, y0, z0, x, y, z);
    }

    private static int bits(int range) {
        return 32 - Integer.numberOfLeadingZeros(range);
    }

    private StructureBlocks(List<StructureBlockInfo> source, IdentityHashMap<BlockState, Integer> palette,
                            int tags, int x0, int y0, int z0, int x, int y, int z) {
        minX = x0; minY = y0; minZ = z0;
        xBits = x; yBits = y; positionBits = x + y + z;
        length = source.size();
        states = new BlockState[palette.size()];
        palette.forEach((state, index) -> states[index] = state);
        tagged = tags == 0 ? null : new StructureBlockInfo[tags];
        pages = new Object[((length - 1) >>> SHIFT) + 1];
        int tag = 0;
        for (int page = 0; page < pages.length; page++) {
            int base = page << SHIFT;
            int[] words = new int[Math.min(PAGE, length - base)];
            for (int j = 0; j < words.length; j++) {
                var info = source.get(base + j);
                if (info.nbt() != null) {
                    tagged[tag] = info;
                    words[j] = ~tag++;
                } else {
                    BlockPos pos = info.pos();
                    words[j] = (pos.getX() - x0) | ((pos.getY() - y0) << x)
                        | ((pos.getZ() - z0) << (x + y)) | (palette.get(info.state()) << positionBits);
                }
            }
            pages[page] = words;
        }
    }

    private StructureBlockInfo decode(int word) {
        if (word < 0) return tagged[~word];
        int x = minX + (word & ((1 << xBits) - 1));
        int y = minY + ((word >>> xBits) & ((1 << yBits) - 1));
        int z = minZ + ((word & ((1 << positionBits) - 1)) >>> (xBits + yBits));
        return new StructureBlockInfo(new BlockPos(x, y, z), states[word >>> positionBits], null);
    }

    @Override public int size() { return mutable == null ? length : mutable.size(); }

    @Override public StructureBlockInfo get(int index) {
        if (mutable != null) return mutable.get(index);
        Objects.checkIndex(index, length);
        int page = index >>> SHIFT;
        Object data = ELEMENT.getAcquire(pages, page);
        StructureBlockInfo[] records = data instanceof int[] words ? expand(page, words) : (StructureBlockInfo[])data;
        return records[index & (PAGE - 1)];
    }

    private StructureBlockInfo[] expand(int page, int[] words) {
        var records = new StructureBlockInfo[words.length];
        for (int i = 0; i < words.length; i++) records[i] = decode(words[i]);
        // Multiple world generation workers may read the same immutable template concurrently.
        Object prior = ELEMENT.compareAndExchange(pages, page, words, records);
        return prior == words ? records : (StructureBlockInfo[])prior;
    }

    // Vanilla Palette.blocks(Block) filters by state. Skip decoding non-matching pages.
    public List<StructureBlockInfo> matching(Block block) {
        var result = new ArrayList<StructureBlockInfo>();
        if (mutable != null) {
            for (var info : mutable) if (info.state().is(block)) result.add(info);
            return result;
        }
        for (int p = 0; p < pages.length; p++) {
            Object data = ELEMENT.getAcquire(pages, p);
            if (data instanceof int[] words) {
                for (int j = 0; j < words.length; j++) {
                    int word = words[j];
                    BlockState state = word < 0 ? tagged[~word].state() : states[word >>> positionBits];
                    if (state.is(block)) result.add(get((p << SHIFT) + j));
                }
            } else {
                for (var info : (StructureBlockInfo[])data) if (info.state().is(block)) result.add(info);
            }
        }
        return result;
    }

    private ArrayList<StructureBlockInfo> writable() {
        if (mutable == null) {
            var copy = new ArrayList<StructureBlockInfo>(length);
            for (int i = 0; i < length; i++) copy.add(get(i));
            mutable = copy;
            pages = null;
            states = null;
            tagged = null;
        }
        return mutable;
    }

    @Override public StructureBlockInfo set(int index, StructureBlockInfo value) {
        return writable().set(index, value);
    }

    @Override public void add(int index, StructureBlockInfo value) {
        writable().add(index, value);
        modCount++;
    }

    @Override public StructureBlockInfo remove(int index) {
        var prior = writable().remove(index);
        modCount++;
        return prior;
    }
}
