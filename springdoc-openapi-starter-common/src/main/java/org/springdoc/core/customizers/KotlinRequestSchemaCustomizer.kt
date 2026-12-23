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

package org.springdoc.core.customizers

import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.util.ModelCopy
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.headers.Header
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.Parameter
import org.springdoc.core.providers.ObjectMapperProvider
import org.springframework.core.Ordered
import tools.jackson.databind.JavaType
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KAnnotatedElement
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.javaField
import kotlin.reflect.jvm.javaGetter

/**
 * Documents the request side of the Kotlin classes whose primary constructor properties have a
 * default value.
 *
 * `jackson-module-kotlin` reports a non-null property with a default value as required. This is
 * right for a response, where the default is applied when the object is built and the property is
 * always written, but not for a request, where a client can leave the property out and the default
 * is applied. As one schema has a single `required` list, the schemas are split by direction:
 *
 *  * a schema used only in requests drops these properties from its `required` list;
 *  * a schema used only in responses keeps them;
 *  * a schema used in both directions keeps them, and a copy named with the [REQUEST_SUFFIX]
 *    suffix, without them, is used on the request side. A schema that references such a schema,
 *    directly or through other schemas, also gets a request copy, so that the request side
 *    references the request copies.
 *
 * The request side is what the application reads: request bodies and parameters, and the
 * responses of callbacks and webhooks. The response side is what the application writes:
 * responses, and the requests of callbacks and webhooks. A property annotated with
 * `@Schema(requiredMode = REQUIRED)` stays required in both directions.
 *
 * @author anastasiia-baboshina
 * @author bnasslahsen
 */
class KotlinRequestSchemaCustomizer(
	private val objectMapperProvider: ObjectMapperProvider
) : ModelConverter, GlobalOpenApiCustomizer, Ordered {

	override fun resolve(type: AnnotatedType, context: ModelConverterContext, chain: Iterator<ModelConverter>): Schema<*>? {
		if (!chain.hasNext())
			return null
		val resolvedSchema = chain.next().resolve(type, context, chain) ?: return null
		val schemaName = resolvedSchema.`$ref`?.let { schemaName(it) } ?: resolvedSchema.name ?: return resolvedSchema
		if (!context.definedModels.containsKey(schemaName))
			return resolvedSchema
		val javaType = try {
			objectMapperProvider.jsonMapper().constructType(type.type)
		} catch (_: Exception) {
			return resolvedSchema
		}
		val rawClass = javaType.rawClass
		if (rawClass == null || rawClass.annotations.none { it.annotationClass.java.name == KOTLIN_METADATA })
			return resolvedSchema
		val properties = findDefaultValueProperties(javaType)
		if (properties.isEmpty())
			defaultValueProperties.remove(schemaName)
		else
			defaultValueProperties[schemaName] = properties
		return resolvedSchema
	}

	override fun customise(openApi: OpenAPI) {
		val schemas = openApi.components?.schemas ?: return
		// The properties to make optional on the request side, by schema name
		val optionalOnRequest = HashMap<String, Set<String>>()
		for ((name, schema) in schemas) {
			val properties = defaultValueProperties[name] ?: continue
			val required = requiredLists(schema).flatten().toSet()
			val relaxed = properties.filterTo(LinkedHashSet()) { it in required }
			if (relaxed.isNotEmpty())
				optionalOnRequest[name] = relaxed
		}
		if (optionalOnRequest.isEmpty())
			return

		val requestRoots = ArrayList<Root>()
		val responseRoots = ArrayList<Root>()
		val components = openApi.components
		openApi.paths?.values?.forEach { collectRoots(it, components, requestRoots, responseRoots) }
		openApi.webhooks?.values?.forEach { collectRoots(it, components, responseRoots, requestRoots) }

		val references = HashMap<String, Set<String>>()
		val referencesOf = { name: String -> references.getOrPut(name) { schemas[name]?.let { referencedNames(it) } ?: emptySet() } }
		val requestNames = reachableNames(requestRoots, referencesOf)
		val responseNames = reachableNames(responseRoots, referencesOf)

		// The request side schemas that differ from their response side
		val changed = optionalOnRequest.keys.filterTo(HashSet()) { it in requestNames }
		var growing = changed.isNotEmpty()
		while (growing) {
			growing = false
			for (name in requestNames) {
				if (name !in changed && referencesOf(name).any { it in changed }) {
					changed.add(name)
					growing = true
				}
			}
		}
		if (changed.isEmpty())
			return

		val renamed = LinkedHashMap<String, String>()
		for (name in changed.sorted()) {
			if (name in responseNames)
				renamed[name] = uniqueName(name + REQUEST_SUFFIX, schemas, renamed.values)
		}
		for (name in changed.sorted()) {
			val original = schemas[name] ?: continue
			val requestSchema: Schema<*> = ModelCopy.deepCopy(original)
			optionalOnRequest[name]?.let { removeRequired(requestSchema, it) }
			replaceReferences(requestSchema, renamed)
			val requestName = renamed[name]
			if (requestName == null)
				schemas[name] = requestSchema
			else {
				if (requestSchema.name != null)
					requestSchema.name = requestName
				schemas[requestName] = requestSchema
			}
		}
		if (renamed.isEmpty())
			return
		for (root in requestRoots) {
			val schema = root.get() ?: continue
			if (referencedNames(schema).any { it in renamed }) {
				val requestSchema: Schema<*> = ModelCopy.deepCopy(schema)
				replaceReferences(requestSchema, renamed)
				root.set(requestSchema)
			}
		}
	}

	override fun getOrder(): Int = Ordered.HIGHEST_PRECEDENCE

	/**
	 * Finds the JSON names of the properties that have a default value in the primary
	 * constructor and are not explicitly marked as required.
	 *
	 * @param javaType the java type of the model
	 * @return the names of the properties, possibly empty
	 */
	private fun findDefaultValueProperties(javaType: JavaType): Set<String> {
		val kotlinNames = try {
			val kotlinClass = javaType.rawClass.kotlin
			val constructor = kotlinClass.primaryConstructor ?: return emptySet()
			val propertiesByName = kotlinClass.memberProperties.associateBy { it.name }
			constructor.parameters.mapNotNullTo(LinkedHashSet()) { parameter ->
				if (!parameter.isOptional)
					return@mapNotNullTo null
				val property = parameter.name?.let { propertiesByName[it] } ?: return@mapNotNullTo null
				val annotations = listOf<KAnnotatedElement>(parameter, property).flatMap { it.annotations } +
						listOfNotNull(property.javaField, property.javaGetter).flatMap { it.annotations.asList() }
				val explicitlyRequired = annotations.any {
					it is io.swagger.v3.oas.annotations.media.Schema && it.requiredMode == io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
				}
				if (explicitlyRequired) null else property.name
			}
		} catch (_: Exception) {
			return emptySet()
		} catch (_: LinkageError) {
			return emptySet()
		}
		if (kotlinNames.isEmpty())
			return kotlinNames
		// The schema properties are keyed by their JSON names, which differ from the Kotlin
		// names when renamed with @JsonProperty or @JsonNaming: map them through Jackson.
		val definitions = try {
			objectMapperProvider.jsonMapper()._serializationContext().introspectBeanDescription(javaType).findProperties()
		} catch (_: Exception) {
			return kotlinNames
		}
		val result = LinkedHashSet<String>()
		val mappedKotlinNames = HashSet<String>()
		for (definition in definitions) {
			if (definition.internalName in kotlinNames) {
				result.add(definition.name)
				mappedKotlinNames.add(definition.internalName)
			}
		}
		kotlinNames.filterNotTo(result) { it in mappedKotlinNames }
		return result
	}

	/**
	 * Collects the schemas of a path item: the ones the application reads go to the request
	 * roots, and the ones it writes to the response roots. The callbacks of an operation are
	 * sent by the application, so their directions are swapped.
	 *
	 * @param pathItem the path item
	 * @param components the components
	 * @param requestRoots the request roots
	 * @param responseRoots the response roots
	 */
	private fun collectRoots(pathItem: PathItem, components: Components?, requestRoots: MutableList<Root>, responseRoots: MutableList<Root>) {
		pathItem.parameters?.forEach { collectParameter(it, components, requestRoots) }
		for (operation in pathItem.readOperations()) {
			operation.parameters?.forEach { collectParameter(it, components, requestRoots) }
			operation.requestBody?.let { requestBody ->
				val resolved = requestBody.`$ref`?.let { components?.requestBodies?.get(componentName(it)) } ?: requestBody
				collectContent(resolved.content, requestRoots)
			}
			operation.responses?.values?.forEach { response ->
				val resolved = response.`$ref`?.let { components?.responses?.get(componentName(it)) } ?: response
				collectContent(resolved.content, responseRoots)
				resolved.headers?.values?.forEach { collectHeader(it, components, responseRoots) }
			}
			operation.callbacks?.values?.forEach { callback ->
				val resolved = callback.`$ref`?.let { components?.callbacks?.get(componentName(it)) } ?: callback
				resolved.values.forEach { collectRoots(it, components, responseRoots, requestRoots) }
			}
		}
	}

	/**
	 * Collects the schemas of a parameter.
	 *
	 * @param parameter the parameter
	 * @param components the components
	 * @param roots the roots
	 */
	private fun collectParameter(parameter: Parameter, components: Components?, roots: MutableList<Root>) {
		val resolved = parameter.`$ref`?.let { components?.parameters?.get(componentName(it)) } ?: parameter
		roots.add(Root({ resolved.schema }, { resolved.schema = it }))
		collectContent(resolved.content, roots)
	}

	/**
	 * Collects the schemas of a header.
	 *
	 * @param header the header
	 * @param components the components
	 * @param roots the roots
	 */
	private fun collectHeader(header: Header, components: Components?, roots: MutableList<Root>) {
		val resolved = header.`$ref`?.let { components?.headers?.get(componentName(it)) } ?: header
		roots.add(Root({ resolved.schema }, { resolved.schema = it }))
		collectContent(resolved.content, roots)
	}

	/**
	 * Collects the schemas of a content.
	 *
	 * @param content the content
	 * @param roots the roots
	 */
	private fun collectContent(content: Content?, roots: MutableList<Root>) {
		content?.values?.forEach { mediaType -> roots.add(Root({ mediaType.schema }, { mediaType.schema = it })) }
	}

	/**
	 * Returns the names of the component schemas reachable from the roots.
	 *
	 * @param roots the roots
	 * @param referencesOf the names referenced by a component schema
	 * @return the reachable names
	 */
	private fun reachableNames(roots: List<Root>, referencesOf: (String) -> Set<String>): Set<String> {
		val reached = LinkedHashSet<String>()
		val pending = ArrayDeque<String>()
		roots.mapNotNull { it.get() }.forEach { pending.addAll(referencedNames(it)) }
		while (pending.isNotEmpty()) {
			val name = pending.removeFirst()
			if (reached.add(name))
				pending.addAll(referencesOf(name))
		}
		return reached
	}

	/**
	 * Returns the names of the component schemas a schema references, without following them.
	 *
	 * @param schema the schema
	 * @return the referenced names
	 */
	private fun referencedNames(schema: Schema<*>): Set<String> {
		val names = LinkedHashSet<String>()
		visit(schema) { visited ->
			visited.`$ref`?.let { ref -> schemaName(ref)?.let { names.add(it) } }
			visited.discriminator?.mapping?.values?.forEach { value -> mappedName(value)?.let { names.add(it) } }
		}
		return names
	}

	/**
	 * Points the references of a schema and of its inline schemas to the renamed schemas.
	 *
	 * @param schema the schema
	 * @param renamed the new names, by schema name
	 */
	private fun replaceReferences(schema: Schema<*>, renamed: Map<String, String>) {
		visit(schema) { visited ->
			visited.`$ref`?.let { ref -> schemaName(ref)?.let { name -> renamed[name]?.let { visited.`$ref` = Components.COMPONENTS_SCHEMAS_REF + it } } }
			visited.discriminator?.mapping?.let { mapping ->
				for (entry in mapping.entries) {
					val name = mappedName(entry.value) ?: continue
					val newName = renamed[name] ?: continue
					entry.setValue(if (entry.value.startsWith(Components.COMPONENTS_SCHEMAS_REF)) Components.COMPONENTS_SCHEMAS_REF + newName else newName)
				}
			}
		}
	}

	/**
	 * Removes properties from the `required` lists of a schema: its own list and the ones of
	 * its inline `allOf` members.
	 *
	 * @param schema the schema
	 * @param properties the properties
	 */
	private fun removeRequired(schema: Schema<*>, properties: Set<String>) {
		for (target in listOf(schema) + (schema.allOf ?: emptyList()).filter { it.`$ref` == null }) {
			val required = target.required ?: continue
			val remaining = required.filterNot { it in properties }
			if (remaining.size != required.size)
				target.required = remaining.ifEmpty { null }
		}
	}

	/**
	 * Returns the `required` lists of a schema: its own list and the ones of its inline
	 * `allOf` members.
	 *
	 * @param schema the schema
	 * @return the required lists
	 */
	private fun requiredLists(schema: Schema<*>): List<List<String>> =
		(listOf(schema) + (schema.allOf ?: emptyList()).filter { it.`$ref` == null }).mapNotNull { it.required }

	/**
	 * Visits a schema and its inline schemas, without following references.
	 *
	 * @param schema the schema
	 * @param action the action applied to each schema
	 */
	private fun visit(schema: Schema<*>, action: (Schema<*>) -> Unit) {
		val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Schema<*>, Boolean>())
		val pending = ArrayDeque<Schema<*>>()
		pending.add(schema)
		while (pending.isNotEmpty()) {
			val current = pending.removeFirst()
			if (!visited.add(current))
				continue
			action(current)
			current.properties?.values?.let { pending.addAll(it) }
			current.patternProperties?.values?.let { pending.addAll(it) }
			current.dependentSchemas?.values?.let { pending.addAll(it) }
			current.allOf?.let { pending.addAll(it) }
			current.anyOf?.let { pending.addAll(it) }
			current.oneOf?.let { pending.addAll(it) }
			current.prefixItems?.let { pending.addAll(it) }
			(current.additionalProperties as? Schema<*>)?.let { pending.add(it) }
			listOfNotNull(current.items, current.not, current.contains, current.propertyNames, current.unevaluatedItems,
				current.unevaluatedProperties, current.getIf(), current.then, current.getElse()).forEach { pending.add(it) }
		}
	}

	/**
	 * Returns a name that no other schema uses.
	 *
	 * @param candidate the preferred name
	 * @param schemas the existing schemas
	 * @param reserved the names already chosen
	 * @return the name
	 */
	private fun uniqueName(candidate: String, schemas: Map<String, Schema<*>>, reserved: Collection<String>): String {
		var name = candidate
		var index = 1
		while (schemas.containsKey(name) || name in reserved)
			name = candidate + index++
		return name
	}

	/**
	 * A schema position whose value can be replaced.
	 *
	 * @property get reads the schema
	 * @property set replaces the schema
	 */
	private class Root(val get: () -> Schema<*>?, val set: (Schema<*>) -> Unit)

	private companion object {

		/**
		 * The suffix of the request copies.
		 */
		const val REQUEST_SUFFIX = "Request"

		/**
		 * The annotation Kotlin adds to every Kotlin class.
		 */
		const val KOTLIN_METADATA = "kotlin.Metadata"

		/**
		 * The JSON names of the properties with a default value, by schema name. It is shared by
		 * every instance: the model converters are registered once per JVM, so with several Spring
		 * contexts, the instance of the context started last resolves the schemas of every
		 * context, while each context customizes its document with its own bean.
		 */
		val defaultValueProperties: MutableMap<String, Set<String>> = ConcurrentHashMap()

		/**
		 * Returns the schema name of a local reference, or null for another reference.
		 */
		fun schemaName(ref: String): String? =
			if (ref.startsWith(Components.COMPONENTS_SCHEMAS_REF)) ref.substring(Components.COMPONENTS_SCHEMAS_REF.length) else null

		/**
		 * Returns the schema name of a discriminator mapping value, which is a reference or a
		 * schema name.
		 */
		fun mappedName(value: String): String? =
			if (value.startsWith("#")) schemaName(value) else value.takeIf { !it.contains('/') }

		/**
		 * Returns the last segment of a component reference.
		 */
		fun componentName(ref: String): String = ref.substringAfterLast('/')
	}
}
