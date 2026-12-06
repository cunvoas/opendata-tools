package com.github.cunvoas.geoserviceisochrone.service.compute;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.cunvoas.geoserviceisochrone.config.property.FeatureFlippingProperties;
import com.sun.net.httpserver.HttpServer;

class TestCpuTemperatureService {

	private HttpServer server;
	private String metricsBody;
	private int port;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		port = server.getAddress().getPort();
		server.createContext("/metrics", exchange -> {
			byte[] body = metricsBody.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream os = exchange.getResponseBody()) {
				os.write(body);
			}
		});
		server.start();
	}

	@AfterEach
	void stopServer() {
		if (server != null) {
			server.stop(0);
		}
	}

	private CpuTemperatureService service(double threshold) {
		FeatureFlippingProperties props = new FeatureFlippingProperties();
		props.setCpuMetricsUrl("http://127.0.0.1:" + port + "/metrics");
		props.setCpuMetricsTimeoutMs(2000);
		props.setCpuTempThreshold(threshold);
		return new CpuTemperatureService(props);
	}

	@Test
	void overheated_when_metric_exceeds_threshold() {
		metricsBody = "{\"cpu_temperature\": 82.5, \"ram\": {\"total_kb\": 1}}";

		assertTrue(service(75d).isCpuOverheated());
	}

	@Test
	void nominal_when_metric_is_below_threshold() {
		metricsBody = "{\"cpu_temperature\": 60.0, \"advice\": null}";

		assertFalse(service(75d).isCpuOverheated());
	}

	@Test
	void returns_false_when_metric_is_null() {
		metricsBody = "{\"cpu_temperature\": null}";

		assertFalse(service(75d).isCpuOverheated());
	}

	@Test
	void returns_false_when_metric_is_absent() {
		metricsBody = "{\"ambient_temperature\": 99}";

		assertFalse(service(75d).isCpuOverheated());
	}

	@Test
	void returns_false_when_body_is_not_json() {
		metricsBody = "cpu_temperature 99";

		assertFalse(service(75d).isCpuOverheated());
	}

	@Test
	void returns_false_when_endpoint_is_unreachable() {
		FeatureFlippingProperties props = new FeatureFlippingProperties();
		props.setCpuMetricsUrl("http://127.0.0.1:1/metrics");
		props.setCpuMetricsTimeoutMs(200);
		props.setCpuTempThreshold(75d);

		assertFalse(new CpuTemperatureService(props).isCpuOverheated());
	}
}
