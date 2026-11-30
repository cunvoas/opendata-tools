package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.github.cunvoas.geoserviceisochrone.model.Coordinate;

class TestClientIsoChrone {
	
	private IsoChroneClientService testedApiV2 = new ClientIsoChroneApiV2(RestClient.create());

	@Test
	@Disabled("appel réseau réel à l'API IGN : dépend de la disponibilité externe")
	void testApiV2GetIsoChrone() {
		
		Coordinate coord = new Coordinate(3.0144703388214116,50.63679884038829);
		String resp = testedApiV2.getIsoChrone(coord, "300");
		assertNotNull(resp, "not null");
		
		System.out.println(resp);
	}

}
