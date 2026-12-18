/*******************************************************************************
 * Copyright (c) 2010 Eric Bodden.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 * 
 * Contributors:
 *     Eric Bodden - initial API and implementation
 ******************************************************************************/
package de.bodden.tamiflex.playout.rt;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Finds the methods and constructors that a method handle calls. A handle is either direct, i.e. it stands for
 * one method, or it was derived from other handles, e.g. by bindTo, asType or guardWithTest. The JDK offers
 * no public way to look into derived handles, so this class reads its internal fields. The agent opens the package
 * java.lang.invoke for this purpose.
 */
class MethodHandleTargets {

	static class Target {
		final Class<?> declaringClass;
		final String name;
		final Class<?> returnType;
		final Class<?>[] paramTypes;
		final boolean isVirtual;
		/** Whether the invoked handle is this target, and not one derived from it. */
		final boolean isDirect;

		private Target(Object member, boolean isDirect) throws ReflectiveOperationException {
			declaringClass = (Class<?>) GET_DECLARING_CLASS.invoke(member);
			name = (String) GET_NAME.invoke(member);
			MethodType type = (MethodType) GET_METHOD_TYPE.invoke(member);
			returnType = type.returnType();
			paramTypes = type.parameterArray();
			isVirtual = !(Boolean) IS_STATIC.invoke(member) && !(Boolean) IS_CONSTRUCTOR.invoke(member);
			this.isDirect = isDirect;
		}
	}

	private static final Class<?> BOUND, DELEGATING;
	private static final Method INTERNAL_MEMBER_NAME, GET_TARGET, GET_DECLARING_CLASS, GET_NAME, GET_METHOD_TYPE,
			IS_STATIC, IS_CONSTRUCTOR, IS_INVOCABLE;

	static {
		try {
			BOUND = Class.forName("java.lang.invoke.BoundMethodHandle");
			DELEGATING = Class.forName("java.lang.invoke.DelegatingMethodHandle");
			INTERNAL_MEMBER_NAME = accessible(MethodHandle.class, "internalMemberName");
			GET_TARGET = accessible(DELEGATING, "getTarget");
			Class<?> member = Class.forName("java.lang.invoke.MemberName");
			GET_DECLARING_CLASS = accessible(member, "getDeclaringClass");
			GET_NAME = accessible(member, "getName");
			GET_METHOD_TYPE = accessible(member, "getMethodType");
			IS_STATIC = accessible(member, "isStatic");
			IS_CONSTRUCTOR = accessible(member, "isConstructor");
			IS_INVOCABLE = accessible(member, "isInvocable");
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private static Method accessible(Class<?> c, String name) throws ReflectiveOperationException {
		Method m = c.getDeclaredMethod(name);
		m.setAccessible(true);
		return m;
	}

	static List<Target> of(MethodHandle handle) throws ReflectiveOperationException {
		List<Target> targets = new ArrayList<Target>();
		collect(handle, true, targets, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()));
		return targets;
	}

	private static void collect(Object o, boolean isDirect, List<Target> targets, Set<Object> visited) throws ReflectiveOperationException {
		if (o instanceof CallSite) {
			o = ((CallSite) o).getTarget();
		}
		if (!(o instanceof MethodHandle) || !visited.add(o)) return;
		if (BOUND.isInstance(o)) {
			// Holds the handles it was derived from in fields, next to bound arguments
			for (Class<?> c = o.getClass(); c != MethodHandle.class; c = c.getSuperclass()) {
				for (Field f : c.getDeclaredFields()) {
					if (!f.getType().isPrimitive() && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
						f.setAccessible(true);
						collect(f.get(o), false, targets, visited);
					}
				}
			}
			return;
		}
		Object member = INTERNAL_MEMBER_NAME.invoke(o);
		if (member == null) {
			if (DELEGATING.isInstance(o)) collect(GET_TARGET.invoke(o), isDirect, targets, visited);
			return;
		}
		if (!(Boolean) IS_INVOCABLE.invoke(member)) return; // handle that reads or writes a field
		Target t = new Target(member, isDirect);
		// Helper methods of the JDK that derived handles consist of
		String c = t.declaringClass.getName();
		if (!c.startsWith("java.lang.invoke.") && !c.startsWith("sun.invoke.")) targets.add(t);
	}
}
