package com.omegabook.common.voucher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.voucher.VoucherCodes.InputCheck;

class VoucherCodesTest {

	/** Ví dụ trong tài liệu nghiệp vụ, với kí tự kiểm tra tính đúng ("K"). */
	private static final String EXAMPLE = "TET26K7QM8XPAK";
	/** Kí tự không thuộc bảng (dễ nhầm) và vài kí tự lạ. */
	private static final String OUTSIDE = "01ILO@#Đ";

	private static List<String> sampleCodes() {
		Random random = new Random(20261214L);
		List<String> codes = new ArrayList<>();
		for (String prefix : List.of("", "T", "TET", "TET26", "ZZZZZZ", "SP", "S", "2", "XMAS99")) {
			for (int i = 0; i < 40; i++) {
				codes.add(VoucherCodes.generate(prefix, random));
			}
		}
		codes.add(EXAMPLE);
		return codes;
	}

	@Test
	void alphabetHas31UnambiguousCharacters() {
		assertEquals(31, VoucherCodes.ALPHABET.length());
		assertEquals(31, VoucherCodes.ALPHABET.chars().distinct().count());
		for (char c : "01ILO".toCharArray()) {
			assertEquals(-1, VoucherCodes.value(c), "Kí tự dễ nhầm " + c);
		}
	}

	@Test
	void generatedCodesAreWellFormedAndHaveTheirPrefix() {
		Random random = new Random(1);
		for (String prefix : List.of("", "A", "TET26", "XMAS99", "tet")) {
			for (int i = 0; i < 200; i++) {
				String code = VoucherCodes.generate(prefix, random);
				assertTrue(code.startsWith(prefix.toUpperCase()), code);
				assertEquals(prefix.length() + 9, code.length(), code);
				assertTrue(VoucherCodes.isWellFormed(code), code);
				assertTrue(VoucherCodes.isPossibleCode(code), code);
				assertEquals(InputCheck.VALID, VoucherCodes.checkInput(code));
			}
		}
	}

	@Test
	void everySingleCharacterSubstitutionIsRejected() {
		int checked = 0;
		for (String code : sampleCodes()) {
			assertTrue(VoucherCodes.isWellFormed(code), code);
			for (int position = 0; position < code.length(); position++) {
				String replacements = VoucherCodes.ALPHABET + OUTSIDE;
				for (char replacement : replacements.toCharArray()) {
					if (replacement == code.charAt(position)) {
						continue;
					}
					String typo = code.substring(0, position) + replacement + code.substring(position + 1);
					assertFalse(VoucherCodes.isWellFormed(typo), code + " -> " + typo);
					checked++;
				}
			}
		}
		assertTrue(checked > 100_000, "đã kiểm tra " + checked);
	}

	@Test
	void everyAdjacentTranspositionIsRejected() {
		int checked = 0;
		for (String code : sampleCodes()) {
			for (int position = 0; position + 1 < code.length(); position++) {
				char first = code.charAt(position);
				char second = code.charAt(position + 1);
				if (first == second) {
					continue; // đổi chỗ hai kí tự giống nhau không phải là lỗi
				}
				String swapped = code.substring(0, position) + second + first + code.substring(position + 2);
				assertFalse(VoucherCodes.isWellFormed(swapped), code + " -> " + swapped);
				checked++;
			}
		}
		assertTrue(checked > 3_000, "đã kiểm tra " + checked);
	}

	@Test
	void everyLengthFromNineToFifteenDetectsAllTyposExhaustively() {
		// Với mỗi độ dài có thể có, kiểm tra hết các phép thay một kí tự trong bảng của một mã bất kì.
		Random random = new Random(7);
		for (int prefixLength = 0; prefixLength <= VoucherCodes.MAX_PREFIX_LENGTH; prefixLength++) {
			StringBuilder prefix = new StringBuilder();
			for (int i = 0; i < prefixLength; i++) {
				prefix.append(VoucherCodes.ALPHABET.charAt(8 + random.nextInt(23)));
			}
			String code = VoucherCodes.generate(prefix.toString(), random);
			for (int position = 0; position < code.length(); position++) {
				for (char replacement : VoucherCodes.ALPHABET.toCharArray()) {
					String typo = code.substring(0, position) + replacement + code.substring(position + 1);
					assertEquals(typo.equals(code), VoucherCodes.isWellFormed(typo), typo);
				}
			}
		}
	}

	@Test
	void checkCharacterFollowsTheDocumentedFormula() {
		String body = "TET26K7QM8XPA";
		int sum = 0;
		for (int i = 0; i < body.length(); i++) {
			sum += (i + 1) * VoucherCodes.ALPHABET.indexOf(body.charAt(i));
		}
		assertEquals(VoucherCodes.ALPHABET.charAt(sum % 31), VoucherCodes.checkChar(body));
		assertEquals('K', VoucherCodes.checkChar(body));
		assertThrows(IllegalArgumentException.class, () -> VoucherCodes.checkChar("ABC0"));
	}

	@Test
	void normalizeIgnoresCaseSpacesAndDashes() {
		assertEquals(EXAMPLE, VoucherCodes.normalize(" tet26-k7qm 8xpa-k "));
		assertEquals(EXAMPLE, VoucherCodes.normalize("TET26\u2013K7QM\u00a08XPA\tK"));
		assertEquals("AB@C", VoucherCodes.normalize("ab@c"));
		assertEquals("", VoucherCodes.normalize(" - "));
		assertNull(VoucherCodes.normalize(null));
		assertTrue(VoucherCodes.isWellFormed("tet26-k7qm-8xpa-k"));
	}

	@Test
	void formatShowsPrefixGroupsAndCheckCharacter() {
		assertEquals("TET26-K7QM-8XPA-K", VoucherCodes.format(EXAMPLE, VoucherCodeSource.GENERATED));
		assertEquals("TET26-K7QM-8XPA-K", VoucherCodes.format("tet26k7qm8xpak"));
		String noPrefix = "K7QM8XPA" + VoucherCodes.checkChar("K7QM8XPA");
		assertEquals("K7QM-8XPA-" + noPrefix.charAt(8), VoucherCodes.format(noPrefix, VoucherCodeSource.GENERATED));
		assertEquals("ABCD-EFGH-12", VoucherCodes.format("abcdefgh12", VoucherCodeSource.IMPORTED));
		assertEquals("SALE", VoucherCodes.format("SALE", VoucherCodeSource.IMPORTED));
		// Mã của đối tác không đúng dạng mã sinh tự động thì chia nhóm 4 dù ghi nguồn GENERATED.
		assertEquals("ABCD-EF", VoucherCodes.format("ABCDEF", VoucherCodeSource.GENERATED));
		assertNull(VoucherCodes.format(null));
	}

	@Test
	void maskKeepsPrefixAndLastCharactersOnly() {
		assertEquals("TET26-****-**PA-K", VoucherCodes.mask(EXAMPLE, VoucherCodeSource.GENERATED));
		String noPrefix = "K7QM8XPA" + VoucherCodes.checkChar("K7QM8XPA");
		assertEquals("****-**PA-" + noPrefix.charAt(8), VoucherCodes.mask(noPrefix, VoucherCodeSource.GENERATED));
		assertEquals("****-**GH-12", VoucherCodes.mask("ABCDEFGH12", VoucherCodeSource.IMPORTED));
		assertEquals("**LE", VoucherCodes.mask("SALE", VoucherCodeSource.IMPORTED));
		// Mã đã che không lộ quá nửa số kí tự ngẫu nhiên.
		for (String code : sampleCodes()) {
			String masked = VoucherCodes.mask(code, VoucherCodeSource.GENERATED);
			long hidden = masked.chars().filter(c -> c == '*').count();
			assertEquals(6, hidden, masked);
		}
	}

	@Test
	void generatedCodesNeverLookLikeProductIds() {
		Random random = new Random(3);
		for (String prefix : List.of("", "S", "SP")) {
			for (int i = 0; i < 5_000; i++) {
				String code = VoucherCodes.generate(prefix, random);
				assertFalse(VoucherCodes.startsWithProductPrefix(code), code);
			}
		}
	}

	@Test
	void generationUsesTheWholeAlphabet() {
		Random random = new Random(11);
		Set<Character> seen = new HashSet<>();
		for (int i = 0; i < 500; i++) {
			VoucherCodes.generate("", random).chars().forEach(c -> seen.add((char) c));
		}
		assertEquals(31, seen.size());
	}

	@Test
	void prefixRules() {
		assertNull(VoucherCodes.prefixProblem(null));
		assertNull(VoucherCodes.prefixProblem(""));
		assertNull(VoucherCodes.prefixProblem("tet26"));
		assertNull(VoucherCodes.prefixProblem("SP"));
		assertNull(VoucherCodes.prefixProblem("SPA"));
		assertNotNull(VoucherCodes.prefixProblem("SP2"));
		assertNotNull(VoucherCodes.prefixProblem("TOOLONG"));
		assertNotNull(VoucherCodes.prefixProblem("SALE")); // chữ L không thuộc bảng
		assertNotNull(VoucherCodes.prefixProblem("TET20")); // số 0 không thuộc bảng
		assertFalse(VoucherCodes.isValidPrefix("A B@"));
		assertThrows(IllegalArgumentException.class, () -> VoucherCodes.generate("SP9", new Random()));
	}

	@Test
	void importedCodesAcceptLettersAndDigitsOnly() {
		assertTrue(VoucherCodes.isImportable("SALE"));
		assertTrue(VoucherCodes.isImportable("FAHASA-2026-0001"));
		assertTrue(VoucherCodes.isImportable("abcd0123456789ILOxyz"));
		assertFalse(VoucherCodes.isImportable("ABC"));
		assertFalse(VoucherCodes.isImportable("A".repeat(21)));
		assertFalse(VoucherCodes.isImportable("ĐẶC BIỆT"));
		assertFalse(VoucherCodes.isImportable("AB@CD"));
		assertFalse(VoucherCodes.isImportable("SP1234"));
		assertFalse(VoucherCodes.isImportable(null));
		assertNull(VoucherCodes.importProblem("sp-abc"));
		assertNotNull(VoucherCodes.importProblem("SP-1234"));
		assertNotNull(VoucherCodes.importProblem(""));
		assertNotNull(VoucherCodes.importProblem("ab"));
		assertNotNull(VoucherCodes.importProblem("AB_CD"));
	}

	@Test
	void clientInputCheckBlocksOnlyImpossibleCodes() {
		assertEquals(InputCheck.EMPTY, VoucherCodes.checkInput("  "));
		assertEquals(InputCheck.EMPTY, VoucherCodes.checkInput(null));
		assertEquals(InputCheck.INVALID, VoucherCodes.checkInput("AB@CD"));
		assertEquals(InputCheck.INVALID, VoucherCodes.checkInput("ABC"));
		assertEquals(InputCheck.PRODUCT_CODE, VoucherCodes.checkInput("SP11020001"));
		assertEquals(InputCheck.VALID, VoucherCodes.checkInput("tet26-k7qm-8xpa-k"));
		// Mã của đối tác (có kí tự ngoài bảng 31 kí tự hoặc độ dài khác) không bị nghi gõ sai.
		assertEquals(InputCheck.VALID, VoucherCodes.checkInput("SALE50"));
		assertEquals(InputCheck.VALID, VoucherCodes.checkInput("FAHASA20260001"));
		// Trông như mã sinh tự động mà sai kí tự kiểm tra: chỉ cảnh báo, vẫn gửi server.
		InputCheck typo = VoucherCodes.checkInput("TET26-K7QM-8XPA-R");
		assertEquals(InputCheck.PROBABLY_MISTYPED, typo);
		assertTrue(typo.sendable());
		assertFalse(InputCheck.INVALID.sendable());
		assertFalse(InputCheck.PRODUCT_CODE.sendable());
		assertFalse(typo.message().isEmpty());
	}

	@Test
	void possibleCodeIsWhatTheServerAccepts() {
		assertTrue(VoucherCodes.isPossibleCode(EXAMPLE));
		assertTrue(VoucherCodes.isPossibleCode("tet26-k7qm-8xpa-r"));
		assertFalse(VoucherCodes.isPossibleCode("SP2" + "ABCDEFG"));
		assertFalse(VoucherCodes.isPossibleCode("ABCD!"));
		assertFalse(VoucherCodes.looksGenerated("ABCDEFGH")); // 8 kí tự: quá ngắn cho mã sinh tự động
		assertTrue(VoucherCodes.looksGenerated("ABCDEFGHJ"));
		assertFalse(VoucherCodes.looksGenerated("ABCDEFGHJKMNPQRS")); // 16 kí tự
	}
}
