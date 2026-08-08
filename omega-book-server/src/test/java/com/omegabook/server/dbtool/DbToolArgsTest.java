package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class DbToolArgsTest {

	private static final String SOURCE = "--source-url=jdbc:sqlserver://cu:1433;databaseName=OmegaBook2";

	@Test
	void onlyTheTwoCommandWordsBypassSpring() {
		assertThat(DbToolArgs.isCommand(new String[] { "db-transfer" })).isTrue();
		assertThat(DbToolArgs.isCommand(new String[] { "db-load-sample", "x.sql" })).isTrue();
		// Tham số thường của server (Spring) vẫn khởi động server như cũ.
		assertThat(DbToolArgs.isCommand(new String[] {})).isFalse();
		assertThat(DbToolArgs.isCommand(null)).isFalse();
		assertThat(DbToolArgs.isCommand(new String[] { "--server.port=9090" })).isFalse();
		assertThat(DbToolArgs.isCommand(new String[] { "--spring.profiles.active=dev", "db-transfer" })).isFalse();
		assertThat(DbToolArgs.isCommand(new String[] { "DB-TRANSFER" })).isFalse();
	}

	@Test
	void parsesTransferWithOverrides() {
		DbToolArgs args = DbToolArgs.parse(new String[] { "db-transfer", SOURCE, "--source-user=sa",
				"--target-url=jdbc:postgresql://moi:5432/omegabook", "--TARGET-USER=omega" });
		assertThat(args.command()).isEqualTo(DbToolArgs.Command.TRANSFER);
		assertThat(args.sourceUrl()).isEqualTo("jdbc:sqlserver://cu:1433;databaseName=OmegaBook2");
		assertThat(args.sourceUser()).isEqualTo("sa");
		assertThat(args.targetUrl()).isEqualTo("jdbc:postgresql://moi:5432/omegabook");
		assertThat(args.targetUser()).isEqualTo("omega");
		assertThat(args.sampleFile()).isNull();
		assertThat(args.help()).isFalse();
	}

	@Test
	void valueMayContainEqualsSigns() {
		DbToolArgs args = DbToolArgs.parse(new String[] { "db-transfer",
				"--source-url=jdbc:sqlserver://cu;databaseName=A;encrypt=true", "--source-user=sa" });
		assertThat(args.sourceUrl()).isEqualTo("jdbc:sqlserver://cu;databaseName=A;encrypt=true");
	}

	@Test
	void targetDefaultsComeFromTheEnvironmentLater() {
		DbToolArgs args = DbToolArgs.parse(new String[] { "db-transfer", SOURCE, "--source-user=sa" });
		assertThat(args.targetUrl()).isNull();
		assertThat(args.targetUser()).isNull();
	}

	@Test
	void integratedLoginNeedsNoSourceUser() {
		DbToolArgs args = DbToolArgs.parse(
				new String[] { "db-transfer", "--source-url=jdbc:sqlserver://cu;databaseName=A;integratedSecurity=true" });
		assertThat(args.sourceUser()).isNull();
	}

	@Test
	void transferNeedsASqlServerSourceAndUser() {
		assertUsage(new String[] { "db-transfer" }, "Thiếu --source-url");
		assertUsage(new String[] { "db-transfer", "--source-url=jdbc:postgresql://cu/db", "--source-user=sa" },
				"jdbc:sqlserver:");
		assertUsage(new String[] { "db-transfer", SOURCE }, "Thiếu --source-user");
	}

	@Test
	void passwordsAreNeverAcceptedOnTheCommandLine() {
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=sa", "--source-password=bi-mat" },
				"OMEGA_SOURCE_DB_PASSWORD");
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=sa", "--target-password=bi-mat" },
				"OMEGA_DB_PASSWORD");
		assertUsage(new String[] { "db-transfer", SOURCE + ";password=bi-mat", "--source-user=sa" }, "password=");
		assertUsage(new String[] { "db-load-sample", "mau.sql", "--target-url=jdbc:postgresql://h/db?password=x" },
				"password=");
	}

	@Test
	void rejectsUnknownDuplicateEmptyAndPositionalOptions() {
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=sa", "--batch=100" }, "--batch");
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=sa", "--source-user=khac" }, "hai lần");
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=" }, "cần giá trị");
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user" }, "cần giá trị");
		assertUsage(new String[] { "db-transfer", SOURCE, "--source-user=sa", "thua.sql" }, "không nhận tham số");
		// Tuỳ chọn của db-transfer không dùng cho db-load-sample.
		assertUsage(new String[] { "db-load-sample", "mau.sql", SOURCE }, "--source-url");
	}

	@Test
	void loadSampleNeedsExactlyOneFile() {
		DbToolArgs args = DbToolArgs.parse(new String[] { "db-load-sample", "omega-book-client/resources/script/data.sql",
				"--target-user=dev" });
		assertThat(args.command()).isEqualTo(DbToolArgs.Command.LOAD_SAMPLE);
		assertThat(args.sampleFile()).isEqualTo(Path.of("omega-book-client/resources/script/data.sql"));
		assertThat(args.targetUser()).isEqualTo("dev");
		assertUsage(new String[] { "db-load-sample" }, "đúng một đường dẫn");
		assertUsage(new String[] { "db-load-sample", "a.sql", "b.sql" }, "đúng một đường dẫn");
	}

	@Test
	void helpSkipsTheOtherChecks() {
		assertThat(DbToolArgs.parse(new String[] { "db-transfer", "--help" }).help()).isTrue();
		assertThat(DbToolArgs.parse(new String[] { "db-load-sample", "-h" }).help()).isTrue();
	}

	private static void assertUsage(String[] args, String messagePart) {
		assertThatThrownBy(() -> DbToolArgs.parse(args)).isInstanceOf(DbToolException.Usage.class)
				.hasMessageContaining(messagePart);
	}
}
