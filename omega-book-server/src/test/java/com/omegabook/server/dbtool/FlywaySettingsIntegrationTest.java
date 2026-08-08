package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.ConfigurableEnvironment;

import com.omegabook.server.support.IntegrationTest;

/**
 * Lệnh dữ liệu chạy Flyway giống hệt server: cấu hình Flyway mà Spring Boot dựng cho server (bean {@link Flyway})
 * phải trùng cấu hình {@link FlywaySettings} dựng từ cùng môi trường, ở mọi thiết lập ảnh hưởng tới migration.
 * Thêm khoá {@code spring.flyway.*} vào application.yml hoặc thêm bean Callback/JavaMigration mà quên lệnh dữ liệu thì
 * test này hỏng.
 */
class FlywaySettingsIntegrationTest extends IntegrationTest {

	@Autowired
	Flyway serverFlyway;

	@Autowired
	ConfigurableEnvironment environment;

	@Test
	void commandRunsMigrationsWithTheServerConfiguration() {
		Configuration server = serverFlyway.getConfiguration();
		Configuration command = FlywaySettings.bind(environment).configure("jdbc:postgresql://localhost/khong-dung",
				"omega", "x");

		assertThat(settings(command)).isEqualTo(settings(server));
		// Migration Java (V10...) phải được Flyway tự tìm trong classpath:db/migration, không phải bean Spring,
		// vì lệnh dữ liệu không có Spring context; callback cũng vậy.
		assertThat(server.getJavaMigrations()).isEmpty();
		assertThat(server.getCallbacks()).isEmpty();
		assertThat(server.getPlaceholders()).containsKey("storageDir");
	}

	private static Map<String, String> settings(Configuration c) {
		Map<String, Function<Configuration, Object>> getters = new LinkedHashMap<>();
		getters.put("locations", x -> Arrays.stream(x.getLocations()).map(Object::toString).toList());
		getters.put("callbackLocations", x -> Arrays.stream(x.getCallbackLocations()).map(Object::toString).toList());
		getters.put("failOnMissingLocations", Configuration::isFailOnMissingLocations);
		getters.put("encoding", Configuration::getEncoding);
		getters.put("detectEncoding", Configuration::isDetectEncoding);
		getters.put("connectRetries", Configuration::getConnectRetries);
		getters.put("connectRetriesInterval", Configuration::getConnectRetriesInterval);
		getters.put("lockRetryCount", Configuration::getLockRetryCount);
		getters.put("initSql", Configuration::getInitSql);
		getters.put("defaultSchema", Configuration::getDefaultSchema);
		getters.put("schemas", x -> Arrays.asList(x.getSchemas()));
		getters.put("createSchemas", Configuration::isCreateSchemas);
		getters.put("table", Configuration::getTable);
		getters.put("tablespace", Configuration::getTablespace);
		getters.put("baselineOnMigrate", Configuration::isBaselineOnMigrate);
		getters.put("baselineVersion", Configuration::getBaselineVersion);
		getters.put("baselineDescription", Configuration::getBaselineDescription);
		getters.put("installedBy", Configuration::getInstalledBy);
		getters.put("placeholders", x -> new TreeMap<>(x.getPlaceholders()));
		getters.put("placeholderReplacement", Configuration::isPlaceholderReplacement);
		getters.put("placeholderPrefix", Configuration::getPlaceholderPrefix);
		getters.put("placeholderSuffix", Configuration::getPlaceholderSuffix);
		getters.put("placeholderSeparator", Configuration::getPlaceholderSeparator);
		getters.put("scriptPlaceholderPrefix", Configuration::getScriptPlaceholderPrefix);
		getters.put("scriptPlaceholderSuffix", Configuration::getScriptPlaceholderSuffix);
		getters.put("sqlMigrationPrefix", Configuration::getSqlMigrationPrefix);
		getters.put("sqlMigrationSeparator", Configuration::getSqlMigrationSeparator);
		getters.put("sqlMigrationSuffixes", x -> Arrays.asList(x.getSqlMigrationSuffixes()));
		getters.put("repeatableSqlMigrationPrefix", Configuration::getRepeatableSqlMigrationPrefix);
		getters.put("executeInTransaction", Configuration::isExecuteInTransaction);
		getters.put("mixed", Configuration::isMixed);
		getters.put("group", Configuration::isGroup);
		getters.put("outOfOrder", Configuration::isOutOfOrder);
		getters.put("skipExecutingMigrations", Configuration::isSkipExecutingMigrations);
		getters.put("ignoreMigrationPatterns", x -> Arrays.stream(x.getIgnoreMigrationPatterns()).map(Object::toString)
				.toList());
		getters.put("validateMigrationNaming", Configuration::isValidateMigrationNaming);
		getters.put("validateOnMigrate", Configuration::isValidateOnMigrate);
		getters.put("cleanDisabled", Configuration::isCleanDisabled);
		getters.put("skipDefaultCallbacks", Configuration::isSkipDefaultCallbacks);
		getters.put("skipDefaultResolvers", Configuration::isSkipDefaultResolvers);
		getters.put("callbacks", x -> x.getCallbacks().length);
		getters.put("resolvers", x -> x.getResolvers().length);
		getters.put("javaMigrations", x -> x.getJavaMigrations().length);
		getters.put("cherryPick", x -> x.getCherryPick() == null ? null
				: Arrays.stream(x.getCherryPick()).map(Object::toString).toList());
		getters.put("target", Configuration::getTarget);
		getters.put("failOnMissingTarget", Configuration::isFailOnMissingTarget);
		getters.put("loggers", x -> Arrays.asList(x.getLoggers()));
		getters.put("errorOverrides", x -> Arrays.asList(x.getErrorOverrides()));
		getters.put("communityDBSupportEnabled", Configuration::isCommunityDBSupportEnabled);
		getters.put("jdbcProperties", x -> x.getJdbcProperties() == null ? null : new TreeMap<>(x.getJdbcProperties()));
		getters.put("stream", Configuration::isStream);
		getters.put("batch", Configuration::isBatch);
		getters.put("outputQueryResults", Configuration::isOutputQueryResults);
		Map<String, String> result = new LinkedHashMap<>();
		getters.forEach((name, getter) -> result.put(name, Objects.toString(getter.apply(c))));
		return result;
	}
}
