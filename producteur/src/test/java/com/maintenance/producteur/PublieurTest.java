package com.maintenance.producteur;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublieurTest {

    @Test
    void publieEnSnakeCaseAvecLaMachineCommeCle() throws Exception {
        MockProducer<String, String> kafka =
                new MockProducer<>(true, new StringSerializer(), new StringSerializer());
        Mesure mesure = new Mesure("TURB-01", "TURBINE", "vie-1", 3, "2025-01-06T08:00:00Z", null,
                Map.of("T24", 641.8), false, "T24");

        try (Publieur publieur = new Publieur(kafka, "capteurs.mesures")) {
            publieur.publier(mesure);
            assertEquals(1, publieur.envoyes());
        }

        ProducerRecord<String, String> message = kafka.history().get(0);
        assertEquals("TURB-01", message.key());
        JsonNode json = new ObjectMapper().readTree(message.value());
        assertEquals("TURB-01", json.get("machine_id").asText());
        assertEquals("vie-1", json.get("vie_id").asText());
        assertEquals("T24", json.get("capteur_injecte").asText());
        assertEquals(641.8, json.get("capteurs").get("T24").asDouble());
        assertTrue(json.get("variante").isNull());
    }
}
