package com.maintenance.producteur;

import java.util.List;
import java.util.Map;

/** Vie complète d'un moteur C-MAPSS, du premier cycle à la panne. */
public record Trajectoire(String nom, List<Map<String, Double>> cycles) {
}
