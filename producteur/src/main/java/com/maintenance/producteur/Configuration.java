package com.maintenance.producteur;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Paramètres lus dans les variables d'environnement. */
public record Configuration(
        String kafka,
        String topic,
        Path dossierDonnees,
        List<String> fichiersCmapss,
        String fichierAi4i,
        int nbTurbines,
        int nbMachinesOutils,
        long intervalleMs,
        double tauxPics,
        long graine) {

    public static Configuration depuis(Map<String, String> env) {
        Configuration c = new Configuration(
                env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092"),
                env.getOrDefault("TOPIC_MESURES", "capteurs.mesures"),
                Path.of(env.getOrDefault("DOSSIER_DONNEES", "donnees")),
                Stream.of(env.getOrDefault("FICHIERS_CMAPSS", "train_FD001.txt,train_FD003.txt").split(","))
                        .map(String::trim).filter(s -> !s.isEmpty()).toList(),
                env.getOrDefault("FICHIER_AI4I", "ai4i2020.csv"),
                Integer.parseInt(env.getOrDefault("NB_TURBINES", "10")),
                Integer.parseInt(env.getOrDefault("NB_MACHINES_OUTILS", "5")),
                Long.parseLong(env.getOrDefault("INTERVALLE_MS", "1000")),
                Double.parseDouble(env.getOrDefault("TAUX_PICS", "0.01")),
                Long.parseLong(env.getOrDefault("GRAINE", "42")));
        if (c.nbTurbines < 0 || c.nbMachinesOutils < 0 || c.nbTurbines + c.nbMachinesOutils == 0) {
            throw new IllegalArgumentException("Il faut au moins une machine à simuler");
        }
        if (c.intervalleMs <= 0) {
            throw new IllegalArgumentException("INTERVALLE_MS doit être strictement positif");
        }
        return c;
    }
}
