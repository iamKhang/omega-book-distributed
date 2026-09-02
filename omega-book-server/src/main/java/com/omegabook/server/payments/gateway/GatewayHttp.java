package com.omegabook.server.payments.gateway;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/** Gọi HTTP JSON tới cổng, có thời gian chờ. Không bao giờ ghi header (có khoá) ra nhật ký. */
public class GatewayHttp {

	private final HttpClient client;
	private final Duration requestTimeout;

	public GatewayHttp(Duration connectTimeout, Duration requestTimeout) {
		this.client = HttpClient.newBuilder().connectTimeout(connectTimeout)
				.followRedirects(HttpClient.Redirect.NEVER).build();
		this.requestTimeout = requestTimeout;
	}

	public record Response(int status, String body) {
	}

	/**
	 * @param method {@code GET} hoặc {@code POST}
	 * @param body   JSON ({@code null} với GET)
	 * @throws GatewayException {@code uncertain} khi mất kết nối, hết thời gian chờ
	 */
	public Response send(String method, String url, Map<String, String> headers, String body) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(requestTimeout)
				.header("Accept", "application/json");
		headers.forEach(builder::header);
		if (body == null) {
			builder.method(method, HttpRequest.BodyPublishers.noBody());
		} else {
			builder.header("Content-Type", "application/json; charset=UTF-8");
			builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
		}
		try {
			HttpResponse<String> response = client.send(builder.build(),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			return new Response(response.statusCode(), response.body());
		} catch (HttpTimeoutException e) {
			throw new GatewayException("Cổng thanh toán không trả lời kịp", true, "TIMEOUT");
		} catch (IOException e) {
			throw new GatewayException("Không kết nối được cổng thanh toán", true, "IO_ERROR");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new GatewayException("Bị ngắt khi gọi cổng thanh toán", true, "INTERRUPTED");
		}
	}
}
