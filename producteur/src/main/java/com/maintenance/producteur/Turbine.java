package com.maintenance.producteur;

import java.time.Instant;
import java.util.List;

/** Enchaîne des vies de moteurs C-MAPSS : après une panne, la turbine repart avec un moteur neuf. */
public final class Turbine implements Machine {

    public static final String SOURCE = "TURBINE";

    private final String id;
    private final String execution;
    private final List<Trajectoire> trajectoires;
    private final InjecteurPics injecteur;

    private int vie;
    private int cycle;

    public Turbine(String id, String execution, List<Trajectoire> trajectoires, InjecteurPics injecteur) {
        if (trajectoires.isEmpty()) {
            throw new IllegalArgumentException("Aucune trajectoire pour " + id);
        }
        this.id = id;
        this.execution = execution;
        this.trajectoires = List.copyOf(trajectoires);
        this.injecteur = injecteur;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Mesure prochaineMesure(Instant maintenant) {
        Trajectoire trajectoire = trajectoires.get(vie % trajectoires.size());
        InjecteurPics.Injection injection = injecteur.appliquer(trajectoire.cycles().get(cycle));
        // le numéro de vie évite les doublons quand on reboucle sur les mêmes moteurs
        String vieId = "%s-v%04d-%s".formatted(execution, vie + 1, trajectoire.nom());
        cycle++;
        boolean panne = cycle == trajectoire.cycles().size();

        Mesure mesure = new Mesure(id, SOURCE, vieId, cycle, maintenant.toString(), null,
                injection.capteurs(), panne, injection.capteurTouche().orElse(null));
        if (panne) {
            vie++;
            cycle = 0;
        }
        return mesure;
    }
}
