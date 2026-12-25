package com.maintenance.producteur;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);
    private static final DateTimeFormatter FORMAT_EXECUTION =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss").withZone(ZoneOffset.UTC);

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Configuration config = Configuration.depuis(System.getenv());
        String execution = FORMAT_EXECUTION.format(Instant.now());
        List<Machine> machines = Flotte.creer(config, execution);
        Publieur publieur = new Publieur(config.kafka(), config.topic());
        ScheduledExecutorService horloge = Executors.newSingleThreadScheduledExecutor();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            horloge.shutdown();
            try {
                if (!horloge.awaitTermination(5, TimeUnit.SECONDS)) {
                    horloge.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            publieur.close();
            LOG.info("Arrêt : {} mesures envoyées, {} échecs", publieur.envoyes(), publieur.echecs());
        }));

        LOG.info("Exécution {} : {} machines, une mesure toutes les {} ms vers {}",
                execution, machines.size(), config.intervalleMs(), config.topic());

        horloge.scheduleAtFixedRate(() -> relever(machines, publieur),
                0, config.intervalleMs(), TimeUnit.MILLISECONDS);
        horloge.scheduleAtFixedRate(
                () -> LOG.info("{} mesures envoyées, {} échecs", publieur.envoyes(), publieur.echecs()),
                1, 1, TimeUnit.MINUTES);
    }

    private static void relever(List<Machine> machines, Publieur publieur) {
        for (Machine machine : machines) {
            try {
                Mesure mesure = machine.prochaineMesure(Instant.now());
                publieur.publier(mesure);
                if (mesure.panne()) {
                    LOG.info("Panne de {} au cycle {} ({})", machine.id(), mesure.cycle(), mesure.vieId());
                }
            } catch (Exception e) {
                // une exception non rattrapée arrêterait silencieusement l'ordonnanceur
                LOG.error("Relevé impossible pour {}", machine.id(), e);
            }
        }
    }
}
