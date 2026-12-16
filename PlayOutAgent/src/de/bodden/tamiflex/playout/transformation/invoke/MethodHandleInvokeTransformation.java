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
package de.bodden.tamiflex.playout.transformation.invoke;

import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;

import de.bodden.tamiflex.playout.transformation.AbstractTransformation;
import java.util.Objects;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.commons.Method;

/**
 * Logs invocations of method handles. The JVM executes MethodHandle.invoke and invokeExact itself,
 * so there is no method body to instrument. Instead, {@link
 * de.bodden.tamiflex.playout.MethodHandleCallSites} inserts a call to Objects.requireNonNullElse
 * before each invocation in application classes, and this class makes that method log the handle.
 *
 * <p>The detour is needed as class loaders, e.g. of OSGi, may hide TamiFlex's classes from the
 * application, but never those of java.base. This method is static, takes two objects, has no side
 * effects and is rarely used.
 */
public class MethodHandleInvokeTransformation extends AbstractTransformation {

  public MethodHandleInvokeTransformation() {
    super(
        Objects.class,
        new Method(
            "requireNonNullElse", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
  }

  @Override
  protected MethodVisitor getMethodVisitor(MethodVisitor parent) {
    return new MethodVisitor(ASM9, parent) {

      @Override
      public void visitCode() {
        super.visitCode();
        super.visitVarInsn(ALOAD, 0); // Load method handle
        super.visitVarInsn(ALOAD, 1); // Load first argument of the invocation
        super.visitMethodInsn(
            INVOKESTATIC,
            "de/bodden/tamiflex/playout/rt/ReflLogger",
            "methodHandleInvoke",
            "(Ljava/lang/Object;Ljava/lang/Object;)V",
            false);
      }
    };
  }
}
