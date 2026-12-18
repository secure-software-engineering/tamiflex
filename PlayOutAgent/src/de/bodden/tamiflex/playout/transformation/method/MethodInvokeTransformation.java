/*******************************************************************************
 * Copyright (c) 2010 Eric Bodden.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 *
 * Contributors:
 *     Eric Bodden - initial implementation
 ******************************************************************************/
package de.bodden.tamiflex.playout.transformation.method;

import static de.bodden.tamiflex.playout.rt.Kind.MethodInvoke;
import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.GETSTATIC;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;

import de.bodden.tamiflex.playout.rt.Kind;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.Method;

public class MethodInvokeTransformation extends AbstractMethodTransformation {

  public MethodInvokeTransformation() {
    super(new Method("invoke", "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;"));
  }

  // Have to override as this method has been defined as abstract in AbstractMethodTransformation
  @Override
  protected Kind methodKind() {
    return MethodInvoke;
  }

  @Override
  protected MethodVisitor getMethodVisitor(MethodVisitor parent) {
    return new MethodVisitor(ASM9, parent) {

      // Log right before the JDK passes the call on to the target method, hence after its access
      // checks. Logging when invoke() returns would miss each target that does not return normally,
      // e.g. the main method of a server, or a target that calls System.exit or throws an
      // exception.
      @Override
      public void visitMethodInsn(
          int opcode, String owner, String name, String descriptor, boolean isInterface) {
        if (name.equals("invoke") && owner.endsWith("/reflect/MethodAccessor")) {
          super.visitVarInsn(ALOAD, 1); // Load designated receiver
          super.visitVarInsn(ALOAD, 0); // Load Method instance
          super.visitFieldInsn(
              GETSTATIC,
              "de/bodden/tamiflex/playout/rt/Kind",
              methodKind().name(),
              Type.getDescriptor(Kind.class));
          super.visitMethodInsn(
              INVOKESTATIC,
              "de/bodden/tamiflex/playout/rt/ReflLogger",
              "methodMethodInvoke",
              "(Ljava/lang/Object;Ljava/lang/reflect/Method;Lde/bodden/tamiflex/playout/rt/Kind;)V",
              false);
        }
        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
      }
    };
  }
}
