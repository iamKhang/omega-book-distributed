package com.omegabook.server.payments.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/**
 * Chữ kí payOS. Giá trị mong đợi sinh bằng Go {@code encoding/json} theo đúng thuật toán của thư viện payos-lib-golang
 * ({@code SortObjByKey}, {@code CreateSignatureOfPaymentRequest}); khoá thử, không phải khoá thật.
 */
class PayOsSignatureTest {

	private static final String KEY = "test-checksum-key-not-real";
	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void webhookDataSortedWithNullsAsEmpty() {
		String data = """
				{"orderCode":123,"amount":3000,"description":"VQRIO123","accountNumber":"12345678",
				"reference":"TF230204212323","transactionDateTime":"2023-02-04 18:25:00","currency":"VND",
				"paymentLinkId":"124c33293c43417ab7879e14c8d9eb18","code":"00","desc":"Thành công",
				"counterAccountBankId":"","counterAccountBankName":"","counterAccountName":null,
				"counterAccountNumber":null,"virtualAccountName":"","virtualAccountNumber":""}""";
		assertThat(PayOsSignature.sortedData(json.readTree(data))).isEqualTo("accountNumber=12345678&amount=3000"
				+ "&code=00&counterAccountBankId=&counterAccountBankName=&counterAccountName=&counterAccountNumber="
				+ "&currency=VND&desc=Thành công&description=VQRIO123&orderCode=123"
				+ "&paymentLinkId=124c33293c43417ab7879e14c8d9eb18&reference=TF230204212323"
				+ "&transactionDateTime=2023-02-04 18:25:00&virtualAccountName=&virtualAccountNumber=");
		assertThat(PayOsSignature.sign(KEY, json.readTree(data)))
				.isEqualTo("a9eee830ee5e5cd7b0f908cb02a463abf52a17bd6a65a3f5dac60fd6d49299db");
	}

	@Test
	void nestedArraysUseGoJson() {
		String data = """
				{"id":"abc","orderCode":1700000000000123,"amount":20000,"amountPaid":20000,"status":"PAID",
				"transactions":[{"reference":"FT1","amount":20000,"description":"OB TT<1>&x",
				"counterAccountName":"NGUYEN VAN A"}],"canceledAt":null,"flag":true,"rate":1.5}""";
		assertThat(PayOsSignature.sortedData(json.readTree(data))).isEqualTo("amount=20000&amountPaid=20000"
				+ "&canceledAt=&flag=true&id=abc&orderCode=1700000000000123&rate=1.5&status=PAID&transactions="
				+ "[{\"amount\":20000,\"counterAccountName\":\"NGUYEN VAN A\","
				+ "\"description\":\"OB TT\\u003c1\\u003e\\u0026x\",\"reference\":\"FT1\"}]");
		assertThat(PayOsSignature.sign(KEY, json.readTree(data)))
				.isEqualTo("a7958983dbb3b6e2fa56adff57049ecddca7774d0135cd60a3dd25a0cb00ad66");
	}

	@Test
	void paymentRequestSignature() {
		assertThat(PayOsSignature.paymentRequest(KEY, 20000, "http://localhost/r", "OB TT221220260001",
				1700000000000123L, "http://localhost/r"))
				.isEqualTo("5f4e5abb4294c2f87a2cea87daf4006817b189cd04f5c92d9f2bc74333583464");
	}

	@Test
	void hmacComparisonIsCaseInsensitiveAndRejectsNull() {
		String sig = Hmac.sha256Hex(KEY, "x");
		assertThat(Hmac.matches(sig, sig.toUpperCase())).isTrue();
		assertThat(Hmac.matches(sig, null)).isFalse();
		assertThat(Hmac.matches(sig, sig.substring(1))).isFalse();
	}

	@Test
	void momoIpnRawSignature() {
		// Chuỗi kí của IPN MoMo (thứ tự khoá theo tài liệu MoMo), giá trị mong đợi tính bằng Python hmac.
		String raw = "accessKey=test-access&amount=50000&extraData=&message=Thành công.&orderId=OB1700000000000123"
				+ "&orderInfo=OB TT221220260001&orderType=momo_wallet&partnerCode=MOMOTEST&payType=qr"
				+ "&requestId=req-1&responseTime=1700000000000&resultCode=0&transId=4088878653";
		assertThat(Hmac.sha256Hex("test-secret-not-real", raw))
				.isEqualTo("60da9f94150e3523c1f44871eaf2e1d579c8a0a6e35b8b1a2be4f9a24947dfd9");
	}

	@Test
	void sanitizerMasksSecrets() {
		var cleaned = Sanitizer.clean(java.util.Map.of("signature", "abc", "accessKey", "k", "amount", 1,
				"nested", java.util.Map.of("secretKey", "s", "ok", "v")));
		assertThat(cleaned).containsEntry("signature", "***").containsEntry("accessKey", "***")
				.containsEntry("amount", 1);
		assertThat(cleaned.get("nested").toString()).contains("secretKey=***").contains("ok=v");
	}
}
