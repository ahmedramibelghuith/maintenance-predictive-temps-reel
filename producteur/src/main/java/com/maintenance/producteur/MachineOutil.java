package com.maintenance.producteur;

import java.time.Instant;
import java.util.List;

/** Rejoue une tranche du jeu AI4I. L'usure qui redescend signale un changement d'outil, donc une nouvelle vie. */
public final class MachineOutil implements Machine {

    public static final String SOURCE = "MACHINE_OUTIL";

    private final String id;
    private final String execution;
    private final List<ReleveUsinage> releves;

    private int position;
    private int vie = 1;
    private int cycle;
    private double usurePrecedente = -1;

    public MachineOutil(String id, String execution, List<ReleveUsinage> releves) {
        if (releves.isEmpty()) {
            throw new IllegalArgumentException("Aucun relevé pour " + id);
        }
        this.id = id;
        this.execution = execution;
        this.releves = List.copyOf(releves);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Mesure prochaineMesure(Instant maintenant) {
        ReleveUsinage releve = releves.get(position);
        boolean retourAuDebut = position == 0 && cycle > 0;
        if (releve.usure() < usurePrecedente || retourAuDebut) {
            vie++;
            cycle = 0;
        }
        usurePrecedente = releve.usure();
        cycle++;
        position = (position + 1) % releves.size();

        return new Mesure(id, SOURCE, "%s-v%04d".formatted(execution, vie), cycle, maintenant.toString(),
                releve.variante(), releve.capteurs(), releve.panne(), null);
    }
}
