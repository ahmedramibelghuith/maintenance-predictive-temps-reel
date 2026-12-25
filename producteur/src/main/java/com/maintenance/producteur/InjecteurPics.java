package com.maintenance.producteur;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Fausse de temps en temps la valeur d'un capteur pour simuler un défaut de mesure.
 * L'amplitude descend volontairement jusqu'au niveau du bruit : certains pics sont indétectables.
 */
public final class InjecteurPics {

    static final double AMPLITUDE_MIN = 0.005;
    static final double AMPLITUDE_MAX = 0.03;

    public record Injection(Map<String, Double> capteurs, Optional<String> capteurTouche) {
    }

    private final double taux;
    private final Random alea;

    public InjecteurPics(double taux, Random alea) {
        if (taux < 0 || taux > 1) {
            throw new IllegalArgumentException("Le taux de pics doit être compris entre 0 et 1 : " + taux);
        }
        this.taux = taux;
        this.alea = alea;
    }

    public Injection appliquer(Map<String, Double> capteurs) {
        if (alea.nextDouble() >= taux) {
            return new Injection(capteurs, Optional.empty());
        }
        List<String> noms = new ArrayList<>(capteurs.keySet());
        String cible = noms.get(alea.nextInt(noms.size()));
        double amplitude = AMPLITUDE_MIN + alea.nextDouble() * (AMPLITUDE_MAX - AMPLITUDE_MIN);
        double facteur = alea.nextBoolean() ? 1 + amplitude : 1 - amplitude;

        Map<String, Double> modifies = new LinkedHashMap<>(capteurs);
        modifies.computeIfPresent(cible, (nom, valeur) -> valeur * facteur);
        return new Injection(modifies, Optional.of(cible));
    }
}
