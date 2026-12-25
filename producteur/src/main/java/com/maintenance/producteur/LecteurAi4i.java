package com.maintenance.producteur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lit ai4i2020.csv (UCI). Aucun champ ne contient de virgule, un découpage simple suffit. */
public final class LecteurAi4i {

    private static final int NB_COLONNES = 14;

    private LecteurAi4i() {
    }

    public static List<ReleveUsinage> lire(Path fichier) throws IOException {
        List<String> lignes = Files.readAllLines(fichier);
        List<ReleveUsinage> releves = new ArrayList<>(lignes.size());
        for (int i = 1; i < lignes.size(); i++) {
            if (lignes.get(i).isBlank()) {
                continue;
            }
            String[] c = lignes.get(i).split(",");
            if (c.length != NB_COLONNES) {
                throw new IOException("%s ligne %d : %d colonnes au lieu de %d"
                        .formatted(fichier, i + 1, c.length, NB_COLONNES));
            }
            Map<String, Double> capteurs = new LinkedHashMap<>();
            capteurs.put("temp_air_k", Double.valueOf(c[3]));
            capteurs.put("temp_process_k", Double.valueOf(c[4]));
            capteurs.put("vitesse_rpm", Double.valueOf(c[5]));
            capteurs.put("couple_nm", Double.valueOf(c[6]));
            capteurs.put(ReleveUsinage.USURE, Double.valueOf(c[7]));
            releves.add(new ReleveUsinage(c[2], capteurs, "1".equals(c[8].trim())));
        }
        return releves;
    }
}
