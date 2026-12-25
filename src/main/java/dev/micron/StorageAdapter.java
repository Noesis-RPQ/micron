package dev.micron;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import net.minecraft.util.SimpleBitStorage;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import static org.objectweb.asm.Opcodes.*;

final class StorageAdapter {
    interface Factory {
        TileStorage make(int bits, byte[] data);
    }

    // Every extension method runs on the actual, writable storage transformed by other mods.
    static Factory create() {
        try {
            var extras = Arrays.stream(SimpleBitStorage.class.getInterfaces())
                .filter(i -> !i.isAssignableFrom(TileStorage.class)).toList();
            if (extras.isEmpty()) return TileStorage::new;
            var parent = Type.getInternalName(TileStorage.class);
            var name = parent + "$Extended";
            var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            writer.visit(V21, ACC_FINAL | ACC_SUPER | ACC_SYNTHETIC, name, null, parent,
                extras.stream().map(Type::getInternalName).toArray(String[]::new));
            var constructor = writer.visitMethod(0, "<init>", "(I[B)V", null, null);
            constructor.visitCode();
            constructor.visitVarInsn(ALOAD, 0);
            constructor.visitVarInsn(ILOAD, 1);
            constructor.visitVarInsn(ALOAD, 2);
            constructor.visitMethodInsn(INVOKESPECIAL, parent, "<init>", "(I[B)V", false);
            constructor.visitInsn(RETURN);
            constructor.visitMaxs(0, 0);
            constructor.visitEnd();

            var signatures = new HashSet<String>();
            for (var i : extras) {
                if (!Modifier.isPublic(i.getModifiers()) || i.isSealed()) {
                    throw new IllegalAccessException(i.getTypeName());
                }
                for (var method : i.getMethods()) {
                    if (Modifier.isStatic(method.getModifiers())) continue;
                    if (method.getDeclaringClass().isAssignableFrom(TileStorage.class)) continue;
                    String desc = Type.getMethodDescriptor(method);
                    if (!signatures.add(method.getName() + desc)) continue;
                    var m = writer.visitMethod(ACC_PUBLIC, method.getName(), desc, null, null);
                    m.visitCode();
                    m.visitVarInsn(ALOAD, 0);
                    m.visitMethodInsn(INVOKEVIRTUAL, parent, "mutable",
                        "()" + Type.getDescriptor(SimpleBitStorage.class), false);
                    int slot = 1;
                    for (var type : Type.getArgumentTypes(desc)) {
                        m.visitVarInsn(type.getOpcode(ILOAD), slot);
                        slot += type.getSize();
                    }
                    m.visitMethodInsn(INVOKEINTERFACE, Type.getInternalName(i), method.getName(), desc, true);
                    m.visitInsn(Type.getReturnType(desc).getOpcode(IRETURN));
                    m.visitMaxs(0, 0);
                    m.visitEnd();
                }
            }
            writer.visitEnd();
            var lookup = MethodHandles.lookup().defineHiddenClass(writer.toByteArray(), true);
            var init = lookup.findConstructor(lookup.lookupClass(), MethodType.methodType(void.class, int.class, byte[].class))
                .asType(MethodType.methodType(TileStorage.class, int.class, byte[].class));
            return (bits, data) -> {
                try { return (TileStorage)init.invokeExact(bits, data); }
                catch (RuntimeException | Error e) { throw e; }
                catch (Throwable e) { throw new IllegalStateException(e); }
            };
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            System.getLogger("Micron").log(System.Logger.Level.INFO, "Keeping native block storage", e);
            return null;
        }
    }
}
