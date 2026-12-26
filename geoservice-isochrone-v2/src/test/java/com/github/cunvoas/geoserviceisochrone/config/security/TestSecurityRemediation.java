package com.github.cunvoas.geoserviceisochrone.config.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import com.github.cunvoas.geoserviceisochrone.controller.geojson.CityController;
import com.github.cunvoas.geoserviceisochrone.extern.helper.EmailSender;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationClientCopernicus;
import com.github.cunvoas.geoserviceisochrone.repo.GeometryQueryHelper;
import com.github.cunvoas.geoserviceisochrone.service.admin.PasswordService;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.ParkExportCsv;
import com.github.cunvoas.geoserviceisochrone.service.export.dto.ParkExportLine;
import com.github.cunvoas.geoserviceisochrone.service.map.CityService;

class TestSecurityRemediation {

	@Test
	void geometryBoundsRejectsWraparoundAndAllowsValidSmallBox() {
		GeometryQueryHelper helper = new GeometryQueryHelper();
		assertNull(helper.getPolygonFromBounds(-90.0, -180.0, 270.0, 180.0));
		assertNull(helper.getPolygonFromBounds(41.0, -180.0, 41.4, 180.0));
		assertNull(helper.getPolygonFromBounds(Double.NaN, 3.0, 50.7, 3.1));
		assertNotNull(helper.getPolygonFromBounds(50.60, 3.00, 50.65, 3.10));
	}

	@Test
	void parkExportCsvNeutralizesFormulasAndQuotesDelimiters() throws Exception {
		ParkExportCsv csv = new ParkExportCsv();
		ParkExportLine line = new ParkExportLine();
		line.setIdRegion(32L);
		line.setCommune("Lille");
		line.setParkName("=HYPERLINK(\"https://example.invalid\",\"x\")");
		ParkExportLine line2 = new ParkExportLine();
		line2.setIdRegion(32L);
		line2.setCommune("Lille");
		line2.setParkName("Safe,Col\r\n=1+1");

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		csv.steam(out, List.of(line, line2));
		String result = out.toString(StandardCharsets.UTF_8);

		assertTrue(result.contains("'=HYPERLINK("));
		assertFalse(result.contains(",=HYPERLINK("));
		assertTrue(result.contains("\"Safe,Col\r\n=1+1\""));
	}

	@Test
	void emailSenderEscapesHtmlInTemplateValues() {
		EmailSender sender = new EmailSender();
		String rendered = sender.applyData("Bonjour @nom_prenom@", Map.of("@nom_prenom@", "<a href=\"x\">click</a>"));
		assertFalse(rendered.contains("<a href="));
		assertTrue(rendered.contains("&lt;a href=&quot;x&quot;&gt;click&lt;/a&gt;"));
	}

	@Test
	void passwordServiceGeneratesSafePassword() {
		PasswordService svc = new PasswordService();
		String pwd = svc.generatePassword(20);
		assertEquals(20, pwd.length());
		assertTrue(svc.isSafe(pwd));
	}

	@Test
	void copernicusFallbackWindowValuesAreNotSwapped() throws Exception {
		Field f1To = VegetationClientCopernicus.class.getDeclaredField("fallback1WindowTo");
		Field f2To = VegetationClientCopernicus.class.getDeclaredField("fallback2WindowTo");
		assertTrue(f1To.getAnnotation(Value.class).value().contains("fallback1.to"));
		assertTrue(f2To.getAnnotation(Value.class).value().contains("fallback2.to"));
	}

	@Test
	void cityNearRejectsUnboundedDistance() {
		CityService cityService = mock(CityService.class);
		CityController controller = new CityController(cityService);
		assertTrue(controller.getCityNear(48.85, 2.35, 100000.0).isEmpty());
		assertTrue(controller.getCityNear(95.0, 2.35, 500.0).isEmpty());
		verifyNoInteractions(cityService);
	}
}
