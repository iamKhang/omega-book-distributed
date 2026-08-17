package com.omegabook.fx.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.omegabook.fx.ui.Icons;

/** Tìm lệnh không cần gõ dấu. */
class CommandTest {

	private static final Command STOCK = new Command("Tồn kho", "Kho", Icons.HOME, () -> {
	});

	@Test
	void foldRemovesVietnameseMarks() {
		assertEquals("dang nhap khach hang", Command.fold("Đăng nhập  Khách hàng"));
		assertEquals("ton kho", Command.fold("TỒN KHO"));
	}

	@Test
	void everyWordMustMatchTitleOrGroup() {
		assertTrue(STOCK.matches("ton"));
		assertTrue(STOCK.matches("kho ton"));
		assertTrue(STOCK.matches(""));
		assertFalse(STOCK.matches("ton ban"));
	}
}
