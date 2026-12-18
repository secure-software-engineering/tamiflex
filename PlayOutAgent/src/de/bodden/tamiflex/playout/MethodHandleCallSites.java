/*******************************************************************************
 * Copyright (c) 2026 Gauravsingh Sisodia.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 *
 * Contributors:
 *     Gauravsingh Sisodia - initial implementation
 ******************************************************************************/
package de.bodden.tamiflex.playout;

import static org.objectweb.asm.Opcodes.ACC_STATIC;
import static org.objectweb.asm.Opcodes.ACONST_NULL;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.DUP;
import static org.objectweb.asm.Opcodes.ILOAD;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.ISTORE;
import static org.objectweb.asm.Opcodes.POP;
import static org.objectweb.asm.Opcodes.TOP;

import java.lang.instrument.ClassFileTransformer;
import java.nio.charset.StandardCharsets;
import java.security.ProtectionDomain;
import java.util.Arrays;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.LocalVariablesSorter;

/**
 * Inserts Objects.requireNonNullElse(handle, firstArgument) before each invocation of a method
 * handle in application classes. See {@link
 * de.bodden.tamiflex.playout.transformation.invoke.MethodHandleInvokeTransformation}.
 */
public class MethodHandleCallSites implements ClassFileTransformer {

  private static final String METHOD_HANDLE = "java/lang/invoke/MethodHandle";

  @Override
  public byte[] transform(
      ClassLoader loader,
      String className,
      Class<?> classBeingRedefined,
      ProtectionDomain protectionDomain,
      byte[] classfileBuffer) {
    // Classes of the boot class path: the JDK's own use of method handles is not of interest
    if (loader == null || !mentionsMethodHandle(classfileBuffer)) return null;
    try {
      ClassReader reader = new ClassReader(classfileBuffer);
      // Not COMPUTE_FRAMES, as this could load further application classes
      ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
      boolean[] changed = {false};
      reader.accept(
          new ClassVisitor(ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(
                int access, String name, String desc, String signature, String[] exceptions) {
              MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
              return mv == null ? null : new CallSiteVisitor(access, desc, mv, changed);
            }
          },
          ClassReader.EXPAND_FRAMES);
      return changed[0] ? writer.toByteArray() : null;
    } catch (RuntimeException e) {
      System.err.println("WARNING: Cannot log method handles invoked by " + className + ": " + e);
      return null;
    }
  }

  private static boolean mentionsMethodHandle(byte[] classFile) {
    return new String(classFile, StandardCharsets.ISO_8859_1).contains(METHOD_HANDLE);
  }

  private static class CallSiteVisitor extends LocalVariablesSorter {
    private final boolean[] changed;

    CallSiteVisitor(int access, String desc, MethodVisitor mv, boolean[] changed) {
      super(ASM9, access & ACC_STATIC, desc, mv);
      this.changed = changed;
    }

    /** The new variables are only used between two frames, hence do not add them to any frame. */
    @Override
    protected void updateNewLocals(Object[] newLocals) {
      Arrays.fill(newLocals, TOP);
    }

    @Override
    public void visitMethodInsn(
        int opcode, String owner, String name, String desc, boolean isInterface) {
      if (owner.equals(METHOD_HANDLE)
          && (name.equals("invoke")
              || name.equals("invokeExact")
              || name.equals("invokeWithArguments"))) {
        changed[0] = true;
        // Stack: [..., handle, arguments]
        Type[] types = Type.getArgumentTypes(desc);
        int[] locals = new int[types.length];
        for (int i = types.length - 1; i >= 0; i--) {
          locals[i] = newLocal(types[i]);
          mv.visitVarInsn(types[i].getOpcode(ISTORE), locals[i]);
        }
        // Stack: [..., handle]
        mv.visitInsn(DUP);
        // The first argument is the receiver, if the target is an instance method
        if (types.length > 0 && types[0].getSort() >= Type.ARRAY)
          mv.visitVarInsn(types[0].getOpcode(ILOAD), locals[0]);
        else mv.visitInsn(ACONST_NULL);
        mv.visitMethodInsn(
            INVOKESTATIC,
            "java/util/Objects",
            "requireNonNullElse",
            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            false);
        mv.visitInsn(POP);
        for (int i = 0; i < types.length; i++)
          mv.visitVarInsn(types[i].getOpcode(ILOAD), locals[i]);
        // Stack: [..., handle, arguments]
      }
      super.visitMethodInsn(opcode, owner, name, desc, isInterface);
    }
  }
}
