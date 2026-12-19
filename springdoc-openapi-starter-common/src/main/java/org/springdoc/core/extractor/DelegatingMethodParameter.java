/*
 * Copyright 2019-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springdoc.core.extractor;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.ParameterObject;
import org.springdoc.core.converters.AdditionalModelsConverter;
import org.springdoc.core.customizers.DelegatingMethodParameterCustomizer;
import org.springdoc.core.service.AbstractRequestService;
import org.springdoc.core.utils.SchemaUtils;

import org.springframework.core.MethodParameter;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;

/**
 * The type Delegating method parameter.
 *
 * @author zarebski.m
 */
public class DelegatingMethodParameter extends MethodParameter {

	/**
	 * The constant LOGGER.
	 */
	private static final Logger LOGGER = LoggerFactory.getLogger(DelegatingMethodParameter.class);

	/**
	 * The Delegate.
	 */
	private final MethodParameter delegate;

	/**
	 * The Additional parameter annotations.
	 */
	private final Annotation[] additionalParameterAnnotations;

	/**
	 * The Parameter name.
	 */
	private final String parameterName;

	/**
	 * The Is parameter object.
	 */
	private final boolean isParameterObject;

	/**
	 * If Is parameter object. then The Field should be not null
	 */
	private final Field field;

	/**
	 * The Method annotations.
	 */
	private final Annotation[] methodAnnotations;

	/**
	 * The Is not required.
	 */
	private boolean isNotRequired;

	/**
	 * The type bound to the type variable the field is declared with, when the parameter object that holds the
	 * field is declared with a parameterized type. {@code null} otherwise.
	 */
	@Nullable
	private final Type resolvedType;

	/**
	 * Instantiates a new Delegating method parameter.
	 *
	 * @param delegate                       the delegate
	 * @param parameterName                  the parameter name
	 * @param additionalParameterAnnotations the additional parameter annotations
	 * @param methodAnnotations              the method annotations
	 * @param isParameterObject              the is parameter object
	 * @param field                          the field
	 * @param isNotRequired                  the is required
	 */
	DelegatingMethodParameter(MethodParameter delegate, String parameterName, Annotation[] additionalParameterAnnotations, Annotation[] methodAnnotations, boolean isParameterObject, Field field, boolean isNotRequired) {
		this(delegate, parameterName, additionalParameterAnnotations, methodAnnotations, isParameterObject, field, isNotRequired, null);
	}

	/**
	 * Instantiates a new Delegating method parameter.
	 *
	 * @param delegate                       the delegate
	 * @param parameterName                  the parameter name
	 * @param additionalParameterAnnotations the additional parameter annotations
	 * @param methodAnnotations              the method annotations
	 * @param isParameterObject              the is parameter object
	 * @param field                          the field
	 * @param isNotRequired                  the is required
	 * @param resolvedType                   the type bound to the type variable the field is declared with, or {@code null}
	 */
	DelegatingMethodParameter(MethodParameter delegate, String parameterName, Annotation[] additionalParameterAnnotations, Annotation[] methodAnnotations, boolean isParameterObject, Field field, boolean isNotRequired, @Nullable Type resolvedType) {
		super(delegate);
		this.delegate = delegate;
		this.field = field;
		this.additionalParameterAnnotations = additionalParameterAnnotations;
		this.parameterName = parameterName;
		this.isParameterObject = isParameterObject;
		this.isNotRequired = isNotRequired;
		this.methodAnnotations = methodAnnotations;
		this.resolvedType = resolvedType;
	}

	/**
	 * Customize method parameter [ ].
	 *
	 * @param pNames                                       the p names
	 * @param parameters                                   the parameters
	 * @param optionalDelegatingMethodParameterCustomizers the optional list delegating method parameter customizer
	 * @param methodParameterPojoExtractor                 the method parameter pojo extractor
	 * @param defaultFlatParamObject                       the default flat param object
	 * @return the method parameter [ ]
	 */
	public static MethodParameter[] customize(String[] pNames, MethodParameter[] parameters,
			Optional<List<DelegatingMethodParameterCustomizer>> optionalDelegatingMethodParameterCustomizers, MethodParameterPojoExtractor methodParameterPojoExtractor, boolean defaultFlatParamObject) {
		List<MethodParameter> explodedParameters = new ArrayList<>();
		for (int i = 0; i < parameters.length; ++i) {
			MethodParameter p = parameters[i];
			Class<?> paramClass = AdditionalModelsConverter.getParameterObjectReplacement(p.getParameterType());

			boolean hasFlatAnnotation = p.hasParameterAnnotation(ParameterObject.class) || AnnotatedElementUtils.isAnnotated(paramClass, ParameterObject.class);
			boolean hasNotFlatAnnotation = Arrays.stream(p.getParameterAnnotations())
					.anyMatch(annotation -> Arrays.asList(RequestBody.class, RequestPart.class).contains(annotation.annotationType()));
			if (!MethodParameterPojoExtractor.isSimpleType(paramClass)
					&& (hasFlatAnnotation || (defaultFlatParamObject && !hasNotFlatAnnotation && !AbstractRequestService.isRequestTypeToIgnore(paramClass)))) {
				List<MethodParameter> flatParams = new CopyOnWriteArrayList<>();
				methodParameterPojoExtractor.extractFrom(parameterType(p, paramClass)).forEach(flatParams::add);
				optionalDelegatingMethodParameterCustomizers.orElseGet(ArrayList::new).forEach(cz -> cz.customizeList(p, flatParams));
				explodedParameters.addAll(flatParams);
			}
			else {
				String name = pNames != null ? pNames[i] : p.getParameterName();
				explodedParameters.add(new DelegatingMethodParameter(p, name, getTypeUseAnnotations(p), null, false, null, false));
			}
		}
		return explodedParameters.toArray(new MethodParameter[0]);
	}

	/**
	 * The type to flatten: the parameterized type of the parameter when the class to flatten is the class of that
	 * type, so that the fields declared as a type variable can be resolved, and the class to flatten otherwise.
	 *
	 * @param parameter  the parameter
	 * @param paramClass the class to flatten
	 * @return the type to flatten
	 */
	private static Type parameterType(MethodParameter parameter, Class<?> paramClass) {
		Type genericType = parameter.getGenericParameterType();
		if (genericType instanceof ParameterizedType parameterizedType && paramClass.equals(parameterizedType.getRawType()))
			return genericType;
		return paramClass;
	}

	/**
	 * Return a variant of this {@code MethodParameter} which refers to the
	 * given containing class.
	 *
	 * @param methodParameter the method parameter
	 * @param containingClass a specific containing class (potentially a subclass of the declaring class, e.g. substituting a type variable) A copy of spring withContainingClass, to keep compatibility with older spring versions
	 * @return the method parameter
	 * @see #getParameterType() #getParameterType()#getParameterType()#getParameterType()#getParameterType()
	 */
	public static MethodParameter changeContainingClass(MethodParameter methodParameter, @Nullable Class<?> containingClass) {
		MethodParameter result = methodParameter.clone();
		try {
			Field containingClassField = FieldUtils.getDeclaredField(result.getClass(), "containingClass", true);
			containingClassField.set(result, containingClass);
			Field parameterTypeField = FieldUtils.getDeclaredField(result.getClass(), "parameterType", true);
			parameterTypeField.set(result, null);
		}
		catch (IllegalAccessException e) {
			LOGGER.warn(e.getMessage());
		}
		return result;
	}

	@Override
	@NonNull
	public Annotation[] getParameterAnnotations() {
		Annotation[] allMethodAnnotations = ArrayUtils.addAll(delegate.getParameterAnnotations(), this.methodAnnotations);
		return ArrayUtils.addAll(allMethodAnnotations, additionalParameterAnnotations);
	}

	@Override
	public String getParameterName() {
		return parameterName;
	}

	@Override
	@Nullable
	public Method getMethod() {
		return delegate.getMethod();
	}

	@Override
	@Nullable
	public Constructor<?> getConstructor() {
		return delegate.getConstructor();
	}

	@Override
	public Class<?> getDeclaringClass() {
		return delegate.getDeclaringClass();
	}

	@Override
	public Member getMember() {
		return delegate.getMember();
	}

	@Override
	public AnnotatedElement getAnnotatedElement() {
		return delegate.getAnnotatedElement();
	}

	@Override
	public Executable getExecutable() {
		return delegate.getExecutable();
	}

	@Override
	public MethodParameter withContainingClass(Class<?> containingClass) {
		return delegate.withContainingClass(containingClass);
	}

	@Override
	public Class<?> getContainingClass() {
		return delegate.getContainingClass();
	}

	@Override
	public Class<?> getParameterType() {
		return resolvedType != null ? ResolvableType.forType(resolvedType).resolve() : delegate.getParameterType();
	}

	@Override
	public Type getGenericParameterType() {
		return resolvedType != null ? resolvedType : delegate.getGenericParameterType();
	}

	/**
	 * The type of the field, when it is declared as a type variable of a parameter object declared with a
	 * parameterized type and is resolved against it.
	 *
	 * @return the resolved type of the field, or {@code null}
	 */
	@Nullable
	public Type getResolvedType() {
		return resolvedType;
	}

	@Override
	public Class<?> getNestedParameterType() {
		return delegate.getNestedParameterType();
	}

	@Override
	public Type getNestedGenericParameterType() {
		return delegate.getNestedGenericParameterType();
	}

	@Override
	public void initParameterNameDiscovery(ParameterNameDiscoverer parameterNameDiscoverer) {
		delegate.initParameterNameDiscovery(parameterNameDiscoverer);
	}

	/**
	 * Is not required boolean.
	 *
	 * @return the boolean
	 */
	public boolean isNotRequired() {
		return isNotRequired;
	}

	/**
	 * Sets not required.
	 *
	 * @param notRequired the not required
	 */
	public void setNotRequired(boolean notRequired) {
		isNotRequired = notRequired;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		DelegatingMethodParameter that = (DelegatingMethodParameter) o;
		return Objects.equals(delegate, that.delegate) &&
				Arrays.equals(additionalParameterAnnotations, that.additionalParameterAnnotations) &&
				Objects.equals(parameterName, that.parameterName);
	}

	@Override
	public int hashCode() {
		int result = Objects.hash(super.hashCode(), delegate, parameterName);
		result = 31 * result + Arrays.hashCode(additionalParameterAnnotations);
		return result;
	}

	/**
	 * Is parameter object boolean.
	 *
	 * @return the boolean
	 */
	public boolean isParameterObject() {
		return isParameterObject;
	}

	/**
	 * Gets field. If it is a parameter object, then The {@code Field} should be not null.
	 * see {@link DelegatingMethodParameter#isParameterObject()}
	 *
	 * @return the field
	 */
	@Nullable
	public Field getField() {
		return field;
	}

	/**
	 * Collects the type-use annotations declared on a parameter's type so that customizers can natively
	 * read annotation data placed on the type. Annotations declared directly on the parameter type
	 * (for example {@code @MyAnnotation Foo}) are always collected. Annotations declared on the wrapped
	 * type of an {@link Optional} (for example {@code Optional<@MyAnnotation Foo>}) are also collected,
	 * since an {@code Optional} is unwrapped to its element type, except the ones marking a value as
	 * required: they constrain the wrapped value when present, not the parameter. Annotations on the
	 * element type of other container types (such as {@link java.util.List}) are intentionally not
	 * collected, as they apply to the items' schema rather than to the parameter itself.
	 *
	 * @param methodParameter the method parameter
	 * @return the type-use annotations, or {@code null} if none were found
	 */
	@Nullable
	private static Annotation[] getTypeUseAnnotations(MethodParameter methodParameter) {
		int index = methodParameter.getParameterIndex();
		if (index < 0)
			return null;
		Parameter[] parameters = methodParameter.getExecutable().getParameters();
		if (index >= parameters.length)
			return null;
		AnnotatedType annotatedType = parameters[index].getAnnotatedType();
		List<Annotation> declaredAnnotations = Arrays.asList(methodParameter.getParameterAnnotations());
		List<Annotation> annotations = new ArrayList<>();
		for (Annotation annotation : annotatedType.getAnnotations())
			if (!declaredAnnotations.contains(annotation))
				annotations.add(annotation);
		if (Optional.class.isAssignableFrom(methodParameter.getParameterType())
				&& annotatedType instanceof AnnotatedParameterizedType annotatedParameterizedType) {
			for (AnnotatedType typeArgument : annotatedParameterizedType.getAnnotatedActualTypeArguments())
				for (Annotation annotation : typeArgument.getAnnotations())
					if (!SchemaUtils.ANNOTATIONS_FOR_REQUIRED.contains(annotation.annotationType().getSimpleName()))
						annotations.add(annotation);
		}
		return annotations.isEmpty() ? null : annotations.toArray(new Annotation[0]);
	}
}
