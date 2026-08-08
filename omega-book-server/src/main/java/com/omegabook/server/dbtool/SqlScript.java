package com.omegabook.server.dbtool;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tách một file SQL cú pháp PostgreSQL thành từng câu lệnh (kết thúc bằng {@code ;}) để chạy qua JDBC. Hiểu đúng
 * {@code ;} nằm trong chuỗi {@code '...'} (cả {@code E'...'} có dấu \), tên {@code "..."}, chuỗi đô la
 * {@code $tag$...$tag$} và chú thích {@code --}, {@code /* *}{@code /} (lồng nhau). Không hiểu lệnh riêng của psql
 * ({@code \copy}, {@code \connect}...).
 */
final class SqlScript {

	/** Câu lệnh và dòng bắt đầu của nó trong file (để báo lỗi). */
	record Statement(int line, String sql) {

		/** Từ khoá đầu câu, viết hoa (ví dụ INSERT, COMMIT). */
		String firstWord() {
			Matcher m = FIRST_WORD.matcher(sql);
			return m.lookingAt() ? m.group().toUpperCase(Locale.ROOT) : "";
		}
	}

	/** Lệnh điều khiển giao dịch: file mẫu chạy trong MỘT giao dịch do lệnh quản lý nên không được có. */
	static final Set<String> TRANSACTION_CONTROL = Set.of("BEGIN", "START", "COMMIT", "END", "ROLLBACK", "ABORT");

	private static final Pattern FIRST_WORD = Pattern.compile("[A-Za-z_]+");
	private static final Pattern DOLLAR_TAG = Pattern.compile("\\$([A-Za-z_][A-Za-z_0-9]*)?\\$");

	private SqlScript() {
	}

	static List<Statement> split(String text) {
		List<Statement> statements = new ArrayList<>();
		int n = text.length();
		int line = 1;
		int start = -1; // vị trí kí tự có nghĩa đầu tiên của câu đang đọc
		int startLine = 0;
		int i = 0;
		while (i < n) {
			char c = text.charAt(i);
			char next = i + 1 < n ? text.charAt(i + 1) : '\0';
			if (c == '\n') {
				line++;
				i++;
				continue;
			}
			if (Character.isWhitespace(c)) {
				i++;
				continue;
			}
			if (c == '-' && next == '-') { // chú thích tới hết dòng
				while (i < n && text.charAt(i) != '\n') {
					i++;
				}
				continue;
			}
			if (c == '/' && next == '*') { // chú thích khối, có thể lồng
				int depth = 0;
				do {
					if (text.startsWith("/*", i)) {
						depth++;
						i += 2;
					} else if (text.startsWith("*/", i)) {
						depth--;
						i += 2;
					} else {
						if (text.charAt(i) == '\n') {
							line++;
						}
						i++;
					}
				} while (depth > 0 && i < n);
				continue;
			}
			if (c == ';') {
				if (start >= 0) {
					statements.add(new Statement(startLine, text.substring(start, i).strip()));
					start = -1;
				}
				i++;
				continue;
			}
			if (start < 0) {
				start = i;
				startLine = line;
			}
			if (c == '\'') {
				boolean escapes = i > 0 && (text.charAt(i - 1) == 'E' || text.charAt(i - 1) == 'e')
						&& (i < 2 || !isIdentifierChar(text.charAt(i - 2)));
				i++;
				while (i < n) {
					char s = text.charAt(i);
					if (s == '\n') {
						line++;
					}
					if (escapes && s == '\\') {
						if (i + 1 < n && text.charAt(i + 1) == '\n') {
							line++;
						}
						i += 2;
						continue;
					}
					if (s == '\'') {
						if (i + 1 < n && text.charAt(i + 1) == '\'') {
							i += 2;
							continue;
						}
						break;
					}
					i++;
				}
				i++;
				continue;
			}
			if (c == '"') {
				i++;
				while (i < n && !(text.charAt(i) == '"' && (i + 1 >= n || text.charAt(i + 1) != '"'))) {
					if (text.charAt(i) == '"') {
						i++; // "" bên trong tên
					} else if (text.charAt(i) == '\n') {
						line++;
					}
					i++;
				}
				i++;
				continue;
			}
			if (c == '$' && (i == 0 || !isIdentifierChar(text.charAt(i - 1)))) {
				Matcher m = DOLLAR_TAG.matcher(text).region(i, n);
				if (m.lookingAt()) {
					String tag = m.group();
					int end = text.indexOf(tag, m.end());
					int stop = end < 0 ? n : end + tag.length();
					for (int k = i; k < stop; k++) {
						if (text.charAt(k) == '\n') {
							line++;
						}
					}
					i = stop;
					continue;
				}
			}
			i++;
		}
		if (start >= 0) {
			statements.add(new Statement(startLine, text.substring(start).strip()));
		}
		return statements;
	}

	private static boolean isIdentifierChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_' || c == '$';
	}
}
