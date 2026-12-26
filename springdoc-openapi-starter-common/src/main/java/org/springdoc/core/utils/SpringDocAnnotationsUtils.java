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

package org.springdoc.core.utils;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonView;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.converter.ModelConverterContextImpl;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.core.util.AnnotationsUtils;
import io.swagger.v3.core.util.PrimitiveType;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.SchemaProperty;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.providers.JavadocProvider;

import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.RequestAttribute;

import static org.springdoc.core.utils.SpringDocUtils.handleSchemaTypes;

/**
 * The type Spring doc annotations utils.
 *
 * @author bnasslahsen
 */
@SuppressWarnings({ "rawtypes" })
public class SpringDocAnnotationsUtils extends AnnotationsUtils {

	/**
	 * The constant LOGGER.
	 */
	private static final Logger LOGGER = LoggerFactory.getLogger(SpringDocAnnotationsUtils.class);

	/**
	 * The constant ANNOTATIONS_TO_IGNORE.
	 */
	private static final List<Class> ANNOTATIONS_TO_IGNORE = Collections.synchronizedList(new ArrayList<>());

	/**
	 * The reusable context
	 */
	private static final ThreadLocal<Map<Boolean, ModelConverterContext>> MODEL_CONVERTER_CONTEXT_MAP = ThreadLocal.withInitial(HashMap::new);

	static {
		ANNOTATIONS_TO_IGNORE.add(Hidden.class);
		ANNOTATIONS_TO_IGNORE.add(JsonIgnore.class);
		ANNOTATIONS_TO_IGNORE.add(RequestAttribute.class);
	}

	/**
	 * Resolve schema from type schema.
	 *
	 * @param schemaImplementation the schema implementation
	 * @param components           the components
	 * @param jsonView             the json view
	 * @param annotations          the annotations
	 * @param specVersion          the spec version
	 * @return the schema
	 */
	public static Schema resolveSchemaFromType(Class<?> schemaImplementation, Components components,
			JsonView jsonView, Annotation[] annotations, SpecVersion specVersion) {
		Schema schemaObject = extractSchema(components, schemaImplementation, jsonView, annotations, specVersion);
		if (schemaObject != null && StringUtils.isBlank(schemaObject.get$ref())
				&& StringUtils.isBlank(schemaObject.getType()) && !(schemaObject instanceof ComposedSchema)) {
			// default to string
			schemaObject.setType("string");
		}
		return schemaObject;
	}

	/**
	 * Extract schema schema.
	 *
	 * @param components  the components
	 * @param returnType  the return type
	 * @param jsonView    the json view
	 * @param annotations the annotations
	 * @param specVersion the spec version
	 * @return the schema
	 */
	public static Schema extractSchema(Components components, Type returnType, JsonView jsonView, Annotation[] annotations, SpecVersion specVersion) {
		if (returnType == null) return null;
		Schema schemaN = null;
		boolean openapi31 = SpecVersion.V31 == specVersion;
		if (jsonView != null)
			annotations = ArrayUtils.addAll(annotations, jsonView);

		AnnotatedType annotatedType = new AnnotatedType(returnType)
				.resolveAsRef(true)
				.jsonViewAnnotation(jsonView)
				.ctxAnnotations(annotations);
		ResolvedSchema resolvedSchema = resolveAsResolvedSchema(openapi31, annotatedType);
		
		if (resolvedSchema != null) {
			Map<String, Schema> schemaMap = resolvedSchema.referencedSchemas;
			if (!CollectionUtils.isEmpty(schemaMap) && components != null) {
				Map<String, Schema> componentSchemas = components.getSchemas();
				if (componentSchemas == null) {
					componentSchemas = new LinkedHashMap<>();
					componentSchemas.putAll(schemaMap);
				}
				else
					for (Entry<String, Schema> entry : schemaMap.entrySet()) {
						// If we've seen this schema before but find later it should be polymorphic,
						// replace the existing schema with this richer version.
						Schema existingSchema = componentSchemas.get(entry.getKey());
						if (!componentSchemas.containsKey(entry.getKey()) ||
								(!entry.getValue().getClass().equals(existingSchema.getClass()) && entry.getValue().getAllOf() != null)) {
							componentSchemas.put(entry.getKey(), entry.getValue());
						}
						else if (componentSchemas.containsKey(entry.getKey()) && schemaMap.containsKey(entry.getKey())) {
							// Check to merge polymorphic types
							Set<Schema> existingAllOf = new LinkedHashSet<>();
							if (existingSchema.getAllOf() != null)
								existingAllOf.addAll(existingSchema.getAllOf());
							if (schemaMap.get(entry.getKey()).getAllOf() != null) {
								existingAllOf.addAll(schemaMap.get(entry.getKey()).getAllOf());
								existingSchema.setAllOf(new ArrayList<>(existingAllOf));
							}
						}
					}
				components.setSchemas(componentSchemas);
			}
			if (resolvedSchema.schema != null) {
				schemaN = new Schema(specVersion);
				if (StringUtils.isNotBlank(resolvedSchema.schema.getName()))
					schemaN.set$ref(COMPONENTS_REF + resolvedSchema.schema.getName());
				else
					schemaN = resolvedSchema.schema;
			}
		}
		if (openapi31)
			handleSchemaTypes(schemaN);

		return schemaN;
	}

	/**
	 * Gets content.
	 *
	 * @param annotationContents the annotation contents
	 * @param classTypes         the class types
	 * @param methodTypes        the method types
	 * @param schema             the schema
	 * @param components         the components
	 * @param jsonViewAnnotation the json view annotation
	 * @param openapi31          the openapi 31
	 * @return the content
	 */
	public static Optional<Content> getContent(io.swagger.v3.oas.annotations.media.Content[] annotationContents,
			String[] classTypes, String[] methodTypes, Schema schema, Components components,
			JsonView jsonViewAnnotation, boolean openapi31) {
		return getContent(annotationContents, classTypes, methodTypes, schema, components, jsonViewAnnotation, openapi31, null, null);
	}

	/**
	 * Gets content, resolving the properties of the extensions of each content as configured
	 * by {@code springdoc.api-docs.resolve-extensions-properties}.
	 *
	 * @param annotationContents    the annotation contents
	 * @param classTypes            the class types
	 * @param methodTypes           the method types
	 * @param schema                the schema
	 * @param components            the components
	 * @param jsonViewAnnotation    the json view annotation
	 * @param openapi31             the openapi 31
	 * @param propertyResolverUtils the property resolver utils, or null to keep the extensions unresolved
	 * @param locale                the locale
	 * @return the content
	 */
	public static Optional<Content> getContent(io.swagger.v3.oas.annotations.media.Content[] annotationContents,
			String[] classTypes, String[] methodTypes, Schema schema, Components components,
			JsonView jsonViewAnnotation, boolean openapi31, PropertyResolverUtils propertyResolverUtils, Locale locale) {
		if (ArrayUtils.isEmpty(annotationContents)) {
			return Optional.empty();
		}
		// Encapsulating Content model
		Content content = new Content();

		for (io.swagger.v3.oas.annotations.media.Content annotationContent : annotationContents) {
			MediaType mediaType = getMediaType(schema, components, jsonViewAnnotation, annotationContent, openapi31);
			ExampleObject[] examples = annotationContent.examples();
			setExamples(mediaType, examples);
			addExtension(annotationContent, mediaType, openapi31, propertyResolverUtils, locale);
			Encoding[] encodings = annotationContent.encoding();
			addEncodingToMediaType(jsonViewAnnotation, mediaType, encodings, openapi31);
			if (StringUtils.isNotBlank(annotationContent.mediaType())) {
				content.addMediaType(annotationContent.mediaType(), mediaType);
			}
			else {
				if (mediaType.getSchema() != null || mediaType.getEncoding() != null || mediaType.getExample() != null || mediaType.getExamples() != null || mediaType.getExtensions() != null)
					applyTypes(classTypes, methodTypes, content, mediaType);
			}
		}

		if (content.isEmpty() && annotationContents.length != 1) {
			return Optional.empty();
		}
		handleSchemaTypes(content);
		return Optional.of(content);
	}

	/**
	 * Merge schema.
	 *
	 * @param existingContent the existing content
	 * @param schemaN         the schema n
	 * @param mediaTypeStr    the media type str
	 */
	public static void mergeSchema(Content existingContent, Schema<?> schemaN, String mediaTypeStr) {
		if (existingContent.containsKey(mediaTypeStr)) {
			MediaType mediaType = existingContent.get(mediaTypeStr);
			if (!schemaN.equals(mediaType.getSchema())) {
				// Merge the two schemas for the same mediaType
				Schema firstSchema = mediaType.getSchema();
				Schema<?> schemaObject = null;
				if (firstSchema == null) {
					schemaObject = schemaN;
				}
				else if (firstSchema instanceof ComposedSchema) {
					schemaObject = firstSchema;
					List<Schema> listOneOf = schemaObject.getOneOf();
					if (!CollectionUtils.isEmpty(listOneOf) && !listOneOf.contains(schemaN))
						schemaObject.addOneOfItem(schemaN);
				}
				else {
					schemaObject = new ComposedSchema();
					schemaObject.addOneOfItem(schemaN);
					schemaObject.addOneOfItem(firstSchema);
				}
				mediaType.setSchema(schemaObject);
				existingContent.addMediaType(mediaTypeStr, mediaType);
			}
		}
		else
			// Add the new schema for a different mediaType
			existingContent.addMediaType(mediaTypeStr, new MediaType().schema(schemaN));
	}

	/**
	 * Is annotation to ignore boolean.
	 *
	 * @param parameter the parameter
	 * @return the boolean
	 */
	@SuppressWarnings("unchecked")
	public static boolean isAnnotationToIgnore(MethodParameter parameter) {
		List<Class> snapshot;
		synchronized (ANNOTATIONS_TO_IGNORE) {
			snapshot = new ArrayList<>(ANNOTATIONS_TO_IGNORE);
		}
		boolean annotationFirstCheck = snapshot.stream().anyMatch(annotation ->
				(parameter.getParameterIndex() != -1 && AnnotationUtils.findAnnotation(parameter.getMethod().getParameters()[parameter.getParameterIndex()], annotation) != null)
						|| AnnotationUtils.findAnnotation(parameter.getParameterType(), annotation) != null);

		if (annotationFirstCheck)
			return true;

		return Arrays.stream(parameter.getParameterAnnotations()).anyMatch(annotation ->
				snapshot.contains(annotation.annotationType())
						|| snapshot.stream().anyMatch(annotationToIgnore -> annotation.annotationType().getDeclaredAnnotation(annotationToIgnore) != null));
	}

	/**
	 * Is annotation to ignore boolean.
	 *
	 * @param type the type
	 * @return the boolean
	 */
	public static boolean isAnnotationToIgnore(Type type) {
		List<Class> snapshot;
		synchronized (ANNOTATIONS_TO_IGNORE) {
			snapshot = new ArrayList<>(ANNOTATIONS_TO_IGNORE);
		}
		return snapshot.stream().anyMatch(
				annotation -> (type instanceof Class
						&& AnnotationUtils.findAnnotation((Class<?>) type, annotation) != null));
	}

	/**
	 * Add annotations to ignore.
	 *
	 * @param classes the classes
	 */
	public static void addAnnotationsToIgnore(Class<?>... classes) {
		ANNOTATIONS_TO_IGNORE.addAll(List.of(classes));
	}

	/**
	 * Remove annotations to ignore.
	 *
	 * @param classes the classes
	 */
	public static void removeAnnotationsToIgnore(Class<?>... classes) {
		ANNOTATIONS_TO_IGNORE.removeAll(List.of(classes));
	}

	/**
	 * Add encoding to media type.
	 *
	 * @param jsonViewAnnotation the json view annotation
	 * @param mediaType          the media type
	 * @param encodings          the encodings
	 * @param openapi31          the openapi 31
	 */
	private static void addEncodingToMediaType(JsonView jsonViewAnnotation, MediaType mediaType,
			Encoding[] encodings, boolean openapi31) {
		for (Encoding encoding : encodings) {
			addEncodingToMediaType(mediaType, encoding, jsonViewAnnotation, openapi31);
		}
	}

	/**
	 * Add extension.
	 *
	 * @param annotationContent     the annotation content
	 * @param mediaType             the media type
	 * @param openapi31             the openapi 31
	 * @param propertyResolverUtils the property resolver utils, or null to keep the extensions unresolved
	 * @param locale                the locale
	 */
	private static void addExtension(io.swagger.v3.oas.annotations.media.Content annotationContent,
			MediaType mediaType, boolean openapi31, PropertyResolverUtils propertyResolverUtils, Locale locale) {
		if (propertyResolverUtils != null)
			propertyResolverUtils.resolveExtensions(locale, annotationContent.extensions()).forEach(mediaType::addExtension);
		else if (annotationContent.extensions().length > 0) {
			Map<String, Object> extensions = AnnotationsUtils.getExtensions(openapi31, annotationContent.extensions());
			extensions.forEach(mediaType::addExtension);
		}
	}

	/**
	 * Sets examples.
	 *
	 * @param mediaType the media type
	 * @param examples  the examples
	 */
	private static void setExamples(MediaType mediaType, ExampleObject[] examples) {
		if (examples.length == 1 && StringUtils.isBlank(examples[0].name())) {
			getExample(examples[0], true).ifPresent(exampleObject -> mediaType.example(exampleObject.getValue()));
		}
		else {
			for (ExampleObject example : examples) {
				getExample(example).ifPresent(exampleObject -> {
							if (exampleObject.get$ref() != null)
								//Ignore description
								exampleObject.setDescription(null);
							mediaType.addExamples(example.name(), exampleObject);
						}
				);
			}
		}
	}

	/**
	 * Gets media type.
	 *
	 * @param schema             the schema
	 * @param components         the components
	 * @param jsonViewAnnotation the json view annotation
	 * @param annotationContent  the annotation content
	 * @param openapi31          the openapi 31
	 * @return the media type
	 */
	private static MediaType getMediaType(Schema schema, Components components, JsonView jsonViewAnnotation,
			io.swagger.v3.oas.annotations.media.Content annotationContent, boolean openapi31) {
		MediaType mediaType = new MediaType();
		if (annotationContent.schema().hidden()) {
			return mediaType;
		}
		if (components == null) {
			mediaType.setSchema(schema);
			return mediaType;
		}
		try {
			getSchema(annotationContent, components, jsonViewAnnotation, openapi31).ifPresent(mediaType::setSchema);
			if (annotationContent.schemaProperties().length > 0) {
				if (mediaType.getSchema() == null) {
					mediaType.schema(new ObjectSchema());
				}
				Schema oSchema = mediaType.getSchema();
				for (SchemaProperty sp : annotationContent.schemaProperties()) {
					Class<?> schemaImplementation = sp.schema().implementation();
					boolean isArray = false;
					if (schemaImplementation == Void.class) {
						schemaImplementation = sp.array().schema().implementation();
						if (schemaImplementation != Void.class) {
							isArray = true;
						}
					}
					getSchema(sp.schema(), sp.array(), isArray, schemaImplementation, components, jsonViewAnnotation, openapi31)
							.ifPresent(s -> {
								if ("array".equals(oSchema.getType())) {
									oSchema.getItems().addProperty(sp.name(), s);
								}
								else {
									oSchema.addProperty(sp.name(), s);
								}
							});
				}
			}
			if (
					hasSchemaAnnotation(annotationContent.additionalPropertiesSchema()) &&
							mediaType.getSchema() != null &&
							!Boolean.TRUE.equals(mediaType.getSchema().getAdditionalProperties()) &&
							!Boolean.FALSE.equals(mediaType.getSchema().getAdditionalProperties())) {
				getSchemaFromAnnotation(annotationContent.additionalPropertiesSchema(), components, jsonViewAnnotation, openapi31)
						.ifPresent(s -> {
									if ("array".equals(mediaType.getSchema().getType())) {
										mediaType.getSchema().getItems().additionalProperties(s);
									}
									else {
										mediaType.getSchema().additionalProperties(s);
									}
								}
						);
			}
		}
		catch (Exception e) {
			if (isArray(annotationContent))
				mediaType.setSchema(new ArraySchema().items(new StringSchema()));
			else
				mediaType.setSchema(new StringSchema());
		}
		return mediaType;
	}

	/**
	 * Is array boolean.
	 *
	 * @param annotationContent the annotation content
	 * @return the boolean
	 */
	private static boolean isArray(io.swagger.v3.oas.annotations.media.Content annotationContent) {
		Class<?> schemaImplementation = annotationContent.schema().implementation();
		boolean isArray = false;
		if (schemaImplementation == Void.class) {
			schemaImplementation = annotationContent.array().schema().implementation();
			if (schemaImplementation != Void.class) {
				isArray = true;
			}
		}
		return isArray;
	}

	/**
	 * Attempt to cast the default value so that it matches the {@link Schema} type.
	 * If the value cannot be cast then the provided default value is returned as-is.
	 *
	 * @param schema       the schema that will have the default value
	 * @param defaultValue the default value
	 * @return the cast default value
	 */
	public static Object castDefaultValue(Schema schema, Object defaultValue) {
		if (schema != null && defaultValue != null) {
			PrimitiveType primitiveType = PrimitiveType.fromTypeAndFormat(schema.getType(), schema.getFormat());
			if (primitiveType != null) {
				Schema<?> primitiveSchema = primitiveType.createProperty();
				if (primitiveType.equals(PrimitiveType.DATE) && defaultValue instanceof LocalDate localDate) {
					defaultValue = localDate.toString();
				}
				primitiveSchema.setDefault(defaultValue);
				if (primitiveSchema.getDefault() != null) {
					defaultValue = primitiveSchema.getDefault();
				}
			}
		}
		return defaultValue;
	}

	/**
	 * Resolve default value object.
	 *
	 * @param defaultValueStr the default value str
	 * @param objectMapper    the object mapper
	 * @return the object
	 */
	public static Object resolveDefaultValue(String defaultValueStr, ObjectMapper objectMapper) {
		Object defaultValue = null;
		if (StringUtils.isNotEmpty(defaultValueStr)) {
			try {
				defaultValue = objectMapper.readTree(defaultValueStr);
			}
			catch (JacksonException e) {
				defaultValue = defaultValueStr;
			}
		}
		return defaultValue;
	}

	/**
	 * Gets headers.
	 *
	 * @param annotationHeaders  the annotation headers
	 * @param components         the components
	 * @param jsonViewAnnotation the json view annotation
	 * @param openapi31          the openapi 31
	 * @return the headers
	 */
	public static Optional<Map<String, Header>> getHeaders(io.swagger.v3.oas.annotations.headers.Header[] annotationHeaders, Components components, JsonView jsonViewAnnotation, boolean openapi31) {
		Optional<Map<String, Header>> headerMap = AnnotationsUtils.getHeaders(annotationHeaders, components, jsonViewAnnotation, openapi31);
		if (openapi31) {
			headerMap.ifPresent(map -> {
				for (Entry<String, Header> entry : map.entrySet()) {
					Header header = entry.getValue();
					Schema schema = header.getSchema();
					handleSchemaTypes(schema);
				}
			});
		}
		return headerMap;
	}

	/**
	 * Clear cache.
	 *
	 * @param javadocProvider the javadoc provider
	 */
	public static void clearCache(JavadocProvider javadocProvider) {
		if (javadocProvider != null) {
			javadocProvider.clearCache();
		}
		MODEL_CONVERTER_CONTEXT_MAP.remove();
	}

	/**
	 * Resolve as resolved schema resolved schema.
	 *
	 * @param openapi31 the openapi 31
	 * @param type      the type
	 * @return the resolved schema
	 */
	private static ResolvedSchema resolveAsResolvedSchema(boolean openapi31, AnnotatedType type) {
		try {
			ModelConverterContext modelConverterContext = getModelConverterContext(openapi31);
			ResolvedSchema resolvedSchema = new ResolvedSchema();
			resolvedSchema.schema = modelConverterContext.resolve(type);
			resolvedSchema.referencedSchemas = modelConverterContext.getDefinedModels();
			return resolvedSchema;
		}
		catch (Exception e) {
			LOGGER.warn(Constants.GRACEFUL_EXCEPTION_OCCURRED, e);
			return null;
		}
	}

	/**
	 * Gets model converter context.
	 *
	 * @param openapi31 the openapi 31
	 * @return the model converter context
	 */
	private static ModelConverterContext getModelConverterContext(boolean openapi31) {
		Map<Boolean, ModelConverterContext> perThread = MODEL_CONVERTER_CONTEXT_MAP.get();
		return perThread.computeIfAbsent(openapi31, key ->
				new ModelConverterContextImpl(ModelConverters.getInstance(openapi31).getConverters()));
	}

}
