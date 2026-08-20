package com.omegabook.fx.screens.catalog.customers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.export.ExcelTable;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.fx.ui.Tone;

/** Kiểm tra số điện thoại, ngày sinh, hạng và bảng xuất Excel của khách hàng. */
class CustomerRulesTest {

	@Test
	void phoneAndBirthday() {
		assertEquals("Chưa nhập số điện thoại", CustomerForm.phoneError("  "));
		assertEquals(CustomerRequest.PHONE_MESSAGE, CustomerForm.phoneError("0123"));
		assertEquals(CustomerRequest.PHONE_MESSAGE, CustomerForm.phoneError("0101234567"), "đầu số 01 không hợp lệ");
		assertNull(CustomerForm.phoneError("0901 234 567"));
		LocalDate today = LocalDate.of(2026, 12, 15);
		assertEquals("Chưa chọn ngày sinh của khách hàng", CustomerForm.birthdayError(null, today));
		assertEquals("Ngày sinh không được sau ngày hiện tại", CustomerForm.birthdayError(today.plusDays(1), today));
		assertNull(CustomerForm.birthdayError(today, today));
		assertEquals("20/05/1995 · 31 tuổi", CustomersView.birthday(LocalDate.of(1995, 5, 20), today));
	}

	@Test
	void rankProgress() {
		assertEquals(CustomerRank.SILVER, CustomersView.nextRank(CustomerRank.NOTHING));
		assertNull(CustomersView.nextRank(CustomerRank.DIAMOND));
		assertEquals("Còn " + com.omegabook.client.format.Formats.number(8500) + " điểm để lên hạng "
				+ CustomerRank.GOLD.displayName(), CustomersView.toNextRank(1500, CustomerRank.GOLD));
		assertEquals(Tone.ACCENT, CustomersView.tone(CustomerRank.DIAMOND));
	}

	@Test
	void excelTableHasTheSwingColumns() {
		ExcelTable table = CustomersView.excelTable(List.of(new CustomerDto("KH0001", "Bình", "0901234567", 1500,
				CustomerRank.SILVER, false, Gender.FEMALE, LocalDate.of(1995, 5, 20), "Quận 1")));
		assertEquals(List.of("Mã khách hàng", "Tên", "Điểm tích lũy", "Giới tính", "Ngày sinh", "Số điện thoại",
				"Hạng", "Địa chỉ"), table.columns());
		assertEquals("KH0001", table.rows().get(0).get(0));
		assertEquals(Gender.FEMALE.displayName(), table.rows().get(0).get(3));
	}
}
