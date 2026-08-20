package com.omegabook.fx.screens.catalog.suppliers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Kiểm tra dữ liệu nhà cung cấp (chiết khấu, số ngày nợ, liên hệ) giống bản Swing. */
class SupplierRulesTest {

	@Test
	void discountAndPaymentTerm() {
		assertNull(SupplierForm.discountError(""));
		assertNull(SupplierForm.discountError("30"));
		assertNull(SupplierForm.discountError("12,5"));
		assertEquals("Chiết khấu phải là số từ 0 đến 100", SupplierForm.discountError("101"));
		assertEquals("Chiết khấu phải là số từ 0 đến 100", SupplierForm.discountError("-1"));
		assertEquals("Chiết khấu phải là số từ 0 đến 100", SupplierForm.discountError("ba mươi"));
		assertNull(SupplierForm.termError("30"));
		assertEquals("Số ngày nợ phải là số nguyên", SupplierForm.termError("7.5"));
		assertEquals("Số ngày nợ từ 0 đến 365", SupplierForm.termError("400"));
		assertEquals("30%", SuppliersView.percent(30));
		assertEquals("12.5%", SuppliersView.percent(12.5));
		assertEquals("—", SuppliersView.percent(0));
	}

	@Test
	void contactPatterns() {
		assertTrue(SupplierForm.matches(SupplierForm.PHONE, ""), "bỏ trống được");
		assertTrue(SupplierForm.matches(SupplierForm.PHONE, "028 3822 1234"));
		assertFalse(SupplierForm.matches(SupplierForm.PHONE, "12ab"));
		assertTrue(SupplierForm.matches(SupplierForm.EMAIL, "nxb@tre.vn"));
		assertFalse(SupplierForm.matches(SupplierForm.EMAIL, "nxb@"));
		assertTrue(SupplierForm.matches(SupplierForm.TAX_CODE, "0301234567"));
		assertTrue(SupplierForm.matches(SupplierForm.TAX_CODE, "0301234567-001"));
		assertTrue(SupplierForm.matches(SupplierForm.TAX_CODE, "030123456789"));
		assertFalse(SupplierForm.matches(SupplierForm.TAX_CODE, "12345"));
	}
}
