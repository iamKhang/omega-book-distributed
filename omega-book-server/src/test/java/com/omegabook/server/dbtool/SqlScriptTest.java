package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SqlScriptTest {

	@Test
	void splitsOnSemicolonsOutsideStringsAndComments() {
		String script = """
				-- chú thích; có dấu chấm phẩy
				INSERT INTO Store (storeID, name) VALUES ('ST001', 'OmegaBook; Nguyễn Văn Bảo');
				/* khối; /* lồng; */ vẫn là chú thích; */
				INSERT INTO Store (storeID, name) VALUES ('ST002', 'L''Amour; ''ngoặc''');
				UPDATE Store SET address = E'a\\';b' WHERE storeID = 'ST001'; SELECT $$x;y$$, $tag$p;q$tag$;
				INSERT INTO "Store" ("storeID") VALUES ('ST003')""";
		List<SqlScript.Statement> statements = SqlScript.split(script);

		assertThat(statements).extracting(SqlScript.Statement::sql).containsExactly(
				"INSERT INTO Store (storeID, name) VALUES ('ST001', 'OmegaBook; Nguyễn Văn Bảo')",
				"INSERT INTO Store (storeID, name) VALUES ('ST002', 'L''Amour; ''ngoặc''')",
				"UPDATE Store SET address = E'a\\';b' WHERE storeID = 'ST001'", "SELECT $$x;y$$, $tag$p;q$tag$",
				"INSERT INTO \"Store\" (\"storeID\") VALUES ('ST003')");
		assertThat(statements).extracting(SqlScript.Statement::line).containsExactly(2, 4, 5, 5, 6);
		assertThat(statements).extracting(SqlScript.Statement::firstWord).containsExactly("INSERT", "INSERT", "UPDATE",
				"SELECT", "INSERT");
	}

	@Test
	void backslashIsLiteralInStandardStrings() {
		// '\x89...' là chuỗi bytea dạng hex: dấu \ không thoát dấu ' kế tiếp.
		List<SqlScript.Statement> statements = SqlScript.split("INSERT INTO P (image) VALUES ('\\x89504e47\\');\nSELECT 1;");
		assertThat(statements).extracting(SqlScript.Statement::sql)
				.containsExactly("INSERT INTO P (image) VALUES ('\\x89504e47\\')", "SELECT 1");
	}

	@Test
	void lineNumbersCountNewlinesInsideStrings() {
		List<SqlScript.Statement> statements = SqlScript.split("SELECT 'a\nb\nc';\n\nSELECT 2;");
		assertThat(statements).extracting(SqlScript.Statement::line).containsExactly(1, 5);
	}

	@Test
	void emptyAndCommentOnlyScriptsHaveNoStatements() {
		assertThat(SqlScript.split("")).isEmpty();
		assertThat(SqlScript.split("-- chỉ có chú thích\n/* và khối */\n;;\n")).isEmpty();
	}

	@Test
	void identifierEndingWithEIsNotAnEscapeString() {
		// "type" kết thúc bằng e: 'a\' là chuỗi thường, kết thúc ngay sau dấu \.
		List<SqlScript.Statement> statements = SqlScript.split("SELECT type'a\\';SELECT 2;");
		assertThat(statements).hasSize(2);
	}
}
