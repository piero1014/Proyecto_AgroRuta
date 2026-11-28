package site.clikplus.App_AgroRuta.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * Escenario de demostracion del Sprint 3 (H2 modo PostgreSQL + migraciones V1..V3): participantes, oferta con
 * lotes, demanda, consulta, cotizacion, contraoferta, aceptacion, acuerdo, reserva de cantidades, rechazo de
 * sobrecompromiso, marketplace de transporte y acuerdo logistico.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MarketplaceFlowTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Lima"));

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sprint3DemoScenario() throws Exception {
        // 1-2. Participantes (el transportista ademas puede comprar)
        String producer = participant("Asociacion de Productores de Huaral", "PRODUCER", "[]");
        String intermediary = participant("Acopio Lima SAC", "INTERMEDIARY", "[]");
        String carrier = participant("Transportes Andinos", "CARRIER", "[\"BUYER\"]");
        mockMvc.perform(get("/api/v1/participants/" + carrier))
                .andExpect(jsonPath("$.capabilities", contains("BUYER", "CARRIER")))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(get("/api/v1/participants?participantType=CARRIER"))
                .andExpect(jsonPath("$.content[*].id", hasItem(carrier)));
        mockMvc.perform(get("/api/v1/participants?capability=SELLER"))
                .andExpect(jsonPath("$.content[*].id", hasItem(producer)))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(carrier))));

        // 3. Oferta de 1000 kg de palta asociada a dos lotes (600 + 400)
        String lot1 = lot(600);
        String lot2 = lot(400);
        String offer = postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER",
                  "productType": "AVOCADO", "variety": "HASS", "quantity": 1000, "unit": "KG",
                  "qualityGrade": "PRIMERA",
                  "items": [ {"lotId": "%s", "quantity": 600, "unit": "KG"},
                             {"lotId": "%s", "quantity": 400, "unit": "KG"} ],
                  "priceMode": "NEGOTIABLE", "unitPrice": 5.50, "currency": "PEN",
                  "pickupLocation": { "description": "Huaral, Lima" },
                  "availableFrom": "%s", "deliveryTerms": "Recojo en campo" }
                """.formatted(producer, lot1, lot2, TODAY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.availableQuantity").value(1000))
                .andExpect(jsonPath("$.items[*].lotCode", hasSize(2)))
                .andReturn().getResponse().getContentAsString();
        String offerId = JsonPath.read(offer, "$.id");

        // 4. Demanda de compra
        String demandId = JsonPath.read(postJson("/api/v1/purchase-requests", """
                { "buyerParticipantId": "%s", "actingCapability": "BUYER",
                  "productType": "AVOCADO", "variety": "HASS", "requestedQuantity": 800, "unit": "KG",
                  "qualityRequirements": "Calibre 18-22", "deliveryLocation": { "description": "Mercado Mayorista de Lima" },
                  "requiredAt": "%s", "targetPrice": 5.00, "currency": "PEN" }
                """.formatted(intermediary, TODAY.plusDays(10)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

        // 5. Consulta y filtros
        mockMvc.perform(get("/api/v1/offers?productType=AVOCADO&status=ACTIVE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", hasItem(offerId)));
        mockMvc.perform(get("/api/v1/product-listings?listingType=PURCHASE_REQUEST&location=mayorista"))
                .andExpect(jsonPath("$.content[*].id", hasItem(demandId)))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(offerId))));
        mockMvc.perform(get("/api/v1/purchase-requests/" + demandId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.targetPrice").value(5.0));

        // 6. Cotizacion del intermediario: 700 kg a 5.00
        String neg = postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 700, "unit": "KG",
                  "unitPrice": 5.00, "currency": "PEN", "message": "Pago a 15 dias" }
                """.formatted(intermediary))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.awaitingResponseFrom").value(producer))
                .andExpect(jsonPath("$.proposals[0].totalAmount").value(3500.0))
                .andReturn().getResponse().getContentAsString();
        String negId = JsonPath.read(neg, "$.id");
        // No puede responder su propia propuesta
        postJson("/api/v1/negotiations/" + negId + "/accept", party(intermediary))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_YOUR_TURN"));
        // Un tercero no es parte
        postJson("/api/v1/negotiations/" + negId + "/accept", party(carrier))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_NEGOTIATION_PARTY"));

        // 7. Contraoferta del productor: 5.30
        postJson("/api/v1/negotiations/" + negId + "/counteroffers", """
                { "participantId": "%s", "unitPrice": 5.30, "message": "Precio por calidad PRIMERA" }
                """.formatted(producer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COUNTEROFFERED"))
                .andExpect(jsonPath("$.proposals", hasSize(2)))
                .andExpect(jsonPath("$.proposals[0].unitPrice").value(5.0))
                .andExpect(jsonPath("$.proposals[1].unitPrice").value(5.3))
                .andExpect(jsonPath("$.proposals[1].quantity").value(700))
                .andExpect(jsonPath("$.awaitingResponseFrom").value(intermediary));

        // 8-9. Aceptacion -> acuerdo comercial
        String accepted = postJson("/api/v1/negotiations/" + negId + "/accept", party(intermediary))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.negotiation.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.commercialAgreement.quantity").value(700))
                .andExpect(jsonPath("$.commercialAgreement.totalAmount").value(3710.0))
                .andExpect(jsonPath("$.commercialAgreement.seller.participantId").value(producer))
                .andExpect(jsonPath("$.commercialAgreement.buyer.participantId").value(intermediary))
                .andExpect(jsonPath("$.commercialAgreement.terms").value("Precio por calidad PRIMERA"))
                .andExpect(jsonPath("$.commercialAgreement.lots[*].lotId", contains(lot1, lot2)))
                .andExpect(jsonPath("$.commercialAgreement.lots[*].quantity", contains(600, 100)))
                .andReturn().getResponse().getContentAsString();
        String agreementId = JsonPath.read(accepted, "$.commercialAgreement.id");
        mockMvc.perform(get("/api/v1/negotiations/" + negId))
                .andExpect(jsonPath("$.commercialAgreementId").value(agreementId));
        mockMvc.perform(get("/api/v1/commercial-agreements?lotId=" + lot2))
                .andExpect(jsonPath("$.content[*].id", hasItem(agreementId)));
        // Negociacion finalizada no admite cambios
        postJson("/api/v1/negotiations/" + negId + "/counteroffers", """
                { "participantId": "%s", "unitPrice": 6 }""".formatted(producer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NEGOTIATION_CLOSED"));

        // 10. Cantidades comprometidas en oferta y lotes
        mockMvc.perform(get("/api/v1/offers/" + offerId))
                .andExpect(jsonPath("$.committedQuantity").value(700))
                .andExpect(jsonPath("$.availableQuantity").value(300))
                .andExpect(jsonPath("$.items[0].committedQuantity").value(600))
                .andExpect(jsonPath("$.items[1].committedQuantity").value(100));
        mockMvc.perform(get("/api/v1/lots/" + lot1))
                .andExpect(jsonPath("$.availableQuantity").value(0))
                .andExpect(jsonPath("$.committedQuantity").value(600));
        mockMvc.perform(get("/api/v1/lots/" + lot2))
                .andExpect(jsonPath("$.availableQuantity").value(300))
                .andExpect(jsonPath("$.committedQuantity").value(100));
        // Historial comercial del lote (privado) y ficha publica sin informacion comercial
        mockMvc.perform(get("/api/v1/lots/" + lot1 + "/events"))
                .andExpect(jsonPath("$[*].eventType", hasItem("SALE_AGREED")))
                .andExpect(jsonPath("$[?(@.eventType=='SALE_AGREED')].relatedOperationId", contains(agreementId)));
        String lot1Url = JsonPath.read(mockMvc.perform(get("/api/v1/lots/" + lot1)).andReturn().getResponse()
                .getContentAsString(), "$.publicTraceabilityUrl");
        String pub = mockMvc.perform(get("/api/v1/public/traceability/" + lot1Url.substring(lot1Url.lastIndexOf('/') + 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].type", not(hasItem("SALE_AGREED"))))
                .andReturn().getResponse().getContentAsString();
        // El precio (5.3) no debe aparecer como valor JSON. Se busca ":5.3" para no confundirlo con los
        // microsegundos de una marca de tiempo (p. ej. "...45.363946Z"), que hacian fallar la prueba al azar.
        assertThat(pub).doesNotContain(agreementId).doesNotContain(":5.3").doesNotContain("Acopio Lima");
        // Compatibilidad con Sprint 2: lo comprometido no puede dividirse
        postJson("/api/v1/lots/" + lot1 + "/subdivisions", """
                { "parts": [ {"quantity": 1, "unit": "KG"}, {"quantity": 1, "unit": "KG"} ] }""")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));

        // 11. Sobrecompromiso rechazado: 400 kg cuando quedan 300
        postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 400, "unit": "KG",
                  "unitPrice": 5.30, "currency": "PEN" }""".formatted(intermediary))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));
        // Dos negociaciones de 300 kg: la primera aceptada agota la oferta; la segunda se rechaza al aceptar
        String negB = JsonPath.read(postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 300, "unit": "KG",
                  "unitPrice": 5.40, "currency": "PEN" }""".formatted(carrier))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String negC = JsonPath.read(postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "INTERMEDIARY", "quantity": 300, "unit": "KG",
                  "unitPrice": 5.35, "currency": "PEN" }""".formatted(intermediary))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        postJson("/api/v1/negotiations/" + negB + "/accept", party(producer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.commercialAgreement.buyer.capability").value("BUYER"))
                .andExpect(jsonPath("$.commercialAgreement.lots[*].lotId", contains(lot2)));
        postJson("/api/v1/negotiations/" + negC + "/accept", party(producer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));
        mockMvc.perform(get("/api/v1/negotiations/" + negC)).andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(get("/api/v1/offers/" + offerId))
                .andExpect(jsonPath("$.status").value("FULLY_COMMITTED"))
                .andExpect(jsonPath("$.availableQuantity").value(0));
        mockMvc.perform(get("/api/v1/lots/" + lot2)).andExpect(jsonPath("$.availableQuantity").value(0));

        // 12. Transportista publica su disponibilidad
        String transportOffer = JsonPath.read(postJson("/api/v1/transport-offers", """
                { "carrierParticipantId": "%s", "vehicleType": "REFRIGERATED_TRUCK",
                  "capacityQuantity": 5000, "capacityUnit": "KG", "operatingZone": { "description": "Lima Norte" },
                  "routesDescription": "Huaral - Lima - Callao", "availableFrom": "%s", "availableUntil": "%s",
                  "refrigerated": true, "priceMode": "NEGOTIABLE", "rate": 800, "pricingBasis": "FLAT", "currency": "PEN" }
                """.formatted(carrier, TODAY, TODAY.plusDays(30)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.refrigerated").value(true))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/v1/transport-listings?listingType=TRANSPORT_OFFER&location=callao&refrigeration=true"))
                .andExpect(jsonPath("$.content[*].id", hasItem(transportOffer)));

        // 13. Solicitud de transporte vinculada al acuerdo comercial, negociacion y acuerdo logistico
        String transportRequest = JsonPath.read(postJson("/api/v1/transport-requests", """
                { "requesterParticipantId": "%s", "actingCapability": "BUYER",
                  "cargoDescription": "Palta Hass 700 kg en jabas", "productType": "AVOCADO",
                  "quantity": 700, "unit": "KG", "pickupLocation": { "description": "Huaral, Lima" },
                  "deliveryLocation": { "description": "Mercado Mayorista de Lima" }, "requiredDate": "%s",
                  "refrigerationRequired": false, "specialRequirements": "Carga en jabas, no apilar mas de 8",
                  "relatedCommercialAgreementId": "%s" }
                """.formatted(intermediary, TODAY.plusDays(3), agreementId))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String tneg = JsonPath.read(postJson("/api/v1/transport-listings/" + transportRequest + "/negotiations", """
                { "participantId": "%s", "actingCapability": "CARRIER", "quantity": 700, "unit": "KG",
                  "unitPrice": 900, "pricingBasis": "FLAT", "currency": "PEN", "message": "Incluye estiba" }
                """.formatted(carrier))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.market").value("TRANSPORT"))
                .andExpect(jsonPath("$.transportDetails.deliveryLocationDescription").value("Mercado Mayorista de Lima"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        postJson("/api/v1/negotiations/" + tneg + "/counteroffers", """
                { "participantId": "%s", "unitPrice": 750 }""".formatted(intermediary))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COUNTEROFFERED"));
        postJson("/api/v1/negotiations/" + tneg + "/accept", party(carrier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commercialAgreement").doesNotExist())
                .andExpect(jsonPath("$.logisticsAgreement.carrier.participantId").value(carrier))
                .andExpect(jsonPath("$.logisticsAgreement.shipper.participantId").value(intermediary))
                .andExpect(jsonPath("$.logisticsAgreement.totalAmount").value(750.0))
                .andExpect(jsonPath("$.logisticsAgreement.relatedCommercialAgreementId").value(agreementId));
        mockMvc.perform(get("/api/v1/transport-requests/" + transportRequest))
                .andExpect(jsonPath("$.status").value("FULLY_COMMITTED"));
        // El acuerdo logistico no modifica la propiedad ni las cantidades comerciales
        mockMvc.perform(get("/api/v1/commercial-agreements/" + agreementId))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.buyer.participantId").value(intermediary));

        // Contratacion sobre la oferta de transporte (requiere detalles) y rechazo
        String tneg2 = JsonPath.read(postJson("/api/v1/transport-listings/" + transportOffer + "/negotiations", """
                { "participantId": "%s", "actingCapability": "PRODUCER", "quantity": 300, "unit": "KG",
                  "unitPrice": 400, "pricingBasis": "FLAT", "currency": "PEN",
                  "cargoDescription": "Palta 300 kg", "pickupLocationDescription": "Huaral",
                  "deliveryLocationDescription": "Callao", "serviceDate": "%s" }
                """.formatted(producer, TODAY.plusDays(2)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        postJson("/api/v1/negotiations/" + tneg2 + "/reject", """
                { "participantId": "%s", "reason": "Sin disponibilidad ese dia" }""".formatted(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.closeReason").value("Sin disponibilidad ese dia"));

        // Cancelar el acuerdo libera la reserva (regla de negocio 10)
        postJson("/api/v1/commercial-agreements/" + agreementId + "/cancel", """
                { "participantId": "%s", "reason": "Cambio de plan" }""".formatted(intermediary))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        postJson("/api/v1/commercial-agreements/" + agreementId + "/cancel", party(intermediary))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AGREEMENT_NOT_ACTIVE"));
        mockMvc.perform(get("/api/v1/offers/" + offerId))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.availableQuantity").value(700));
        mockMvc.perform(get("/api/v1/lots/" + lot1))
                .andExpect(jsonPath("$.availableQuantity").value(600))
                .andExpect(jsonPath("$.committedQuantity").value(0));
        mockMvc.perform(get("/api/v1/lots/" + lot1 + "/events"))
                .andExpect(jsonPath("$[*].eventType", hasItem("SALE_AGREEMENT_CANCELLED")));
    }

    @Test
    void capabilityAndValidationRulesAreEnforced() throws Exception {
        String producer = participant("Productor Valle", "PRODUCER", "[]");
        String carrier = participant("Transporte Solo", "CARRIER", "[]");
        // Un productor (sin capacidad compradora) no publica demandas
        postJson("/api/v1/purchase-requests", """
                { "buyerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "requestedQuantity": 10, "unit": "KG", "deliveryLocation": { "description": "Lima" },
                  "requiredAt": "%s" }""".formatted(producer, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("actingCapability"));
        // Un transportista sin capacidad de venta no publica ofertas de producto
        postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "SELLER", "productType": "AVOCADO",
                  "quantity": 10, "unit": "KG", "priceMode": "QUOTE_REQUESTED",
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(carrier, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].message").value(
                        "el participante no tiene la capacidad SELLER"));
        // Precio fijo sin precio; suma de items distinta; oferta mayor al disponible del lote
        String lot = lot(100);
        postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 100, "unit": "KG", "priceMode": "FIXED",
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(producer, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("unitPrice"));
        postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 150, "unit": "KG", "priceMode": "QUOTE_REQUESTED",
                  "items": [ {"lotId": "%s", "quantity": 100, "unit": "KG"} ],
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(producer, lot, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("quantity"));
        postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 150, "unit": "KG", "priceMode": "QUOTE_REQUESTED",
                  "items": [ {"lotId": "%s", "quantity": 150, "unit": "KG"} ],
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(producer, lot, TODAY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));
        // Oferta valida de precio fijo: no se puede negociar sobre la propia publicacion ni cambiar el precio
        String offerId = JsonPath.read(postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 100, "unit": "KG", "priceMode": "FIXED", "unitPrice": 6, "currency": "PEN",
                  "items": [ {"lotId": "%s", "quantity": 100, "unit": "KG"} ],
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(producer, lot, TODAY))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String buyer = participant("Comprador X", "INTERMEDIARY", "[]");
        postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "PRODUCER", "quantity": 10, "unit": "KG",
                  "unitPrice": 6, "currency": "PEN" }""".formatted(producer))
                .andExpect(status().isBadRequest());
        postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 10, "unit": "KG",
                  "unitPrice": 5, "currency": "PEN" }""".formatted(buyer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("unitPrice"));
        // Cerrar la publicacion cancela las negociaciones abiertas
        String open = JsonPath.read(postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 10, "unit": "KG",
                  "unitPrice": 6, "currency": "PEN" }""".formatted(buyer))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        postJson("/api/v1/product-listings/" + offerId + "/close", party(buyer))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_LISTING_OWNER"));
        postJson("/api/v1/product-listings/" + offerId + "/close", party(producer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        mockMvc.perform(get("/api/v1/negotiations/" + open)).andExpect(jsonPath("$.status").value("CANCELLED"));
        postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 10, "unit": "KG",
                  "unitPrice": 6, "currency": "PEN" }""".formatted(buyer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LISTING_NOT_ACTIVE"));
    }

    @Test
    void expiredProposalCannotBeAccepted() throws Exception {
        String producer = participant("Productor Exp", "PRODUCER", "[]");
        String buyer = participant("Comprador Exp", "INTERMEDIARY", "[]");
        String offerId = JsonPath.read(postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 50, "unit": "KG", "priceMode": "NEGOTIABLE", "unitPrice": 6, "currency": "PEN",
                  "pickupLocation": { "description": "Lima" }, "availableFrom": "%s" }""".formatted(producer, TODAY))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String expires = OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(2).toString();
        String negId = JsonPath.read(postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 10, "unit": "KG",
                  "unitPrice": 5, "currency": "PEN", "expiresAt": "%s" }""".formatted(buyer, expires))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        Thread.sleep(2500);
        mockMvc.perform(get("/api/v1/negotiations/" + negId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.effectiveStatus").value("EXPIRED"));
        postJson("/api/v1/negotiations/" + negId + "/accept", party(producer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NEGOTIATION_EXPIRED"));
        mockMvc.perform(get("/api/v1/negotiations/" + negId)).andExpect(jsonPath("$.status").value("EXPIRED"));
        mockMvc.perform(get("/api/v1/offers/" + offerId)).andExpect(jsonPath("$.committedQuantity").value(0));
    }

    // ------------------------------------------------------------------ helpers

    private String participant(String name, String type, String extraCapabilities) throws Exception {
        return JsonPath.read(postJson("/api/v1/participants", """
                { "displayName": "%s", "participantType": "%s", "capabilities": %s }
                """.formatted(name, type, extraCapabilities))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private String lot(int kg) throws Exception {
        return JsonPath.read(postJson("/api/v1/lots", """
                { "productType": "AVOCADO", "variety": "HASS", "quantity": %d, "unit": "KG",
                  "productionLocation": { "description": "Huaral, Lima, Peru" },
                  "producerName": "Asociacion de Productores de Huaral", "harvestDate": "2026-11-02" }
                """.formatted(kg)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static String party(String participantId) {
        return "{ \"participantId\": \"" + participantId + "\" }";
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
