package com.maintenance.producteur;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachinesTest {

    private static final Instant T0 = Instant.parse("2025-01-06T08:00:00Z");

    private static Trajectoire trajectoire(String nom, int cycles) {
        return new Trajectoire(nom, IntStream.range(0, cycles).mapToObj(i -> Map.of("T24", 600.0 + i)).toList());
    }

    private static InjecteurPics sansPic() {
        return new InjecteurPics(0, new Random(1));
    }

    private static ReleveUsinage releve(double usure) {
        return new ReleveUsinage("L", Map.of(ReleveUsinage.USURE, usure), false);
    }

    @Test
    void laTurbineChangeDeVieApresLaPanne() {
        Turbine turbine = new Turbine("TURB-01", "run", List.of(trajectoire("a", 2), trajectoire("b", 3)), sansPic());

        Mesure m1 = turbine.prochaineMesure(T0);
        Mesure m2 = turbine.prochaineMesure(T0);
        Mesure m3 = turbine.prochaineMesure(T0);

        assertFalse(m1.panne());
        assertTrue(m2.panne());
        assertEquals(m1.vieId(), m2.vieId());
        assertNotEquals(m2.vieId(), m3.vieId());
        assertEquals(1, m3.cycle());
    }

    @Test
    void lesClesRestentUniquesQuandLaTurbineReboucle() {
        Turbine turbine = new Turbine("TURB-01", "run", List.of(trajectoire("a", 3)), sansPic());
        Set<String> cles = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            Mesure m = turbine.prochaineMesure(T0);
            cles.add(m.vieId() + "#" + m.cycle());
        }
        assertEquals(12, cles.size());
    }

    @Test
    void unChangementDOutilOuvreUneNouvelleVie() {
        MachineOutil machine = new MachineOutil("CNC-01", "run", List.of(releve(200), releve(205), releve(0)));

        String premiere = machine.prochaineMesure(T0).vieId();
        assertEquals(premiere, machine.prochaineMesure(T0).vieId());
        Mesure apres = machine.prochaineMesure(T0);

        assertNotEquals(premiere, apres.vieId());
        assertEquals(1, apres.cycle());
    }

    @Test
    void retourAuDebutDeLaTrancheOuvreAussiUneNouvelleVie() {
        MachineOutil machine = new MachineOutil("CNC-01", "run", List.of(releve(5), releve(8)));
        Set<String> cles = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            Mesure m = machine.prochaineMesure(T0);
            cles.add(m.vieId() + "#" + m.cycle());
        }
        assertEquals(6, cles.size());
    }

    @Test
    void lInjecteurNeToucheQuUnCapteurEtLeDeclare() {
        Map<String, Double> origine = Map.of("a", 100.0, "b", 200.0, "c", 300.0);
        InjecteurPics.Injection injection = new InjecteurPics(1, new Random(7)).appliquer(origine);

        String touche = injection.capteurTouche().orElseThrow();
        origine.forEach((nom, valeur) -> {
            double ecart = Math.abs(injection.capteurs().get(nom) / valeur - 1);
            if (nom.equals(touche)) {
                assertTrue(ecart >= InjecteurPics.AMPLITUDE_MIN - 1e-9 && ecart <= InjecteurPics.AMPLITUDE_MAX + 1e-9);
            } else {
                assertEquals(0, ecart);
            }
        });
    }

    @Test
    void laFlotteRepartitToutesLesDonnees() {
        List<Trajectoire> trajectoires = IntStream.range(0, 5).mapToObj(i -> trajectoire("t" + i, 1)).toList();
        List<Machine> turbines = Flotte.turbines(trajectoires, 2, 0, 42, "run");
        assertEquals(List.of("TURB-01", "TURB-02"), turbines.stream().map(Machine::id).toList());
        assertTrue(turbines.get(1).prochaineMesure(T0).vieId().endsWith("t1"));

        List<ReleveUsinage> releves = IntStream.range(0, 7).mapToObj(i -> releve(i)).toList();
        List<Machine> cnc = Flotte.machinesOutils(releves, 3, "run");
        assertEquals(0.0, cnc.get(0).prochaineMesure(T0).capteurs().get(ReleveUsinage.USURE));
        assertEquals(2.0, cnc.get(1).prochaineMesure(T0).capteurs().get(ReleveUsinage.USURE));
        assertEquals(4.0, cnc.get(2).prochaineMesure(T0).capteurs().get(ReleveUsinage.USURE));
    }
}
