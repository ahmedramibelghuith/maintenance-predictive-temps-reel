package com.maintenance.producteur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lit les fichiers train_FD00x.txt de la NASA : 26 colonnes séparées par des espaces
 * (moteur, cycle, 3 réglages, 21 capteurs).
 */
public final class LecteurCmapss {

    private static final int NB_COLONNES = 26;
    private static final int COLONNE_AVANT_CAPTEURS = 4;

    /** Les capteurs 1, 5, 6, 10, 16, 18 et 19 sont constants en régime unique : ils n'apportent rien. */
    private static final Map<Integer, String> CAPTEURS = new TreeMap<>(Map.ofEntries(
            Map.entry(2, "T24"),
            Map.entry(3, "T30"),
            Map.entry(4, "T50"),
            Map.entry(7, "P30"),
            Map.entry(8, "Nf"),
            Map.entry(9, "Nc"),
            Map.entry(11, "Ps30"),
            Map.entry(12, "phi"),
            Map.entry(13, "NRf"),
            Map.entry(14, "NRc"),
            Map.entry(15, "BPR"),
            Map.entry(17, "htBleed"),
            Map.entry(20, "W31"),
            Map.entry(21, "W32")));

    private LecteurCmapss() {
    }

    public static List<Trajectoire> lire(Path fichier) throws IOException {
        String jeu = fichier.getFileName().toString().replaceAll("^train_|\\.txt$", "");
        Map<Integer, List<Map<String, Double>>> parMoteur = new TreeMap<>();

        int numero = 0;
        for (String ligne : Files.readAllLines(fichier)) {
            numero++;
            if (ligne.isBlank()) {
                continue;
            }
            String[] colonnes = ligne.trim().split("\\s+");
            if (colonnes.length != NB_COLONNES) {
                throw new IOException("%s ligne %d : %d colonnes au lieu de %d"
                        .formatted(fichier, numero, colonnes.length, NB_COLONNES));
            }
            Map<String, Double> releve = new LinkedHashMap<>();
            CAPTEURS.forEach((indice, nom) ->
                    releve.put(nom, Double.valueOf(colonnes[COLONNE_AVANT_CAPTEURS + indice])));
            parMoteur.computeIfAbsent(Integer.valueOf(colonnes[0]), k -> new ArrayList<>()).add(releve);
        }

        List<Trajectoire> trajectoires = new ArrayList<>();
        parMoteur.forEach((moteur, cycles) ->
                trajectoires.add(new Trajectoire("%s-u%03d".formatted(jeu, moteur), cycles)));
        return trajectoires;
    }
}
