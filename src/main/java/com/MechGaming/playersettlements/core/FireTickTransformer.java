package com.MechGaming.playersettlements.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

public final class FireTickTransformer implements IClassTransformer {
    private static final String HOOK = "com/MechGaming/playersettlements/common/WorldProtection";
    private static final String WORLD = "Lnet/minecraft/world/World;";
    private static final String POS = "Lnet/minecraft/util/math/BlockPos;";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String FACE = "Lnet/minecraft/util/EnumFacing;";

    @Override public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !"net.minecraft.block.BlockFire".equals(transformedName)) return bytes;
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        boolean spread = false, burn = false;
        for (MethodNode method : type.methods) {
            boolean updateTick = (method.name.equals("updateTick") || method.name.equals("func_180650_b"))
                    && method.desc.equals("(" + WORLD + POS + STATE + "Ljava/util/Random;)V");
            if (updateTick) {
                spread = replaceFireWrites(method, 2, POS, "spread");
            } else if (method.name.equals("tryCatchFire") && method.desc.equals(
                    "(" + WORLD + POS + "ILjava/util/Random;I" + FACE + ")V")) {
                guardNeighborBurn(method);
                burn = replaceFireWrites(method, 6, FACE, "igniteBurnedBlock");
            }
        }
        if (!burn || !spread) throw new IllegalStateException("Could not install World Settlement fire spread hooks");
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);
        return writer.toByteArray();
    }

    private static boolean replaceFireWrites(MethodNode method, int local, String argument, String hook) {
        boolean replaced = false;
        for (AbstractInsnNode node : method.instructions.toArray()) {
            if (!(node instanceof MethodInsnNode)) continue;
            MethodInsnNode call = (MethodInsnNode) node;
            if (call.owner.equals("net/minecraft/world/World")
                    && (call.name.equals("setBlockState") || call.name.equals("func_180501_a"))
                    && call.desc.equals("(" + POS + STATE + "I)Z")) {
                method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, local));
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK,
                        hook, "(" + WORLD + POS + STATE + "I" + argument + ")Z", false));
                replaced = true;
            }
        }
        return replaced;
    }

    private static void guardNeighborBurn(MethodNode method) {
        LabelNode vanilla = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ALOAD, 1));
        guard.add(new VarInsnNode(Opcodes.ALOAD, 2));
        guard.add(new VarInsnNode(Opcodes.ALOAD, 6));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "preventsNeighborBurn",
                "(" + WORLD + POS + FACE + ")Z", false));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, vanilla));
        guard.add(new InsnNode(Opcodes.RETURN));
        guard.add(vanilla);
        guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(guard);
    }
}
