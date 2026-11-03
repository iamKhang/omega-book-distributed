package com.omegabook.server.pettycash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.pettycash.PettyCashPolicyDto;
import com.omegabook.common.dto.pettycash.PettyCashRequest;
import com.omegabook.common.dto.pettycash.PettyCashSummaryDto;
import com.omegabook.common.dto.pettycash.VoidPettyCashRequest;
import com.omegabook.common.enums.PettyCashAction;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.IntegrationTest;

import jakarta.servlet.http.Cookie;

/**
 * Phiếu thu, phiếu chi quỹ tiền mặt (V17): hạn mức duyệt, duyệt tại quầy, không chi quá tiền trong két, tiền phải có
 * khi kết ca, huỷ, quyền, máy quầy web, PDF.
 */
class PettyCashIntegrationTest extends IntegrationTest {

	private static final String SEEDED_SESSION = "CATEST0001"; // ST001-Q1, đầu ca 1.000.000đ
	private static final String REGISTER_1 = "ST001-Q1";
	private static final String REGISTER_2 = "ST001-Q2";

	private String manager;
	private String staff;
	private String accountant;
	private String otherStaff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
		accountant = login(ACCOUNTANT);
		otherStaff = login(OTHER_STORE_STAFF);
	}

	// ---------------------------------------------------------------- helpers

	private static PettyCashRequest out(long amount, String registerId, Confirmation approver) {
		return new PettyCashRequest(PettyCashKind.CASH_OUT, PettyCashCategory.OFFICE_SUPPLIES, amount,
				"Mua giấy in hoá đơn", "Nhà sách Phương Nam", "HĐ 0012345", registerId, approver);
	}

	private static PettyCashRequest in(long amount, String registerId) {
		return new PettyCashRequest(PettyCashKind.CASH_IN, PettyCashCategory.FLOAT_TOP_UP, amount,
				"Bổ sung tiền lẻ", null, null, registerId, null);
	}

	private ResultActions create(String token, PettyCashRequest request) throws Exception {
		return postJson(token, ApiPaths.PETTY_CASH, request);
	}

	private PettyCashDto created(String token, PettyCashRequest request) throws Exception {
		return read(create(token, request).andExpect(status().isCreated()).andReturn(), PettyCashDto.class);
	}

	private CashSessionDto session(String token, String id) throws Exception {
		return read(getWith(token, ApiPaths.CASH_SESSIONS + "/{id}", id).andExpect(status().isOk()).andReturn(),
				CashSessionDto.class);
	}

	private static MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder request, String token,
			Cookie device) {
		request.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (device != null) {
			request.cookie(device);
		}
		return request;
	}

	private ResultActions webPost(String token, Cookie device, String path, Object body) throws Exception {
		return mvc.perform(web(post(path), token, device).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(body)));
	}

	private Cookie register(String registerId) throws Exception {
		MvcResult result = webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest(registerId, "Máy"))
				.andExpect(status().isCreated()).andReturn();
		return new Cookie(ApiHeaders.DEVICE_COOKIE,
				result.getResponse().getCookie(ApiHeaders.DEVICE_COOKIE).getValue());
	}

	private static String pdfText(byte[] pdf) throws Exception {
		assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		PdfReader reader = new PdfReader(pdf);
		try {
			PdfTextExtractor extractor = new PdfTextExtractor(reader);
			StringBuilder text = new StringBuilder();
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				text.append(extractor.getTextFromPage(page)).append('\n');
			}
			return text.toString().replaceAll("[ \\t\\u00a0\\u202f]+", " ").replaceAll("(?m)^ | $", "");
		} finally {
			reader.close();
		}
	}

	// ---------------------------------------------------------------- lập phiếu, hạn mức

	@Test
	void paymentWithinTheLimitIsDoneAtOnceAndAboveNeedsAnApprover() throws Exception {
		PettyCashPolicyDto policy = read(getWith(staff, ApiPaths.PETTY_CASH_POLICY).andExpect(status().isOk())
				.andReturn(), PettyCashPolicyDto.class);
		assertThat(policy.approvalLimit()).isEqualTo(500_000);
		assertThat(policy.canApprove()).isFalse();
		assertThat(policy.categories()).hasSize(PettyCashCategory.values().length)
				.anySatisfy(c -> assertThat(c.label()).isEqualTo("Mua văn phòng phẩm"));
		assertThat(read(getWith(manager, ApiPaths.PETTY_CASH_POLICY).andReturn(), PettyCashPolicyDto.class)
				.canApprove()).isTrue();

		PettyCashDto small = created(staff, out(500_000, REGISTER_1, null));
		assertThat(small.pettyCashId()).matches("PC\\d{8}\\d{4}");
		assertThat(small.status()).isEqualTo(PettyCashStatus.DONE);
		assertThat(small.sessionId()).isEqualTo(SEEDED_SESSION);
		assertThat(small.registerId()).isEqualTo(REGISTER_1);
		assertThat(small.storeId()).isEqualTo(STORE);
		assertThat(small.sessionOpen()).isTrue();
		assertThat(small.categoryLabel()).isEqualTo("Mua văn phòng phẩm");
		assertThat(small.counterparty()).isEqualTo("Nhà sách Phương Nam");
		assertThat(small.createdById()).isEqualTo(STAFF);
		assertThat(small.approvedById()).isNull();
		assertThat(small.events()).extracting(e -> e.action()).containsExactly(PettyCashAction.CREATED);

		// Vượt hạn mức, thu ngân không có quyền duyệt, không ai duyệt: từ chối.
		create(staff, out(500_001, REGISTER_1, null)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_APPROVAL_REQUIRED"))
				.andExpect(jsonPath("$.approvalLimit").value(500_000));
		// Người duyệt sai mật khẩu, không có quyền duyệt (kế toán), là chính mình, khác cửa hàng.
		create(staff, out(600_000, REGISTER_1, new Confirmation(MANAGER, "Sai123456")))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("CONFIRMATION_FAILED"));
		create(staff, out(600_000, REGISTER_1, new Confirmation(ACCOUNTANT, PASSWORD)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		create(staff, out(600_000, REGISTER_1, new Confirmation(STAFF, PASSWORD)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		create(staff, out(600_000, REGISTER_1, new Confirmation(OTHER_STORE_STAFF, PASSWORD)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));

		// Quản lí nhập mã, mật khẩu tại quầy.
		PettyCashDto approved = created(staff, out(300_000, REGISTER_1, null));
		assertThat(approved.approvedById()).isNull();
		assertThat(row("select count(*) n from PettyCash where sessionID = ?", SEEDED_SESSION)).containsEntry("n",
				2L);
		// Két: 1.000.000 − 500.000 − 300.000 = 200.000; chi tiếp 600.000 có duyệt nhưng két không đủ.
		create(staff, out(600_000, REGISTER_1, new Confirmation(MANAGER, PASSWORD)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_EXCEEDS_DRAWER"))
				// Thu ngân đếm mù: câu báo không lộ số tiền trong két.
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("200.000"))));
		// Phiếu thu làm két có thêm tiền, rồi chi được.
		PettyCashDto receipt = created(staff, in(1_000_000, REGISTER_1));
		assertThat(receipt.pettyCashId()).matches("PT\\d{8}\\d{4}");
		assertThat(receipt.kind()).isEqualTo(PettyCashKind.CASH_IN);
		PettyCashDto big = created(staff, out(600_000, REGISTER_1, new Confirmation(MANAGER, PASSWORD)));
		assertThat(big.approvedById()).isEqualTo(MANAGER);
		assertThat(big.approvedAt()).isNotNull();
		assertThat(big.events()).extracting(e -> e.action()).containsExactly(PettyCashAction.CREATED,
				PettyCashAction.APPROVED);
		assertThat(big.events().get(1).employeeId()).isEqualTo(MANAGER);

		// Quản lí có quyền duyệt thì tự duyệt, không cần nhập mật khẩu.
		PettyCashDto self = created(manager, out(550_000, REGISTER_1, null));
		assertThat(self.approvedById()).isEqualTo(MANAGER);
		// Két: 200.000 + 1.000.000 − 600.000 − 550.000 = 50.000: người có quyền xem quỹ thấy số tiền.
		create(manager, out(60_000, REGISTER_1, null)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_EXCEEDS_DRAWER"))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("50.000")));
		created(manager, out(50_000, REGISTER_1, null));
	}

	@Test
	void approvalLimitIsASystemSetting() throws Exception {
		putJson(manager, ApiPaths.ADMIN_SETTINGS,
				new SystemSettingsRequest(Map.of(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT, 1_000_000)))
				.andExpect(status().isForbidden());
		putJson(login(ADMIN), ApiPaths.ADMIN_SETTINGS,
				new SystemSettingsRequest(Map.of(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT, 800_000)))
				.andExpect(status().isOk());
		assertThat(read(getWith(staff, ApiPaths.PETTY_CASH_POLICY).andReturn(), PettyCashPolicyDto.class)
				.approvalLimit()).isEqualTo(800_000);
		assertThat(created(staff, out(800_000, REGISTER_1, null)).approvedById()).isNull();
		assertThat(row("select count(*) n from SystemSettingAudit where settingKey = ?",
				SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT.name())).containsEntry("n", 1L);
	}

	@Test
	void validatesTheRequest() throws Exception {
		create(staff, new PettyCashRequest(PettyCashKind.CASH_IN, PettyCashCategory.SHIPPING, 10_000L, "Ship", null,
				null, REGISTER_1, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.category").exists());
		create(staff, new PettyCashRequest(PettyCashKind.CASH_OUT, PettyCashCategory.SHIPPING, 0L, " ", null, null,
				REGISTER_1, null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.amount").exists())
				.andExpect(jsonPath("$.errors.reason").exists());
		// Máy quầy JavaFX, Swing phải chọn quầy.
		create(staff, out(10_000, null, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.registerId").exists());
		// Quầy chưa mở ca.
		create(staff, out(10_000, REGISTER_2, null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		// Quầy của cửa hàng khác (không phải cửa hàng gốc).
		create(staff, out(10_000, "ST002-Q1", null)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("OTHER_STORE"));
	}

	// ---------------------------------------------------------------- ca, kết ca, kết toán ngày

	@Test
	void slipsChangeTheExpectedCashAtClose() throws Exception {
		created(staff, out(120_000, REGISTER_1, null));
		created(staff, in(30_000, REGISTER_1));
		PettyCashDto mistaken = created(staff, out(70_000, REGISTER_1, null));
		read(postJson(manager, ApiPaths.PETTY_CASH + "/" + mistaken.pettyCashId() + ApiPaths.VOID,
				new VoidPettyCashRequest("Lập nhầm")).andExpect(status().isOk()).andReturn(), PettyCashDto.class);

		CashSessionDto open = session(manager, SEEDED_SESSION);
		assertThat(open.totals().pettyCashOut()).isEqualTo(120_000);
		assertThat(open.totals().pettyCashIn()).isEqualTo(30_000);
		// Thu ngân đếm mù không thấy tổng.
		assertThat(session(staff, SEEDED_SESSION).totals()).isNull();

		DayClosePreviewDto preview = read(getWith(manager, ApiPaths.DAY_CLOSES + ApiPaths.PREVIEW)
				.andExpect(status().isOk()).andReturn(), DayClosePreviewDto.class);
		assertThat(preview.totals().pettyCashOut()).isEqualTo(120_000);
		assertThat(preview.totals().pettyCashIn()).isEqualTo(30_000);

		// Kết ca từ máy quầy JavaFX (Bearer, không header web): tiền phải có do máy chủ tính.
		CashSessionDto closed = read(postJson(staff, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.CLOSE,
				new CloseCashSessionRequest(List.of(new CashCountLine(500_000, 1), new CashCountLine(200_000, 2),
						new CashCountLine(10_000, 1)), 0, null, new Confirmation(MANAGER, PASSWORD)))
				.andExpect(status().isOk()).andReturn(), CashSessionDto.class);
		// 1.000.000 − 120.000 + 30.000 (phiếu đã huỷ không tính).
		assertThat(closed.expected()).isEqualTo(910_000);
		assertThat(closed.variance()).isEqualTo(0);
		assertThat(closed.totals().pettyCashOut()).isEqualTo(120_000);
		assertThat(row("select expectedCash from CashSession where sessionID = ?", SEEDED_SESSION))
				.containsEntry("expectedCash", 910_000.0);

		// Ca đã kết: không lập, không huỷ phiếu nữa.
		create(staff, out(10_000, REGISTER_1, null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		PettyCashDto first = read(getWith(manager, ApiPaths.PETTY_CASH + "?sessionId={id}&kind=CASH_OUT&status=DONE",
				SEEDED_SESSION).andExpect(status().isOk()).andReturn(), PettyCashPage.class).content().get(0);
		assertThat(first.sessionOpen()).isFalse();
		postJson(manager, ApiPaths.PETTY_CASH + "/" + first.pettyCashId() + ApiPaths.VOID,
				new VoidPettyCashRequest("Muộn")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_NOT_VOIDABLE"));

		// PDF phiếu kết ca có dòng phiếu chi, phiếu thu.
		String slip = pdfText(getWith(manager, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.PDF)
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
		assertThat(slip).contains("Phiếu chi (ngoài bán hàng)", "-120.000 ₫", "Phiếu thu (ngoài bán hàng)", "30.000 ₫");
	}

	@Test
	void sessionWithoutSlipsKeepsTheOldFormula() throws Exception {
		CashSessionDto closed = read(postJson(staff, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.CLOSE,
				new CloseCashSessionRequest(List.of(new CashCountLine(500_000, 2)), 0, null,
						new Confirmation(MANAGER, PASSWORD))).andExpect(status().isOk()).andReturn(),
				CashSessionDto.class);
		assertThat(closed.expected()).isEqualTo(1_000_000);
		assertThat(closed.totals().pettyCashOut()).isZero();
		assertThat(closed.totals().pettyCashIn()).isZero();
	}

	// ---------------------------------------------------------------- huỷ

	@Test
	void voidRules() throws Exception {
		PettyCashDto slip = created(staff, out(100_000, REGISTER_1, null));
		String path = ApiPaths.PETTY_CASH + "/" + slip.pettyCashId() + ApiPaths.VOID;
		postJson(staff, path, new VoidPettyCashRequest("Lập nhầm")).andExpect(status().isForbidden());
		postJson(manager, path, new VoidPettyCashRequest(" ")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.reason").exists());
		PettyCashDto voided = read(postJson(manager, path, new VoidPettyCashRequest("Lập nhầm"))
				.andExpect(status().isOk()).andReturn(), PettyCashDto.class);
		assertThat(voided.status()).isEqualTo(PettyCashStatus.VOIDED);
		assertThat(voided.voidedById()).isEqualTo(MANAGER);
		assertThat(voided.voidReason()).isEqualTo("Lập nhầm");
		assertThat(voided.events()).extracting(e -> e.action()).containsExactly(PettyCashAction.CREATED,
				PettyCashAction.VOIDED);
		postJson(manager, path, new VoidPettyCashRequest("Lần hai")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_NOT_VOIDABLE"));
		postJson(manager, ApiPaths.PETTY_CASH + "/PC000/void", new VoidPettyCashRequest("x"))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PETTY_CASH_NOT_FOUND"));

		// Huỷ phiếu thu khi tiền đã chi hết: két sẽ âm, không huỷ được.
		PettyCashDto receipt = created(staff, in(500_000, REGISTER_1));
		created(manager, out(1_400_000, REGISTER_1, null));
		postJson(manager, ApiPaths.PETTY_CASH + "/" + receipt.pettyCashId() + ApiPaths.VOID,
				new VoidPettyCashRequest("Thu nhầm")).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PETTY_CASH_EXCEEDS_DRAWER"));
	}

	// ---------------------------------------------------------------- quyền, danh sách, PDF

	@Test
	void permissionsListSummaryAndPdf() throws Exception {
		PettyCashDto slip = created(staff, out(250_000, REGISTER_1, null));
		created(staff, in(40_000, REGISTER_1));
		PettyCashDto voided = created(staff, out(10_000, REGISTER_1, null));
		postJson(manager, ApiPaths.PETTY_CASH + "/" + voided.pettyCashId() + ApiPaths.VOID,
				new VoidPettyCashRequest("Lập nhầm")).andExpect(status().isOk());

		// Kế toán: xem được (toàn chuỗi), không lập được.
		create(accountant, out(10_000, REGISTER_1, null)).andExpect(status().isForbidden());
		getWith(accountant, ApiPaths.PETTY_CASH + "/{id}", slip.pettyCashId()).andExpect(status().isOk());
		// Nhân viên cửa hàng khác: không xem được phiếu của ST001.
		getWith(otherStaff, ApiPaths.PETTY_CASH + "/{id}", slip.pettyCashId()).andExpect(status().isForbidden());
		getWith(otherStaff, ApiPaths.PETTY_CASH + "?storeId=" + STORE).andExpect(status().isForbidden());
		assertThat(read(getWith(otherStaff, ApiPaths.PETTY_CASH).andExpect(status().isOk()).andReturn(),
				PettyCashPage.class).content()).isEmpty();
		getWith(otherStaff, ApiPaths.PETTY_CASH + "/{id}/pdf", slip.pettyCashId()).andExpect(status().isForbidden());

		PettyCashPage page = read(getWith(accountant, ApiPaths.PETTY_CASH + "?storeId=" + STORE)
				.andExpect(status().isOk()).andReturn(), PettyCashPage.class);
		assertThat(page.content()).hasSize(3);
		assertThat(page.content().get(0).events()).isEmpty();
		assertThat(read(getWith(accountant, ApiPaths.PETTY_CASH + "?kind=CASH_IN").andReturn(), PettyCashPage.class)
				.content()).singleElement().satisfies(p -> assertThat(p.amount()).isEqualTo(40_000));
		assertThat(read(getWith(accountant, ApiPaths.PETTY_CASH + "?q=phương nam&status=DONE").andReturn(),
				PettyCashPage.class).content()).extracting(PettyCashDto::pettyCashId).containsExactly(slip.pettyCashId());
		getWith(accountant, ApiPaths.PETTY_CASH + "?from=2026-12-10&to=2026-12-01").andExpect(status().isBadRequest());

		PettyCashSummaryDto summary = read(getWith(manager, ApiPaths.PETTY_CASH_SUMMARY + "?storeId=" + STORE)
				.andExpect(status().isOk()).andReturn(), PettyCashSummaryDto.class);
		assertThat(summary).isEqualTo(new PettyCashSummaryDto(1, 250_000, 1, 40_000, 1));

		MvcResult pdf = getWith(staff, ApiPaths.PETTY_CASH + "/{id}/pdf", slip.pettyCashId())
				.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
				.andReturn();
		String text = pdfText(pdf.getResponse().getContentAsByteArray());
		assertThat(text).contains("PHIẾU CHI", "Số: " + slip.pettyCashId(), "Họ tên người nhận tiền:",
				"Nhà sách Phương Nam", "Lí do chi:", "Mua giấy in hoá đơn", "250.000 ₫",
				"Hai trăm năm mươi nghìn đồng", "Người lập phiếu", "Người nhận tiền", "Quản lí");
		assertThat(pdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains(slip.pettyCashId() + ".pdf");
	}

	// ---------------------------------------------------------------- máy quầy web

	@Test
	void webTakesTheRegisterFromTheDevice() throws Exception {
		// Chưa đăng kí máy: không lập được từ web, dù gửi quầy đang mở ca.
		webPost(staff, null, ApiPaths.PETTY_CASH, out(10_000, REGISTER_1, null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
		Cookie q2 = register(REGISTER_2);
		// Quầy của máy chưa mở ca: không rơi vào ca của Quầy 1.
		webPost(staff, q2, ApiPaths.PETTY_CASH, out(10_000, null, null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		webPost(staff, q2, ApiPaths.PETTY_CASH, out(10_000, REGISTER_1, null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));

		MvcResult opened = webPost(staff, q2, ApiPaths.CASH_SESSIONS,
				new OpenCashSessionRequest(null, List.of(new CashCountLine(500_000, 1)), null))
				.andExpect(status().isCreated()).andReturn();
		String session = json.readTree(opened.getResponse().getContentAsByteArray()).path("sessionId").asString();
		PettyCashDto slip = read(webPost(staff, q2, ApiPaths.PETTY_CASH, out(20_000, null, null))
				.andExpect(status().isCreated()).andReturn(), PettyCashDto.class);
		assertThat(slip.sessionId()).isEqualTo(session);
		assertThat(slip.registerId()).isEqualTo(REGISTER_2);
		assertThat(row("select deviceID from PettyCash where pettyCashID = ?", slip.pettyCashId()).get("deviceID"))
				.isNotNull();

		// Máy bị thu hồi.
		long id = jdbc.queryForObject("select deviceID from RegisterDevice where registerID = ?", Long.class,
				REGISTER_2);
		webPost(manager, null, ApiPaths.DEVICES + "/" + id + ApiPaths.REVOKE, Map.of()).andExpect(status().isOk());
		webPost(staff, q2, ApiPaths.PETTY_CASH, out(20_000, null, null)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_REVOKED"));
		// Xem danh sách từ web không cần máy.
		mvc.perform(web(get(ApiPaths.PETTY_CASH + "?sessionId=" + session), staff, null)).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].pettyCashId").value(slip.pettyCashId()));
	}

	/** Trang kết quả (PageResponse là record generic, đọc qua lớp này). */
	record PettyCashPage(List<PettyCashDto> content, int page, int size, long totalElements, int totalPages) {
	}
}
