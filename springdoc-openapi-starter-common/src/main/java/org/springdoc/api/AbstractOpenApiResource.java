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

package org.springdoc.api;

import java.io.UnsupportedEncodingException;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Locale.LanguageRange;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonView;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.core.filter.SpecFilter;
import io.swagger.v3.core.util.ModelCopy;
import io.swagger.v3.core.util.ReflectionUtils;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Webhook;
import io.swagger.v3.oas.annotations.Webhooks;
import io.swagger.v3.oas.annotations.callbacks.Callback;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.servers.Server;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.RouterOperations;
import org.springdoc.core.customizers.DataRestRouterOperationCustomizer;
import org.springdoc.core.customizers.GlobalOperationComponentsCustomizer;
import org.springdoc.core.customizers.OpenApiLocaleCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.customizers.RouterOperationCustomizer;
import org.springdoc.core.customizers.SpringDocCustomizers;
import org.springdoc.core.fn.AbstractRouterFunctionVisitor;
import org.springdoc.core.fn.RouterFunctionData;
import org.springdoc.core.fn.RouterOperation;
import org.springdoc.core.models.MethodAttributes;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;
import org.springdoc.core.properties.SpringDocConfigProperties.GroupConfig;
import org.springdoc.core.providers.ActuatorProvider;
import org.springdoc.core.providers.CloudFunctionProvider;
import org.springdoc.core.providers.JavadocProvider;
import org.springdoc.core.providers.SpringDocProviders;
import org.springdoc.core.providers.SpringWebProvider;
import org.springdoc.core.service.AbstractRequestService;
import org.springdoc.core.service.GenericParameterService;
import org.springdoc.core.service.GenericResponseService;
import org.springdoc.core.service.OpenAPIService;
import org.springdoc.core.service.OpenAPIService.GeneratedServers;
import org.springdoc.core.service.OperationService;
import org.springdoc.core.utils.PropertyResolverUtils;
import org.springdoc.core.utils.SpringDocAnnotationsUtils;
import org.springdoc.core.utils.SpringDocUtils;
import org.springdoc.core.versions.HeaderVersionStrategy;
import org.springdoc.core.versions.MediaTypeVersionStrategy;
import org.springdoc.core.versions.QueryParamVersionStrategy;
import org.springdoc.core.versions.SpringDocVersionStrategy;

import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.Environment;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.ClassUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.HandlerMethod;

import static org.springdoc.core.converters.SchemaPropertyDeprecatingConverter.isDeprecated;
import static org.springdoc.core.utils.Constants.ACTUATOR_DEFAULT_GROUP;
import static org.springdoc.core.utils.Constants.DEFAULT_SERVER_DESCRIPTION;
import static org.springdoc.core.utils.Constants.DOT;
import static org.springdoc.core.utils.Constants.OPERATION_ATTRIBUTE;
import static org.springdoc.core.utils.Constants.SPRING_MVC_SERVLET_PATH;
import static org.springframework.util.AntPathMatcher.DEFAULT_PATH_SEPARATOR;

/**
 * The type Abstract open api resource.
 *
 * @author bnasslahsen
 * @author kevinraddatz
 * @author hyeonisism
 * @author doljae
 * @author zdary
 */
public abstract class AbstractOpenApiResource extends SpecFilter {

	/**
	 * The constant LOGGER.
	 */
	private static final Logger LOGGER = LoggerFactory.getLogger(AbstractOpenApiResource.class);

	/**
	 * The constant ADDITIONAL_REST_CONTROLLERS.
	 */
	private static final List<Class<?>> ADDITIONAL_REST_CONTROLLERS = Collections.synchronizedList(new ArrayList<>());

	/**
	 * The constant HIDDEN_REST_CONTROLLERS.
	 */
	private static final List<Class<?>> HIDDEN_REST_CONTROLLERS = Collections.synchronizedList(new ArrayList<>());

	/**
	 * The constant MODEL_AND_VIEW_CLASS.
	 */
	private static Class<?> modelAndViewClass;

	/**
	 * The Spring doc config properties.
	 */
	protected final SpringDocConfigProperties springDocConfigProperties;

	/**
	 * The Group name.
	 */
	protected final String groupName;

	/**
	 * The Spring doc providers.
	 */
	protected final SpringDocProviders springDocProviders;

	/**
	 * The Spring doc customizers.
	 */
	protected final SpringDocCustomizers springDocCustomizers;

	/**
	 * The open api builder object factory.
	 */
	private final ObjectFactory<OpenAPIService> openAPIBuilderObjectFactory;

	/**
	 * The Request builder.
	 */
	private final AbstractRequestService requestBuilder;

	/**
	 * The Response builder.
	 */
	private final GenericResponseService responseBuilder;

	/**
	 * The Operation parser.
	 */
	private final OperationService operationParser;

	/**
	 * The Ant path matcher.
	 */
	private final AntPathMatcher antPathMatcher = new AntPathMatcher();

	/**
	 * The Reentrant lock.
	 */
	private final Lock reentrantLock = new ReentrantLock();

	/**
	 * Whether the description does not depend on the locale, computed on first use.
	 */
	private volatile Boolean localeIndependent;

	/**
	 * The Path pattern.
	 */
	private static final Pattern PATH_PATTERN = Pattern.compile("\\{(.*?)}");

	/**
	 * The resolved group config.
	 */
	private final GroupConfig resolvedGroupConfig;

	/**
	 * The Open api builder.
	 */
	protected OpenAPIService openAPIService;


	/**
	 * Instantiates a new Abstract open api resource.
	 *
	 * @param groupName                   the group name
	 * @param openAPIBuilderObjectFactory the open api builder object factory
	 * @param requestBuilder              the request builder
	 * @param responseBuilder             the response builder
	 * @param operationParser             the operation parser
	 * @param springDocConfigProperties   the spring doc config properties
	 * @param springDocProviders          the spring doc providers
	 * @param springDocCustomizers        the spring doc customizers
	 */
	protected AbstractOpenApiResource(String groupName, ObjectFactory<OpenAPIService> openAPIBuilderObjectFactory,
			AbstractRequestService requestBuilder,
			GenericResponseService responseBuilder, OperationService operationParser,
			SpringDocConfigProperties springDocConfigProperties, SpringDocProviders springDocProviders, SpringDocCustomizers springDocCustomizers) {
		super();
		this.groupName = Objects.requireNonNull(groupName, "groupName");
		this.openAPIBuilderObjectFactory = openAPIBuilderObjectFactory;
		this.openAPIService = openAPIBuilderObjectFactory.getObject();
		this.requestBuilder = requestBuilder;
		this.responseBuilder = responseBuilder;
		this.operationParser = operationParser;
		this.springDocProviders = springDocProviders;
		this.springDocCustomizers = springDocCustomizers;
		this.springDocConfigProperties = springDocConfigProperties;
		this.resolvedGroupConfig = springDocConfigProperties.getGroupConfigs().stream()
				.filter(groupConfig -> this.groupName.equals(groupConfig.getGroup()))
				.findAny()
				.orElse(null);
		if (springDocConfigProperties.isPreLoadingEnabled()) {
			if (CollectionUtils.isEmpty(springDocConfigProperties.getPreLoadingLocales())) {
				Executors.newSingleThreadExecutor().execute(this::getOpenApi);
			}
			else {
				for (String locale : springDocConfigProperties.getPreLoadingLocales()) {
					Executors.newSingleThreadExecutor().execute(() -> this.getOpenApi(null, Locale.forLanguageTag(locale)));
				}
			}
		}
	}

	/**
	 * Add rest controllers.
	 *
	 * @param classes the classes
	 */
	public static void addRestControllers(Class<?>... classes) {
		ADDITIONAL_REST_CONTROLLERS.addAll(Arrays.asList(classes));
	}

	/**
	 * Add hidden rest controllers.
	 *
	 * @param classes the classes
	 */
	public static void addHiddenRestControllers(Class<?>... classes) {
		HIDDEN_REST_CONTROLLERS.addAll(Arrays.asList(classes));
	}

	/**
	 * Add hidden rest controllers.
	 *
	 * @param classes the classes
	 */
	public static void addHiddenRestControllers(String... classes) {
		Set<Class<?>> hiddenClasses = new HashSet<>();
		for (String aClass : classes) {
			try {
				hiddenClasses.add(Class.forName(aClass));
			}
			catch (ClassNotFoundException e) {
				LOGGER.warn("The following class doesn't exist and cannot be hidden: {}", aClass);
			}
		}
		HIDDEN_REST_CONTROLLERS.addAll(hiddenClasses);
	}

	/**
	 * Contains response body boolean.
	 *
	 * @param handlerMethod the handler method
	 * @return the boolean
	 */
	public static boolean containsResponseBody(HandlerMethod handlerMethod) {
		ResponseBody responseBodyAnnotation = AnnotationUtils.findAnnotation(handlerMethod.getBeanType(), ResponseBody.class);
		if (responseBodyAnnotation == null)
			responseBodyAnnotation = AnnotationUtils.findAnnotation(handlerMethod.getMethod(), ResponseBody.class);
		return responseBodyAnnotation != null;
	}

	/**
	 * Is hidden rest controllers boolean.
	 *
	 * @param rawClass the raw class
	 * @return the boolean
	 */
	public static boolean isHiddenRestControllers(Class<?> rawClass) {
		List<Class<?>> snapshot;
		synchronized (HIDDEN_REST_CONTROLLERS) {
			snapshot = new ArrayList<>(HIDDEN_REST_CONTROLLERS);
		}
		return snapshot.stream().anyMatch(clazz -> ClassUtils.getUserClass(clazz).isAssignableFrom(rawClass));
	}

	/**
	 * Sets model and view class.
	 *
	 * @param modelAndViewClass the model and view class
	 */
	public static void setModelAndViewClass(Class<?> modelAndViewClass) {
		AbstractOpenApiResource.modelAndViewClass = modelAndViewClass;
	}

	/**
	 * Gets open api.
	 */
	private void getOpenApi() {
		this.getOpenApi(null, Locale.getDefault());
	}

	/**
	 * Gets the name of the group documented by this resource.
	 *
	 * @return the group name
	 */
	public String getGroupName() {
		return groupName;
	}

	/**
	 * Gets the OpenAPI document of this resource, without a server URL derived from a
	 * request. The document is built on the first call, then served from the cache of
	 * this resource.
	 *
	 * @param locale the locale
	 * @return the open api
	 */
	public OpenAPI getOpenApiDocument(Locale locale) {
		return this.getOpenApi(null, locale);
	}

	/**
	 * Gets open api.
	 *
	 * @param locale the locale
	 * @return the open api
	 */
	protected OpenAPI getOpenApi(Locale locale) {
		return this.getOpenApi(null, locale);
	}

	/**
	 * Gets open api.
	 *
	 * @param serverBaseUrl the server base url
	 * @param locale        the locale
	 * @return the open api
	 */
	protected OpenAPI getOpenApi(String serverBaseUrl, Locale locale) {
		this.reentrantLock.lock();
		try {
			final OpenAPI openAPI;
			final Locale finalLocale = selectLocale(locale);
			if (openAPIService.getCachedOpenAPI(finalLocale) == null || springDocConfigProperties.isCacheDisabled()) {
				Instant start = Instant.now();
				openAPI = openAPIService.build(finalLocale);
				Map<String, Object> mappingsMap = openAPIService.getMappingsMap().entrySet().stream()
						.filter(controller -> (AnnotationUtils.findAnnotation(controller.getValue().getClass(),
								Hidden.class) == null))
						.filter(controller -> !isHiddenRestControllers(controller.getValue().getClass()))
						.collect(Collectors.toMap(Entry::getKey, Entry::getValue, (a1, a2) -> a1));

				Map<String, Object> findControllerAdvice = openAPIService.getControllerAdviceMap();
				if (OpenApiVersion.OPENAPI_3_1 == springDocConfigProperties.getApiDocs().getVersion()) {
					openAPI.openapi(OpenApiVersion.OPENAPI_3_1.getVersion());
					openAPI.specVersion(SpecVersion.V31);
					calculateWebhooks(openAPI, locale);
				}
				if (springDocConfigProperties.isDefaultOverrideWithGenericResponse()) {
					if (!CollectionUtils.isEmpty(mappingsMap))
						findControllerAdvice.putAll(mappingsMap);
					responseBuilder.buildGenericResponse(openAPI.getComponents(), findControllerAdvice, finalLocale);
				}
				getPaths(mappingsMap, finalLocale, openAPI);

				if (springDocConfigProperties.isTrimKotlinIndent())
					this.trimIndent(openAPI);

				Optional<CloudFunctionProvider> cloudFunctionProviderOptional = springDocProviders.getSpringCloudFunctionProvider();
				cloudFunctionProviderOptional.ifPresent(cloudFunctionProvider -> {
							List<RouterOperation> routerOperationList = cloudFunctionProvider.getRouterOperations(openAPI);
							if (!CollectionUtils.isEmpty(routerOperationList))
								this.calculatePath(routerOperationList, locale, openAPI);
						}
				);
				boolean serversDeclared = !CollectionUtils.isEmpty(openAPI.getServers());
				if (serversDeclared)
					openAPIService.setServersPresent(true);
				else
					openAPIService.setServersPresent(false);
				openAPIService.updateServers(serverBaseUrl, openAPI);
				Server generatedServer = serversDeclared || CollectionUtils.isEmpty(openAPI.getServers()) ? null : openAPI.getServers().get(0);
				String generatedServerUrl = generatedServer != null ? generatedServer.getUrl() : null;

				if (springDocConfigProperties.isRemoveBrokenReferenceDefinitions())
					this.removeBrokenReferenceDefinitions(openAPI);

				// run the optional customizers
				List<Server> servers = openAPI.getServers();
				List<Server> serversCopy = ModelCopy.deepCopy(servers);

				openAPIService.getContext().getBeanProvider(OpenApiLocaleCustomizer.class).orderedStream().forEach(openApiLocaleCustomizer -> openApiLocaleCustomizer.customise(openAPI, finalLocale));
				springDocCustomizers.getOpenApiCustomizersStream().forEach(openApiCustomizer -> openApiCustomizer.customise(openAPI));
				boolean serversCustomized = !CollectionUtils.isEmpty(openAPI.getServers()) && !openAPI.getServers().equals(serversCopy);
				if (serversCustomized)
					openAPIService.setServersPresent(true);

				openAPIService.setCachedOpenAPI(openAPI, finalLocale);
				// a generated server kept unchanged by a customizer still holds the URL of the request that built the description
				boolean generatedServerKept = serversCustomized && generatedServer != null
						&& Objects.equals(generatedServer.getUrl(), generatedServerUrl)
						&& openAPI.getServers().stream().anyMatch(server -> server == generatedServer);
				openAPIService.setGeneratedServers(openAPI, finalLocale,
						new GeneratedServers(!serversDeclared && !serversCustomized, generatedServerKept ? generatedServer : null));

				LOGGER.info("Init duration for springdoc-openapi is: {} ms",
						Duration.between(start, Instant.now()).toMillis());
			}
			else {
				LOGGER.debug("Fetching openApi document from cache");
				openAPI = openAPIService.getCachedOpenAPI(finalLocale);
			}
			return withServerBaseUrl(openAPI, finalLocale, serverBaseUrl);
		}
		finally {
			SpringDocAnnotationsUtils.clearCache(operationParser.getJavadocProvider());
			this.reentrantLock.unlock();
		}
	}

	/**
	 * Gives the request its own server URL. The cached description is shared by all the
	 * requests and serialized after the lock is released, so it is never modified: a shallow
	 * copy with its own servers is returned when they depend on the request.
	 *
	 * @param openAPI       the cached open api
	 * @param locale        the locale of the cache entry
	 * @param serverBaseUrl the server base url of the request
	 * @return the open api to serialize for this request
	 */
	private OpenAPI withServerBaseUrl(OpenAPI openAPI, Locale locale, String serverBaseUrl) {
		if (serverBaseUrl == null)
			return openAPI;
		GeneratedServers generatedServers = openAPIService.getGeneratedServers(openAPI, locale);
		OpenAPI requestOpenAPI = shallowCopy(openAPI);
		if (generatedServers == null)
			openAPIService.updateServers(serverBaseUrl, requestOpenAPI);
		else if (generatedServers.generated())
			requestOpenAPI.setServers(new ArrayList<>(List.of(new Server().url(serverBaseUrl).description(DEFAULT_SERVER_DESCRIPTION))));
		else if (generatedServers.generatedServer() != null) {
			Server generatedServer = generatedServers.generatedServer();
			requestOpenAPI.setServers(openAPI.getServers().stream()
					.map(server -> server == generatedServer ? shallowCopy(generatedServer).url(serverBaseUrl) : server)
					.collect(Collectors.toCollection(ArrayList::new)));
		}
		else
			return openAPI;
		return requestOpenAPI;
	}

	/**
	 * Shallow copy of a model object.
	 *
	 * @param <T>    the type of the model object
	 * @param source the model object
	 * @return a new instance of the same class sharing the field values of the source
	 */
	@SuppressWarnings("unchecked")
	private static <T> T shallowCopy(T source) {
		T copy = (T) BeanUtils.instantiateClass(source.getClass());
		org.springframework.util.ReflectionUtils.shallowCopyFieldState(source, copy);
		return copy;
	}

	private Locale selectLocale(Locale inputLocale) {
		List<String> allowedLocales = springDocConfigProperties.getAllowedLocales();
		if (CollectionUtils.isEmpty(allowedLocales) && isLocaleIndependent())
			// the description is the same for all the locales: build and cache it once
			return Locale.getDefault();
		if (!CollectionUtils.isEmpty(allowedLocales)) {
			Locale bestMatchingAllowedLocale = Locale.lookup(
					LanguageRange.parse(inputLocale.toLanguageTag()),
					allowedLocales.stream().map(Locale::forLanguageTag).toList()
			);

			return bestMatchingAllowedLocale == null ? Locale.forLanguageTag(allowedLocales.get(0)) : bestMatchingAllowedLocale;
		}

		return inputLocale == null ? Locale.getDefault() : inputLocale;
	}

	/**
	 * Whether the description does not depend on the locale: there is no message to resolve and no
	 * {@link OpenApiLocaleCustomizer}.
	 *
	 * @return the boolean
	 */
	private boolean isLocaleIndependent() {
		Boolean result = localeIndependent;
		if (result == null) {
			PropertyResolverUtils propertyResolverUtils = operationParser.getPropertyResolverUtils();
			result = propertyResolverUtils != null && propertyResolverUtils.isMessageSourceEmpty()
					&& openAPIService.getContext().getBeanProvider(OpenApiLocaleCustomizer.class).stream().findAny().isEmpty();
			localeIndependent = result;
		}
		return result;
	}

	/**
	 * Indents are removed for properties that are mainly used as “explanations” using Open API.
	 *
	 * @param openAPI the open api
	 */
	private void trimIndent(OpenAPI openAPI) {
		trimComponents(openAPI);
		trimPaths(openAPI);
	}

	/**
	 * Trim the indent for descriptions in the 'components' of open api.
	 *
	 * @param openAPI the open api
	 */
	private void trimComponents(OpenAPI openAPI) {
		final PropertyResolverUtils propertyResolverUtils = operationParser.getPropertyResolverUtils();
		if (openAPI.getComponents() == null || openAPI.getComponents().getSchemas() == null) {
			return;
		}
		for (Schema<?> schema : openAPI.getComponents().getSchemas().values()) {
			schema.description(propertyResolverUtils.trimIndent(schema.getDescription()));
			if (schema.getProperties() == null) {
				continue;
			}
			for (Object prop : schema.getProperties().values()) {
				if (prop instanceof Schema<?> schemaProp) {
					schemaProp.setDescription(propertyResolverUtils.trimIndent(schemaProp.getDescription()));
				}
			}
		}
	}

	/**
	 * Trim the indent for descriptions in the 'paths' of open api.
	 *
	 * @param openAPI the open api
	 */
	private void trimPaths(OpenAPI openAPI) {
		final PropertyResolverUtils propertyResolverUtils = operationParser.getPropertyResolverUtils();
		if (openAPI.getPaths() == null) {
			return;
		}
		for (PathItem value : openAPI.getPaths().values()) {
			value.setDescription(propertyResolverUtils.trimIndent(value.getDescription()));
			trimIndentOperation(value.getGet());
			trimIndentOperation(value.getPut());
			trimIndentOperation(value.getPost());
			trimIndentOperation(value.getDelete());
			trimIndentOperation(value.getOptions());
			trimIndentOperation(value.getHead());
			trimIndentOperation(value.getPatch());
			trimIndentOperation(value.getTrace());
		}
	}

	/**
	 * Trim the indent for 'operation'
	 *
	 * @param operation the operation
	 */
	private void trimIndentOperation(Operation operation) {
		final PropertyResolverUtils propertyResolverUtils = operationParser.getPropertyResolverUtils();
		if (operation == null) {
			return;
		}
		operation.setSummary(propertyResolverUtils.trimIndent(operation.getSummary()));
		operation.setDescription(propertyResolverUtils.trimIndent(operation.getDescription()));
	}

	/**
	 * Gets paths.
	 *
	 * @param findRestControllers the find rest controllers
	 * @param locale              the locale
	 * @param openAPI             the open api
	 */
	protected abstract void getPaths(Map<String, Object> findRestControllers, Locale locale, OpenAPI openAPI);


	/**
	 * Calculate webhooks.
	 *
	 * @param calculatedOpenAPI the calculated open api
	 * @param locale            the locale
	 */
	protected void calculateWebhooks(OpenAPI calculatedOpenAPI, Locale locale) {
        Class<?>[] classes = openAPIService.getWebhooksClasses();
        Class<?>[] refinedClasses = Arrays.stream(classes)
                .filter(clazz -> isPackageToScan(clazz.getPackage()))
                .toArray(Class<?>[]::new);
        Webhooks[] webhooksAttr = openAPIService.getWebhooks(refinedClasses);
        if (ArrayUtils.isEmpty(webhooksAttr)) {
			return;
		}
		var webhooks = Arrays.stream(webhooksAttr).map(Webhooks::value).flatMap(Arrays::stream).toArray(Webhook[]::new);
		Arrays.stream(webhooks).forEach(webhook -> {
			io.swagger.v3.oas.annotations.Operation apiOperation = webhook.operation();
			Operation operation = new Operation();
			MethodAttributes methodAttributes = new MethodAttributes(springDocConfigProperties.getDefaultConsumesMediaType(),
					springDocConfigProperties.getDefaultProducesMediaType(), locale);
			operationParser.parse(apiOperation, operation, calculatedOpenAPI, methodAttributes);
			PathItem pathItem = new PathItem().post(operation);
			calculatedOpenAPI.addWebhooks(webhook.name(), pathItem);
		});
	}

	/**
	 * Calculate path.
	 *
	 * @param handlerMethod   the handler method
	 * @param routerOperation the router operation
	 * @param locale          the locale
	 * @param openAPI         the open api
	 */
	protected void calculatePath(HandlerMethod handlerMethod, RouterOperation routerOperation, Locale locale, OpenAPI openAPI) {
		routerOperation = customizeRouterOperation(routerOperation, handlerMethod);

		String operationPath = routerOperation.getPath();
		Set<RequestMethod> requestMethods = new TreeSet<>(Arrays.asList(routerOperation.getMethods()));
		io.swagger.v3.oas.annotations.Operation apiOperation = routerOperation.getOperation();
		String[] methodConsumes = routerOperation.getConsumes();
		String[] methodProduces = routerOperation.getProduces();
		String[] headers = routerOperation.getHeaders();
		Map<String, String> queryParams = routerOperation.getQueryParams();
		SpringDocVersionStrategy springDocVersionStrategy = routerOperation.getSpringDocVersionStrategy();
		if (springDocVersionStrategy == null && routerOperation.getVersion() != null) {
			Optional<SpringWebProvider> springWebProviderOpt = springDocProviders.getSpringWebProvider();
			if (springWebProviderOpt.isPresent()) {
				springDocVersionStrategy = springWebProviderOpt.get().getSpringDocVersionStrategy(
						routerOperation.getVersion(), routerOperation.getParams());
			}
		}
		if (springDocVersionStrategy != null)
			queryParams = springDocVersionStrategy.updateQueryParams(queryParams);
		Components components = openAPI.getComponents();
		Paths paths = openAPI.getPaths();

		Map<HttpMethod, Operation> operationMap = null;
		if (paths.containsKey(operationPath)) {
			PathItem pathItem = paths.get(operationPath);
			operationMap = pathItem.readOperationsMap();
		}

		JavadocProvider javadocProvider = operationParser.getJavadocProvider();

		for (RequestMethod requestMethod : requestMethods) {
			Operation existingOperation = getExistingOperation(operationMap, requestMethod);
			Method method = handlerMethod.getMethod();
			// skip hidden operations
			if (operationParser.isHidden(method))
				continue;

			RequestMapping reqMappingClass = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(),
					RequestMapping.class);

			MethodAttributes methodAttributes = new MethodAttributes(springDocConfigProperties.getDefaultConsumesMediaType(), springDocConfigProperties.getDefaultProducesMediaType(), methodConsumes, methodProduces, headers, springDocVersionStrategy, locale);
			methodAttributes.setMethodOverloaded(existingOperation != null);
			//Use the javadoc return if present
			if (javadocProvider != null) {
				methodAttributes.setJavadocReturn(javadocProvider.getMethodJavadocReturn(handlerMethod.getMethod()));
			}

			if (reqMappingClass != null) {
				methodAttributes.setClassConsumes(reqMappingClass.consumes());
				methodAttributes.setClassProduces(reqMappingClass.produces());
			}

			methodAttributes.calculateHeadersForClass(method.getDeclaringClass());
			methodAttributes.calculateConsumesProduces(method);

			Operation operation = (existingOperation != null) ? existingOperation : new Operation();

			if (isDeprecated(method))
				operation.setDeprecated(true);

			// Add documentation from operation annotation
			if (apiOperation == null || StringUtils.isBlank(apiOperation.operationId()))
				apiOperation = AnnotatedElementUtils.findMergedAnnotation(method,
						io.swagger.v3.oas.annotations.Operation.class);

			calculateJsonView(apiOperation, methodAttributes, method);
			if (apiOperation != null)
				openAPI = operationParser.parse(apiOperation, operation, openAPI, methodAttributes);
			fillParametersList(operation, queryParams, methodAttributes);

			// compute tags
			operation = openAPIService.buildTags(handlerMethod, operation, openAPI, locale);

			io.swagger.v3.oas.annotations.parameters.RequestBody requestBodyDoc = AnnotatedElementUtils.findMergedAnnotation(method,
					io.swagger.v3.oas.annotations.parameters.RequestBody.class);

			// RequestBody in Operation
			requestBuilder.getRequestBodyBuilder()
					.buildRequestBodyFromDoc(requestBodyDoc, methodAttributes, components,
							methodAttributes.getJsonViewAnnotationForRequestBody(), locale)
					.ifPresent(operation::setRequestBody);
			// requests
			operation = requestBuilder.build(handlerMethod, requestMethod, operation, methodAttributes, openAPI);

			// responses
			ApiResponses apiResponses = responseBuilder.build(components, handlerMethod, operation, methodAttributes);
			operation.setResponses(apiResponses);

			// get javadoc method description
			if (javadocProvider != null) {
				String description = javadocProvider.getMethodJavadocDescription(handlerMethod.getMethod());
				String summary = javadocProvider.getFirstSentence(description);
				boolean emptyOverrideDescription = StringUtils.isEmpty(operation.getDescription());
				boolean emptyOverrideSummary = StringUtils.isEmpty(operation.getSummary());
				if (!StringUtils.isEmpty(description) && emptyOverrideDescription) {
					operation.setDescription(description);
				}
				// if there is a previously set description
				// but no summary then it is intentional
				// we keep it as is
				if (!StringUtils.isEmpty(summary) && emptyOverrideSummary && emptyOverrideDescription) {
					operation.setSummary(javadocProvider.getFirstSentence(description));
				}
			}

			Set<Callback> apiCallbacks = AnnotatedElementUtils.findMergedRepeatableAnnotations(method, Callback.class);

			// callbacks
			buildCallbacks(openAPI, methodAttributes, operation, apiCallbacks);

			// allow for customisation
			operation = customizeOperation(operation, components, handlerMethod);

			if (Strings.CS.contains(operationPath, "*")) {
				Matcher matcher = PATH_PATTERN.matcher(operationPath);
				while (matcher.find()) {
					String pathParam = matcher.group(1);
					String newPathParam = pathParam.replace("*", "");
					operationPath = operationPath.replace("{" + pathParam + "}", "{" + newPathParam + "}");
				}
			}

			PathItem pathItemObject = buildPathItem(requestMethod, operation, operationPath, paths);
			paths.addPathItem(operationPath, pathItemObject);
		}
	}

	/**
	 * Build callbacks.
	 *
	 * @param openAPI          the open api
	 * @param methodAttributes the method attributes
	 * @param operation        the operation
	 * @param apiCallbacks     the api callbacks
	 */
	private void buildCallbacks(OpenAPI openAPI, MethodAttributes methodAttributes, Operation operation, Set<Callback> apiCallbacks) {
		if (!CollectionUtils.isEmpty(apiCallbacks))
			operationParser.buildCallbacks(apiCallbacks, openAPI, methodAttributes)
					.ifPresent(operation::setCallbacks);
	}

	/**
	 * Calculate path.
	 *
	 * @param routerOperationList the router operation list
	 * @param locale              the locale
	 * @param openAPI             the open api
	 */
	protected void calculatePath(List<RouterOperation> routerOperationList, Locale locale, OpenAPI openAPI) {
		ApplicationContext applicationContext = openAPIService.getContext();
		if (!CollectionUtils.isEmpty(routerOperationList)) {
			Collections.sort(routerOperationList);
			for (RouterOperation routerOperation : routerOperationList) {
				if (routerOperation.getBeanClass() != null && !Void.class.equals(routerOperation.getBeanClass())) {
					Object handlerBean = applicationContext.getBean(routerOperation.getBeanClass());
					HandlerMethod handlerMethod = null;

					if (StringUtils.isNotBlank(routerOperation.getBeanMethod())) {
						try {
							if (ArrayUtils.isEmpty(routerOperation.getParameterTypes())) {
								Method[] declaredMethods = org.springframework.util.ReflectionUtils.getAllDeclaredMethods(AopUtils.getTargetClass(handlerBean));
								Optional<Method> methodOptional = Arrays.stream(declaredMethods)
										.filter(method -> routerOperation.getBeanMethod().equals(method.getName()) && method.getParameters().length == 0)
										.findAny();
								if (!methodOptional.isPresent())
									methodOptional = Arrays.stream(declaredMethods)
											.filter(method1 -> routerOperation.getBeanMethod().equals(method1.getName()))
											.findAny();
								if (methodOptional.isPresent())
									handlerMethod = new HandlerMethod(handlerBean, methodOptional.get());
							}
							else
								handlerMethod = new HandlerMethod(handlerBean, routerOperation.getBeanMethod(), routerOperation.getParameterTypes());
						}
						catch (NoSuchMethodException e) {
							LOGGER.error(e.getMessage());
						}
						if (handlerMethod != null && isFilterCondition(handlerMethod, routerOperation.getPath(), routerOperation.getProduces(), routerOperation.getConsumes(), routerOperation.getHeaders()))
							calculatePath(handlerMethod, routerOperation, locale, openAPI);
					}
				}
				else if (routerOperation.getOperation() != null && StringUtils.isNotBlank(routerOperation.getOperation().operationId()) && isFilterCondition(routerOperation.getPath(), routerOperation.getProduces(), routerOperation.getConsumes(), routerOperation.getHeaders())) {
					calculatePath(routerOperation, locale, openAPI);
				}
				else if (routerOperation.getOperationModel() != null && StringUtils.isNotBlank(routerOperation.getOperationModel().getOperationId()) && isFilterCondition(routerOperation.getPath(), routerOperation.getProduces(), routerOperation.getConsumes(), routerOperation.getHeaders())) {
					calculatePath(routerOperation, locale, openAPI);
				}
			}
		}
	}

	/**
	 * Calculate path.
	 *
	 * @param routerOperation the router operation
	 * @param locale          the locale
	 * @param openAPI         the open api
	 */
	protected void calculatePath(RouterOperation routerOperation, Locale locale, OpenAPI openAPI) {
		routerOperation = customizeDataRestRouterOperation(routerOperation);

		String operationPath = routerOperation.getPath();
		io.swagger.v3.oas.annotations.Operation apiOperation = routerOperation.getOperation();
		String[] methodConsumes = routerOperation.getConsumes();
		String[] headers = routerOperation.getHeaders();
		Map<String, String> queryParams = routerOperation.getQueryParams();
		SpringDocVersionStrategy springDocVersionStrategy = routerOperation.getSpringDocVersionStrategy();
		if (springDocVersionStrategy == null && routerOperation.getVersion() != null) {
			Optional<SpringWebProvider> springWebProviderOpt = springDocProviders.getSpringWebProvider();
			if (springWebProviderOpt.isPresent()) {
				springDocVersionStrategy = springWebProviderOpt.get().getSpringDocVersionStrategy(
						routerOperation.getVersion(), routerOperation.getParams());
			}
		}
		String[] methodProduces = routerOperation.getProduces();
		if (springDocVersionStrategy instanceof MediaTypeVersionStrategy mediaTypeVersionStrategy
				&& mediaTypeVersionStrategy.getVersion() != null) {
			methodProduces = mediaTypeVersionStrategy.buildProduces();
		}
		else if (ArrayUtils.isEmpty(methodProduces)) {
			methodProduces = new String[] { springDocConfigProperties.getDefaultProducesMediaType() };
		}
		if (springDocVersionStrategy != null)
			queryParams = springDocVersionStrategy.updateQueryParams(queryParams);
		Paths paths = openAPI.getPaths();
		Map<HttpMethod, Operation> operationMap = null;
		if (paths.containsKey(operationPath)) {
			PathItem pathItem = paths.get(operationPath);
			operationMap = pathItem.readOperationsMap();
		}
		for (RequestMethod requestMethod : routerOperation.getMethods()) {
			Operation existingOperation = getExistingOperation(operationMap, requestMethod);
			MethodAttributes methodAttributes = new MethodAttributes(springDocConfigProperties.getDefaultConsumesMediaType(), springDocConfigProperties.getDefaultProducesMediaType(), methodConsumes, methodProduces, headers, springDocVersionStrategy, locale);
			methodAttributes.setMethodOverloaded(existingOperation != null);
			Operation operation = getOperation(routerOperation, existingOperation);
			if (apiOperation != null)
				openAPI = operationParser.parse(apiOperation, operation, openAPI, methodAttributes);

			String operationId = operation.getOperationId();
			operation.setOperationId(operationId);

			fillParametersList(operation, queryParams, methodAttributes, true);
			if (!CollectionUtils.isEmpty(operation.getParameters()))
				operation.getParameters().stream()
						.filter(parameter -> StringUtils.isEmpty(parameter.get$ref()))
						.forEach(parameter -> {
									if (parameter.getSchema() == null)
										parameter.setSchema(new StringSchema());
									if (parameter.getIn() == null)
										parameter.setIn(ParameterIn.QUERY.toString());
								}
						);

			PathItem pathItemObject = buildPathItem(requestMethod, operation, operationPath, paths);
			paths.addPathItem(operationPath, pathItemObject);
		}
	}

	/**
	 * Customize data rest router operation.
	 *
	 * @param routerOperation the router operation
	 * @return the router operation
	 */
	private RouterOperation customizeDataRestRouterOperation(RouterOperation routerOperation) {
		for (DataRestRouterOperationCustomizer dataRestRouterOperationCustomizer : springDocCustomizers.getDataRestRouterOperationCustomizersStream().toList())
			routerOperation = dataRestRouterOperationCustomizer.customize(routerOperation);
		return routerOperation;
	}

	/**
	 * Calculate path.
	 *
	 * @param handlerMethod   the handler method
	 * @param operationPath   the operation path
	 * @param requestMethods  the request methods
	 * @param consumes        the consumes
	 * @param produces        the produces
	 * @param headers         the headers
	 * @param params          the params
	 * @param versionStrategy the version strategy
	 * @param locale          the locale
	 * @param openAPI         the open api
	 */
	protected void calculatePath(HandlerMethod handlerMethod, String operationPath,
			Set<RequestMethod> requestMethods, String[] consumes, String[] produces, String[] headers, String[] params, SpringDocVersionStrategy versionStrategy, Locale locale, OpenAPI openAPI) {
		this.calculatePath(handlerMethod, new RouterOperation(operationPath, requestMethods.toArray(new RequestMethod[requestMethods.size()]), consumes, produces, headers, params, versionStrategy), locale, openAPI);
	}

	/**
	 * Gets router function paths.
	 *
	 * @param beanName              the bean name
	 * @param routerFunctionVisitor the router function visitor
	 * @param locale                the locale
	 * @param openAPI               the open api
	 */
	protected void getRouterFunctionPaths(String beanName, AbstractRouterFunctionVisitor routerFunctionVisitor,
			Locale locale, OpenAPI openAPI) {
		boolean withRouterOperation = routerFunctionVisitor.getRouterFunctionDatas().stream()
				.anyMatch(routerFunctionData -> routerFunctionData.getAttributes().containsKey(OPERATION_ATTRIBUTE));
		if (withRouterOperation) {
			List<RouterFunctionData> datas = routerFunctionVisitor.getRouterFunctionDatas();
			List<RouterOperation> operationList = datas.stream().map(RouterOperation::new).collect(Collectors.toList());
			resolveRouterFunctionVersionStrategies(datas, operationList);
			calculatePath(operationList, locale, openAPI);
		}
		else {
			List<org.springdoc.core.annotations.RouterOperation> routerOperationList = new ArrayList<>();
			ApplicationContext applicationContext = openAPIService.getContext();
			RouterOperations routerOperations = applicationContext.findAnnotationOnBean(beanName, RouterOperations.class);
			if (routerOperations == null) {
				org.springdoc.core.annotations.RouterOperation routerOperation = applicationContext.findAnnotationOnBean(beanName, org.springdoc.core.annotations.RouterOperation.class);
				if (routerOperation != null)
					routerOperationList.add(routerOperation);
			}
			else
				routerOperationList.addAll(Arrays.asList(routerOperations.value()));
			if (routerOperationList.size() == 1) {
				List<RouterFunctionData> datas = routerFunctionVisitor.getRouterFunctionDatas();
				List<RouterOperation> operationList = routerOperationList.stream().map(routerOperation -> new RouterOperation(routerOperation, datas.get(0))).collect(Collectors.toList());
				calculatePath(operationList, locale, openAPI);
			}
			else {
				List<RouterFunctionData> datas = routerFunctionVisitor.getRouterFunctionDatas();
				List<RouterOperation> operationList = routerOperationList.stream().map(RouterOperation::new).collect(Collectors.toList());
				mergeRouters(datas, operationList);
				calculatePath(operationList, locale, openAPI);
			}
		}
	}

	/**
	 * Resolve version strategies for router function operations.
	 *
	 * @param datas      the router function datas
	 * @param operations the router operations
	 */
	private void resolveRouterFunctionVersionStrategies(List<RouterFunctionData> datas, List<RouterOperation> operations) {
		springDocProviders.getSpringWebProvider().ifPresent(springWebProvider -> {
			for (int i = 0; i < operations.size() && i < datas.size(); i++) {
				String version = datas.get(i).getVersion();
				if (version != null) {
					RouterOperation op = operations.get(i);
					SpringDocVersionStrategy strategy = springWebProvider.getSpringDocVersionStrategy(version, datas.get(i).getParams());
					if (strategy != null) {
						op.setPath(strategy.updateOperationPath(op.getPath(), version));
					}
					op.setVersion(version);
				}
			}
		});
	}

	/**
	 * Is filter condition boolean.
	 *
	 * @param handlerMethod the handler method
	 * @param operationPath the operation path
	 * @param produces      the produces
	 * @param consumes      the consumes
	 * @param headers       the headers
	 * @return the boolean
	 */
	protected boolean isFilterCondition(HandlerMethod handlerMethod, String operationPath, String[] produces, String[] consumes, String[] headers) {
		return isMethodToFilter(handlerMethod)
				&& isPackageToScan(handlerMethod.getBeanType().getPackage())
				&& isFilterCondition(operationPath, produces, consumes, headers);
	}

	/**
	 * Is target method suitable for inclusion in current documentation/
	 *
	 * @param handlerMethod the method to check
	 * @return whether the method should be included in the current OpenAPI definition
	 */
	protected boolean isMethodToFilter(HandlerMethod handlerMethod) {
		return this.springDocCustomizers.getMethodFilters()
				.map(Collection::stream)
				.map(stream -> stream.allMatch(m -> m.isMethodToInclude(handlerMethod.getMethod())))
				.orElse(true);
	}

	/**
	 * Is condition to match boolean.
	 *
	 * @param existingConditions the existing conditions
	 * @param conditionType      the condition type
	 * @return the boolean
	 */
	protected boolean isConditionToMatch(String[] existingConditions, ConditionType conditionType) {
		List<String> conditionsToMatch = getConditionsToMatch(conditionType);
		if (CollectionUtils.isEmpty(conditionsToMatch) && resolvedGroupConfig != null) {
			conditionsToMatch = getConditionsToMatch(conditionType, resolvedGroupConfig);
		}
		return CollectionUtils.isEmpty(conditionsToMatch)
				|| (!ArrayUtils.isEmpty(existingConditions) && conditionsToMatch.size() == existingConditions.length && conditionsToMatch.containsAll(Arrays.asList(existingConditions)));
	}

	/**
	 * Is package to scan boolean.
	 *
	 * @param aPackage the a package
	 * @return the boolean
	 */
	protected boolean isPackageToScan(Package aPackage) {
		if (aPackage == null)
			return true;
		final String packageName = aPackage.getName();
		List<String> packagesToScan = springDocConfigProperties.getPackagesToScan();
		List<String> packagesToExclude = springDocConfigProperties.getPackagesToExclude();
		if (CollectionUtils.isEmpty(packagesToScan) && resolvedGroupConfig != null) {
			packagesToScan = resolvedGroupConfig.getPackagesToScan();
		}
		if (CollectionUtils.isEmpty(packagesToExclude) && resolvedGroupConfig != null) {
			packagesToExclude = resolvedGroupConfig.getPackagesToExclude();
		}
		boolean include = CollectionUtils.isEmpty(packagesToScan)
				|| packagesToScan.stream().anyMatch(pack -> packageName.equals(pack)
				|| packageName.startsWith(pack + DOT));
		boolean exclude = !CollectionUtils.isEmpty(packagesToExclude)
				&& (packagesToExclude.stream().anyMatch(pack -> packageName.equals(pack)
				|| packageName.startsWith(pack + DOT)));

		return include && !exclude;
	}

	/**
	 * Is path to match boolean.
	 *
	 * @param operationPath the operation path
	 * @return the boolean
	 */
	protected boolean isPathToMatch(String operationPath) {
		List<String> pathsToMatch = springDocConfigProperties.getPathsToMatch();
		List<String> pathsToExclude = springDocConfigProperties.getPathsToExclude();
		if (CollectionUtils.isEmpty(pathsToMatch) && resolvedGroupConfig != null) {
			pathsToMatch = resolvedGroupConfig.getPathsToMatch();
		}
		if (CollectionUtils.isEmpty(pathsToExclude) && resolvedGroupConfig != null) {
			pathsToExclude = resolvedGroupConfig.getPathsToExclude();
		}
		boolean include = CollectionUtils.isEmpty(pathsToMatch) || pathsToMatch.stream().anyMatch(pattern -> antPathMatcher.match(pattern, operationPath));
		boolean exclude = !CollectionUtils.isEmpty(pathsToExclude) && pathsToExclude.stream().anyMatch(pattern -> antPathMatcher.match(pattern, operationPath));
		return include && !exclude;
	}

	/**
	 * Decode string.
	 *
	 * @param requestURI the request uri
	 * @return the string
	 */
	protected String decode(String requestURI) {
		try {
			return URLDecoder.decode(requestURI, StandardCharsets.UTF_8.toString());
		}
		catch (UnsupportedEncodingException e) {
			return requestURI;
		}
	}

	/**
	 * Is additional rest controller boolean.
	 *
	 * @param rawClass the raw class
	 * @return the boolean
	 */
	protected boolean isAdditionalRestController(Class<?> rawClass) {
		List<Class<?>> snapshot;
		synchronized (ADDITIONAL_REST_CONTROLLERS) {
			snapshot = new ArrayList<>(ADDITIONAL_REST_CONTROLLERS);
		}
		return snapshot.stream().anyMatch(clazz -> ClassUtils.getUserClass(clazz).isAssignableFrom(rawClass));
	}

	/**
	 * Is rest controller boolean.
	 *
	 * @param restControllers the rest controllers
	 * @param handlerMethod   the handler method
	 * @param operationPath   the operation path
	 * @return the boolean
	 */
	protected boolean isRestController(Map<String, Object> restControllers, HandlerMethod handlerMethod,
			String operationPath) {
		boolean hasOperationAnnotation = AnnotatedElementUtils.hasAnnotation(handlerMethod.getMethod(), io.swagger.v3.oas.annotations.Operation.class);

		return ((containsResponseBody(handlerMethod) || hasOperationAnnotation) && restControllers.containsKey(handlerMethod.getBean().toString()) || isAdditionalRestController(handlerMethod.getBeanType()))
				&& operationPath.startsWith(DEFAULT_PATH_SEPARATOR)
				&& (springDocConfigProperties.isModelAndViewAllowed() || modelAndViewClass == null || !modelAndViewClass.isAssignableFrom(handlerMethod.getMethod().getReturnType()));
	}

	/**
	 * Gets default allowed http methods.
	 *
	 * @return the default allowed http methods
	 */
	protected Set<RequestMethod> getDefaultAllowedHttpMethods() {
		RequestMethod[] allowedRequestMethods = { RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH, RequestMethod.DELETE, RequestMethod.OPTIONS, RequestMethod.HEAD };
		return new HashSet<>(Arrays.asList(allowedRequestMethods));
	}

	/**
	 * Customise operation.
	 *
	 * @param operation     the operation
	 * @param components    the components
	 * @param handlerMethod the handler method
	 * @return the operation
	 */
	protected Operation customizeOperation(Operation operation, Components components, HandlerMethod handlerMethod) {
		for (OperationCustomizer operationCustomizer : springDocCustomizers.getOperationCustomizersStream().toList()) {
			if (operationCustomizer instanceof GlobalOperationComponentsCustomizer globalOperationComponentsCustomizer)
				operation = globalOperationComponentsCustomizer.customize(operation, components, handlerMethod);
			else
				operation = operationCustomizer.customize(operation, handlerMethod);
		}
		return operation;
	}

	/**
	 * Customise router operation
	 *
	 * @param routerOperation the router operation
	 * @param handlerMethod   the handler method
	 * @return the router operation
	 */
	protected RouterOperation customizeRouterOperation(RouterOperation routerOperation, HandlerMethod handlerMethod) {
		for (RouterOperationCustomizer routerOperationCustomizer : springDocCustomizers.getRouterOperationCustomizersStream().toList())
			routerOperation = routerOperationCustomizer.customize(routerOperation, handlerMethod);
		return routerOperation;
	}

	/**
	 * Merge routers.
	 *
	 * @param routerFunctionDatas the router function datas
	 * @param routerOperationList the router operation list
	 */
	protected void mergeRouters(List<RouterFunctionData> routerFunctionDatas, List<RouterOperation> routerOperationList) {
		for (RouterOperation routerOperation : routerOperationList) {
			if (StringUtils.isNotBlank(routerOperation.getPath())) {
				// PATH
				List<RouterFunctionData> routerFunctionDataList = routerFunctionDatas.stream()
						.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath()))
						.toList();
				if (routerFunctionDataList.size() == 1)
					fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
				else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getMethods())) {
					// PATH + METHOD
					routerFunctionDataList = routerFunctionDatas.stream()
							.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
									&& isEqualMethods(routerOperation.getMethods(), routerFunctionData1.getMethods()))
							.toList();
					if (routerFunctionDataList.size() == 1)
						fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
					else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getProduces())) {
						// PATH + METHOD + PRODUCES
						routerFunctionDataList = routerFunctionDatas.stream()
								.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
										&& isEqualMethods(routerOperation.getMethods(), routerFunctionData1.getMethods())
										&& isEqualArrays(routerFunctionData1.getProduces(), routerOperation.getProduces()))
								.toList();
						if (routerFunctionDataList.size() == 1)
							fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
						else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getConsumes())) {
							// PATH + METHOD + PRODUCES + CONSUMES
							routerFunctionDataList = routerFunctionDatas.stream()
									.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
											&& isEqualMethods(routerOperation.getMethods(), routerFunctionData1.getMethods())
											&& isEqualArrays(routerFunctionData1.getProduces(), routerOperation.getProduces())
											&& isEqualArrays(routerFunctionData1.getConsumes(), routerOperation.getConsumes()))
									.toList();
							if (routerFunctionDataList.size() == 1)
								fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
						}
					}
					else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getConsumes())) {
						// PATH + METHOD + CONSUMES
						routerFunctionDataList = routerFunctionDatas.stream()
								.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
										&& isEqualMethods(routerOperation.getMethods(), routerFunctionData1.getMethods())
										&& isEqualArrays(routerFunctionData1.getConsumes(), routerOperation.getConsumes()))
								.toList();
						if (routerFunctionDataList.size() == 1)
							fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
					}
				}
				else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getProduces())) {
					// PATH + PRODUCES
					routerFunctionDataList = routerFunctionDatas.stream()
							.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
									&& isEqualArrays(routerFunctionData1.getProduces(), routerOperation.getProduces()))
							.toList();
					if (routerFunctionDataList.size() == 1)
						fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
					else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getConsumes())) {
						// PATH + PRODUCES + CONSUMES
						routerFunctionDataList = routerFunctionDatas.stream()
								.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
										&& isEqualArrays(routerFunctionData1.getConsumes(), routerOperation.getConsumes())
										&& isEqualArrays(routerFunctionData1.getProduces(), routerOperation.getProduces()))
								.toList();
						if (routerFunctionDataList.size() == 1)
							fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
					}
				}
				else if (routerFunctionDataList.size() > 1 && ArrayUtils.isNotEmpty(routerOperation.getConsumes())) {
					// PATH + CONSUMES
					routerFunctionDataList = routerFunctionDatas.stream()
							.filter(routerFunctionData1 -> routerFunctionData1.getPath().equals(routerOperation.getPath())
									&& isEqualArrays(routerFunctionData1.getConsumes(), routerOperation.getConsumes()))
							.toList();
					if (routerFunctionDataList.size() == 1)
						fillRouterOperation(routerFunctionDataList.get(0), routerOperation);
				}
			}
		}
	}

	/**
	 * Calculate json view.
	 *
	 * @param apiOperation     the api operation
	 * @param methodAttributes the method attributes
	 * @param method           the method
	 */
	private void calculateJsonView(io.swagger.v3.oas.annotations.Operation apiOperation,
			MethodAttributes methodAttributes, Method method) {
		JsonView jsonViewAnnotation;
		JsonView jsonViewAnnotationForRequestBody;
		if (apiOperation != null && apiOperation.ignoreJsonView()) {
			jsonViewAnnotation = null;
			jsonViewAnnotationForRequestBody = null;
		}
		else {
			jsonViewAnnotation = AnnotatedElementUtils.findMergedAnnotation(method, JsonView.class);
			/*
			 * If one and only one exists, use the @JsonView annotation from the method
			 * parameter annotated with @RequestBody. Otherwise fall back to the @JsonView
			 * annotation for the method itself.
			 */
			jsonViewAnnotationForRequestBody = (JsonView) Arrays.stream(ReflectionUtils.getParameterAnnotations(method))
					.filter(arr -> Arrays.stream(arr)
							.anyMatch(annotation -> (annotation.annotationType()
									.equals(io.swagger.v3.oas.annotations.parameters.RequestBody.class) || annotation.annotationType().equals(RequestBody.class))))
					.flatMap(Arrays::stream).filter(annotation -> annotation.annotationType().equals(JsonView.class))
					.reduce((a, b) -> null).orElse(jsonViewAnnotation);
		}
		methodAttributes.setJsonViewAnnotation(jsonViewAnnotation);
		methodAttributes.setJsonViewAnnotationForRequestBody(jsonViewAnnotationForRequestBody);
	}

	/**
	 * Is equal arrays boolean.
	 *
	 * @param array1 the array 1
	 * @param array2 the array 2
	 * @return the boolean
	 */
	private boolean isEqualArrays(String[] array1, String[] array2) {
		Arrays.sort(array1);
		Arrays.sort(array2);
		return Arrays.equals(array1, array2);
	}

	/**
	 * Is equal methods boolean.
	 *
	 * @param requestMethods1 the request methods 1
	 * @param requestMethods2 the request methods 2
	 * @return the boolean
	 */
	private boolean isEqualMethods(RequestMethod[] requestMethods1, RequestMethod[] requestMethods2) {
		Arrays.sort(requestMethods1);
		Arrays.sort(requestMethods2);
		return Arrays.equals(requestMethods1, requestMethods2);
	}

	/**
	 * Fill parameters list.
	 *
	 * @param operation        the operation
	 * @param queryParams      the query params
	 * @param methodAttributes the method attributes
	 */
	private void fillParametersList(Operation operation, Map<String, String> queryParams, MethodAttributes methodAttributes) {
		fillParametersList(operation, queryParams, methodAttributes, false);
	}

	/**
	 * Fill parameters list.
	 *
	 * @param operation             the operation
	 * @param queryParams           the query params
	 * @param methodAttributes      the method attributes
	 * @param addHeadersWhenEmpty   whether to add headers when operation has no parameters
	 */
	private void fillParametersList(Operation operation, Map<String, String> queryParams, MethodAttributes methodAttributes, boolean addHeadersWhenEmpty) {
		calculateDefaultVersionServed(operation, methodAttributes);
		List<Parameter> parametersList = operation.getParameters();
		if (parametersList == null)
			parametersList = new ArrayList<>();
		Collection<Parameter> headersMap = AbstractRequestService.getHeaders(methodAttributes, new LinkedHashMap<>());
		headersMap.forEach(parameter -> {
			if (!CollectionUtils.isEmpty(operation.getParameters())) {
				if (operation.getParameters().stream().noneMatch(p -> parameter.getName().equals(p.getName()))) {
					operation.addParametersItem(parameter);
				}
				else {
					operation.getParameters().stream()
							.filter(p -> parameter.getName().equals(p.getName()))
							.findFirst()
							.ifPresent(existingParam -> {
								if (existingParam.getSchema() != null && parameter.getSchema() != null) {
									if (parameter.getSchema().getEnum() != null)
										for (Object enumValue : parameter.getSchema().getEnum())
											AbstractRequestService.addEnumValue(existingParam.getSchema(), enumValue);
									if (existingParam.getSchema().getDefault() == null)
										existingParam.getSchema().setDefault(parameter.getSchema().getDefault());
								}
							});
				}
			}
			else if (addHeadersWhenEmpty) {
				operation.addParametersItem(parameter);
			}
		});
		if (!CollectionUtils.isEmpty(queryParams)) {
			Map<String, String> versionDefaultMap = null;
			if(methodAttributes.getSpringDocVersionStrategy() != null)
				versionDefaultMap= methodAttributes.getSpringDocVersionStrategy().getVersionDefaultMap();
			for (Entry<String, String> entry : queryParams.entrySet()) {
				String name = entry.getKey();
				String value = entry.getValue();
				String defaultValue = (versionDefaultMap != null) ? versionDefaultMap.get(name) : value;
				if (versionDefaultMap != null && !AbstractRequestService.isDefaultVersionServed(methodAttributes, value, defaultValue))
					defaultValue = null;
				Optional<Parameter> existingParam = parametersList.stream()
						.filter(p -> name.equals(p.getName()) && ParameterIn.QUERY.toString().equals(p.getIn()))
						.findAny();
				if (existingParam.isPresent() && existingParam.get().getSchema() != null
						&& existingParam.get().getSchema().getEnum() != null
						&& !existingParam.get().getSchema().getEnum().contains(value)) {
					AbstractRequestService.addEnumValue(existingParam.get().getSchema(), value);
					if (versionDefaultMap != null && defaultValue != null)
						AbstractRequestService.addDefaultVersion(existingParam.get().getSchema(), defaultValue);
				}
				else {
					Parameter parameter = new Parameter();
					parameter.setName(name);
					StringSchema schema = new StringSchema()._enum(new ArrayList<>(Collections.singletonList(value)));
					if (defaultValue != null)
						AbstractRequestService.addDefaultVersion(schema, defaultValue);
					parameter.setSchema(schema);
					parameter.setRequired(true);
					parameter.setIn(ParameterIn.QUERY.toString());
					GenericParameterService.mergeParameter(parametersList, parameter);
				}
			}
			operation.setParameters(parametersList);
		}
	}

	/**
	 * Calculate whether the operation serves the default version, when it is mapped to handler methods with and without a version.
	 *
	 * @param operation        the operation
	 * @param methodAttributes the method attributes
	 */
	private void calculateDefaultVersionServed(Operation operation, MethodAttributes methodAttributes) {
		SpringDocVersionStrategy springDocVersionStrategy = methodAttributes.getSpringDocVersionStrategy();
		String versionName;
		String versionIn;
		if (springDocVersionStrategy instanceof HeaderVersionStrategy headerVersionStrategy) {
			versionName = headerVersionStrategy.getHeaderName();
			versionIn = ParameterIn.HEADER.toString();
		}
		else if (springDocVersionStrategy instanceof QueryParamVersionStrategy queryParamVersionStrategy) {
			versionName = queryParamVersionStrategy.getParameterName();
			versionIn = ParameterIn.QUERY.toString();
		}
		else
			return;
		String defaultVersion = springDocVersionStrategy.getVersionDefaultMap().get(versionName);
		if (defaultVersion == null || !methodAttributes.isMethodOverloaded())
			return;
		Optional<Parameter> versionParameter = Optional.ofNullable(operation.getParameters()).orElse(Collections.emptyList()).stream()
				.filter(parameter -> versionName.equals(parameter.getName()) && versionIn.equals(parameter.getIn()))
				.findFirst();
		// A handler method without a version serves the default version
		if (springDocVersionStrategy.getVersion() == null)
			versionParameter.ifPresent(parameter -> AbstractRequestService.addDefaultVersion(parameter.getSchema(), defaultVersion));
		else if (versionParameter.isEmpty())
			methodAttributes.setDefaultVersionServed(true);
	}

	/**
	 * Fill router operation.
	 *
	 * @param routerFunctionData the router function data
	 * @param routerOperation    the router operation
	 */
	private void fillRouterOperation(RouterFunctionData routerFunctionData, RouterOperation routerOperation) {
		if (ArrayUtils.isEmpty(routerOperation.getConsumes()))
			routerOperation.setConsumes(routerFunctionData.getConsumes());
		if (ArrayUtils.isEmpty(routerOperation.getProduces()))
			routerOperation.setProduces(routerFunctionData.getProduces());
		if (ArrayUtils.isEmpty(routerOperation.getHeaders()))
			routerOperation.setHeaders(routerFunctionData.getHeaders());
		if (ArrayUtils.isEmpty(routerOperation.getMethods()))
			routerOperation.setMethods(routerFunctionData.getMethods());
		if (CollectionUtils.isEmpty(routerOperation.getQueryParams()))
			routerOperation.setQueryParams(routerFunctionData.getQueryParams());
	}

	/**
	 * Build path item.
	 *
	 * @param requestMethod the request method
	 * @param operation     the operation
	 * @param operationPath the operation path
	 * @param paths         the paths
	 * @return the path item
	 */
	private PathItem buildPathItem(RequestMethod requestMethod, Operation operation, String operationPath,
			Paths paths) {
		PathItem pathItemObject;
		if (operation != null && !CollectionUtils.isEmpty(operation.getParameters())) {
			Iterator<Parameter> paramIt = operation.getParameters().iterator();
			while (paramIt.hasNext()) {
				Parameter parameter = paramIt.next();
				if (ParameterIn.PATH.toString().equals(parameter.getIn())) {
					// check it's present in the path
					String name = parameter.getName();
					if (!Strings.CS.containsAny(operationPath, "{" + name + "}", "{*" + name + "}"))
						paramIt.remove();
					else
						SpringDocUtils.fixNullablePathParameter(parameter);
				}
			}
		}
		if (paths.containsKey(operationPath))
			pathItemObject = paths.get(operationPath);
		else
			pathItemObject = new PathItem();

		switch (requestMethod) {
			case POST:
				pathItemObject.post(operation);
				break;
			case GET:
				pathItemObject.get(operation);
				break;
			case DELETE:
				pathItemObject.delete(operation);
				break;
			case PUT:
				pathItemObject.put(operation);
				break;
			case PATCH:
				pathItemObject.patch(operation);
				break;
			case TRACE:
				pathItemObject.trace(operation);
				break;
			case HEAD:
				pathItemObject.head(operation);
				break;
			case OPTIONS:
				pathItemObject.options(operation);
				break;
			default:
				// Do nothing here
				break;
		}
		return pathItemObject;
	}

	/**
	 * Gets existing operation.
	 *
	 * @param operationMap  the operation map
	 * @param requestMethod the request method
	 * @return the existing operation
	 */
	private Operation getExistingOperation(Map<HttpMethod, Operation> operationMap, RequestMethod requestMethod) {
		Operation existingOperation = null;
		if (!CollectionUtils.isEmpty(operationMap)) {
			// Get existing operation definition
			switch (requestMethod) {
				case GET:
					existingOperation = operationMap.get(HttpMethod.GET);
					break;
				case POST:
					existingOperation = operationMap.get(HttpMethod.POST);
					break;
				case PUT:
					existingOperation = operationMap.get(HttpMethod.PUT);
					break;
				case DELETE:
					existingOperation = operationMap.get(HttpMethod.DELETE);
					break;
				case PATCH:
					existingOperation = operationMap.get(HttpMethod.PATCH);
					break;
				case HEAD:
					existingOperation = operationMap.get(HttpMethod.HEAD);
					break;
				case OPTIONS:
					existingOperation = operationMap.get(HttpMethod.OPTIONS);
					break;
				default:
					// Do nothing here
					break;
			}
		}
		return existingOperation;
	}

	/**
	 * Gets operation.
	 *
	 * @param routerOperation   the router operation
	 * @param existingOperation the existing operation
	 * @return the operation
	 */
	private Operation getOperation(RouterOperation routerOperation, Operation existingOperation) {
		Operation operationModel = routerOperation.getOperationModel();
		Operation operation;
		if (existingOperation != null && operationModel == null) {
			operation = existingOperation;
		}
		else if (existingOperation == null && operationModel != null) {
			operation = operationModel;
		}
		else if (existingOperation != null) {
			operation = operationParser.mergeOperation(existingOperation, operationModel);
		}
		else {
			operation = new Operation();
		}
		return operation;
	}

	/**
	 * Init open api builder.
	 *
	 * @param locale the locale
	 */
	protected void initOpenAPIBuilder(Locale locale) {
		locale = selectLocale(locale);
		if (openAPIService.getCachedOpenAPI(locale) != null && springDocConfigProperties.isCacheDisabled()) {
			openAPIService = openAPIBuilderObjectFactory.getObject();
		}
	}

	/**
	 * Write yaml value string.
	 *
	 * @param openAPI the open api
	 * @return the string
	 * @throws JacksonException the jackson exception
	 */
	protected byte[] writeYamlValue(OpenAPI openAPI) throws JacksonException {
		String result;
		ObjectMapper objectMapper = springDocProviders.yamlWriterMapper();
		if (!springDocConfigProperties.isWriterWithDefaultPrettyPrinter())
			result = objectMapper.writerFor(OpenAPI.class).writeValueAsString(openAPI);
		else
			result = objectMapper.writerWithDefaultPrettyPrinter().forType(OpenAPI.class).writeValueAsString(openAPI);
		return result.getBytes(StandardCharsets.UTF_8);
	}

	/**
	 * Gets actuator uri.
	 *
	 * @param scheme the scheme
	 * @param host   the host
	 * @return the actuator uri
	 */
	protected URI getActuatorURI(String scheme, String host) {
		final Optional<ActuatorProvider> actuatorProviderOptional = springDocProviders.getActuatorProvider();
		URI uri = null;
		if (actuatorProviderOptional.isPresent()) {
			ActuatorProvider actuatorProvider = actuatorProviderOptional.get();
			int port;
			String path;
			if (ACTUATOR_DEFAULT_GROUP.equals(this.groupName)) {
				port = actuatorProvider.getActuatorPort();
				path = actuatorProvider.getActuatorPath();
			}
			else {
				port = actuatorProvider.getApplicationPort();
				path = actuatorProvider.getContextPath();
				String mvcServletPath = this.openAPIService.getContext().getBean(Environment.class).getProperty(SPRING_MVC_SERVLET_PATH);
				if (SpringDocUtils.isValidPath(mvcServletPath))
					path = path + mvcServletPath;
			}
			try {
				uri = new URI(StringUtils.defaultIfEmpty(scheme, "http"), null, StringUtils.defaultIfEmpty(host, "localhost"), port, path, null, null);
			}
			catch (URISyntaxException e) {
				LOGGER.error("Unable to parse the URL: scheme {}, host {}, port {}, path {}", scheme, host, port, path);
			}
		}
		return uri;
	}

	/**
	 * Is actuator rest controller boolean.
	 *
	 * @param operationPath the operation path
	 * @param handlerMethod the handler method
	 * @return the boolean
	 */
	protected boolean isActuatorRestController(String operationPath, HandlerMethod handlerMethod) {
		Optional<ActuatorProvider> actuatorProviderOptional = springDocProviders.getActuatorProvider();
		boolean isActuatorRestController = false;
		if (actuatorProviderOptional.isPresent())
			isActuatorRestController = actuatorProviderOptional.get().isRestController(operationPath, handlerMethod);
		return springDocConfigProperties.isShowActuator() && isActuatorRestController && (modelAndViewClass == null || !modelAndViewClass.isAssignableFrom(handlerMethod.getMethod().getReturnType()));
	}

	/**
	 * Write json value string.
	 *
	 * @param openAPI the open api
	 * @return the string
	 * @throws JacksonException the jackson exception
	 */
	protected byte[] writeJsonValue(OpenAPI openAPI) throws JacksonException {
		String result;
		ObjectMapper objectMapper = springDocProviders.jsonWriterMapper();
		if (!springDocConfigProperties.isWriterWithDefaultPrettyPrinter())
			result = objectMapper.writerFor(OpenAPI.class).writeValueAsString(openAPI);
		else
			result = objectMapper.writerWithDefaultPrettyPrinter().forType(OpenAPI.class).writeValueAsString(openAPI);
		return result.getBytes(StandardCharsets.UTF_8);
	}

	/**
	 * Gets conditions to match.
	 *
	 * @param conditionType the condition type
	 * @param groupConfigs  the group configs
	 * @return the conditions to match
	 */
	private List<String> getConditionsToMatch(ConditionType conditionType, GroupConfig... groupConfigs) {
		List<String> conditionsToMatch = null;
		GroupConfig groupConfig = null;
		if (ArrayUtils.isNotEmpty(groupConfigs))
			groupConfig = groupConfigs[0];
		switch (conditionType) {
			case HEADERS:
				conditionsToMatch = (groupConfig != null) ? groupConfig.getHeadersToMatch() : springDocConfigProperties.getHeadersToMatch();
				break;
			case PRODUCES:
				conditionsToMatch = (groupConfig != null) ? groupConfig.getProducesToMatch() : springDocConfigProperties.getProducesToMatch();
				break;
			case CONSUMES:
				conditionsToMatch = (groupConfig != null) ? groupConfig.getConsumesToMatch() : springDocConfigProperties.getConsumesToMatch();
				break;
			default:
				break;
		}
		return conditionsToMatch;
	}

	/**
	 * Is filter condition boolean.
	 *
	 * @param operationPath the operation path
	 * @param produces      the produces
	 * @param consumes      the consumes
	 * @param headers       the headers
	 * @return the boolean
	 */
	private boolean isFilterCondition(String operationPath, String[] produces, String[] consumes, String[] headers) {
		return isPathToMatch(operationPath)
				&& isConditionToMatch(produces, ConditionType.PRODUCES)
				&& isConditionToMatch(consumes, ConditionType.CONSUMES)
				&& isConditionToMatch(headers, ConditionType.HEADERS);
	}

	/**
	 * The enum Condition type.
	 */
	enum ConditionType {
		/**
		 * Produces condition type.
		 */
		PRODUCES,
		/**
		 * Consumes condition type.
		 */
		CONSUMES,
		/**
		 * Headers condition type.
		 */
		HEADERS
	}
}
