package com.maintenance.producteur;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.Map;

/**
 * Message publié dans Kafka pour une machine à un instant donné.
 *
 * <p>{@code panne} et {@code capteurInjecte} sont la vérité terrain. La détection ne les lit pas,
 * ils servent uniquement à mesurer sa qualité après coup.
 *
 * @param vieId identifie une vie de la machine, de sa mise en service à sa panne ou au changement d'outil
 * @param cycle rang de la mesure dans la vie, à partir de 1
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record Mesure(
        String machineId,
        String source,
        String vieId,
        int cycle,
        String horodatage,
        String variante,
        Map<String, Double> capteurs,
        boolean panne,
        String capteurInjecte) {
}
