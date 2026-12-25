package com.maintenance.producteur;

import java.util.Map;

/** Ligne du jeu AI4I 2020. La variante (L, M, H) est la gamme de qualité de la pièce usinée. */
public record ReleveUsinage(String variante, Map<String, Double> capteurs, boolean panne) {

    static final String USURE = "usure_min";

    double usure() {
        return capteurs.get(USURE);
    }
}
