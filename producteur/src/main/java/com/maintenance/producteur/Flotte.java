package com.maintenance.producteur;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Répartit les jeux de données entre les machines simulées. */
public final class Flotte {

    private Flotte() {
    }

    public static List<Machine> creer(Configuration config, String execution) throws IOException {
        List<Machine> machines = new ArrayList<>();
        if (config.nbTurbines() > 0) {
            List<Trajectoire> trajectoires = new ArrayList<>();
            for (String fichier : config.fichiersCmapss()) {
                trajectoires.addAll(LecteurCmapss.lire(config.dossierDonnees().resolve(fichier)));
            }
            machines.addAll(turbines(trajectoires, config.nbTurbines(), config.tauxPics(), config.graine(), execution));
        }
        if (config.nbMachinesOutils() > 0) {
            List<ReleveUsinage> releves = LecteurAi4i.lire(config.dossierDonnees().resolve(config.fichierAi4i()));
            machines.addAll(machinesOutils(releves, config.nbMachinesOutils(), execution));
        }
        return machines;
    }

    static List<Machine> turbines(List<Trajectoire> trajectoires, int nombre, double tauxPics,
                                  long graine, String execution) {
        List<Machine> machines = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            List<Trajectoire> lot = new ArrayList<>();
            for (int j = i; j < trajectoires.size(); j += nombre) {
                lot.add(trajectoires.get(j));
            }
            machines.add(new Turbine("TURB-%02d".formatted(i + 1), execution, lot,
                    new InjecteurPics(tauxPics, new Random(graine + i))));
        }
        return machines;
    }

    /** Tranches contiguës : l'usure de l'outil n'a de sens que si l'ordre des lignes est conservé. */
    static List<Machine> machinesOutils(List<ReleveUsinage> releves, int nombre, String execution) {
        List<Machine> machines = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            int debut = (int) ((long) releves.size() * i / nombre);
            int fin = (int) ((long) releves.size() * (i + 1) / nombre);
            machines.add(new MachineOutil("CNC-%02d".formatted(i + 1), execution, releves.subList(debut, fin)));
        }
        return machines;
    }
}
