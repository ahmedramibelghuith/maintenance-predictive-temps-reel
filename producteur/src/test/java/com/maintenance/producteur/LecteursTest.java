package com.maintenance.producteur;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LecteursTest {

    @TempDir
    Path dossier;

    private static String ligneCmapss(int moteur, int cycle) {
        StringBuilder ligne = new StringBuilder(moteur + " " + cycle + " 0.1 0.2 100.0");
        for (int capteur = 1; capteur <= 21; capteur++) {
            ligne.append(' ').append(capteur * 10 + cycle);
        }
        return ligne.append("  ").toString();
    }

    @Test
    void cmapssRegroupeLesCyclesParMoteur() throws IOException {
        Path fichier = dossier.resolve("train_FD001.txt");
        Files.write(fichier, List.of(ligneCmapss(1, 1), ligneCmapss(1, 2), ligneCmapss(2, 1), ""));

        List<Trajectoire> trajectoires = LecteurCmapss.lire(fichier);

        assertEquals(2, trajectoires.size());
        assertEquals("FD001-u001", trajectoires.get(0).nom());
        assertEquals(2, trajectoires.get(0).cycles().size());
        assertEquals(14, trajectoires.get(0).cycles().get(0).size());
        assertEquals(21.0, trajectoires.get(0).cycles().get(0).get("T24"));
        assertEquals(212.0, trajectoires.get(0).cycles().get(1).get("W32"));
    }

    @Test
    void cmapssRefuseUneLigneIncomplete() throws IOException {
        Path fichier = dossier.resolve("train_FD001.txt");
        Files.writeString(fichier, "1 1 0.1 0.2");

        assertThrows(IOException.class, () -> LecteurCmapss.lire(fichier));
    }

    @Test
    void ai4iIgnoreLEnteteEtLitLesPannes() throws IOException {
        Path fichier = dossier.resolve("ai4i2020.csv");
        Files.write(fichier, List.of(
                "\uFEFFUDI,Product ID,Type,Air,Process,Rpm,Torque,Wear,Machine failure,TWF,HDF,PWF,OSF,RNF",
                "1,M14860,M,298.1,308.6,1551,42.8,0,0,0,0,0,0,0",
                "2,L47181,L,298.2,308.7,1408,46.3,3,1,0,0,1,0,0"));

        List<ReleveUsinage> releves = LecteurAi4i.lire(fichier);

        assertEquals(2, releves.size());
        assertEquals("M", releves.get(0).variante());
        assertEquals(1551.0, releves.get(0).capteurs().get("vitesse_rpm"));
        assertFalse(releves.get(0).panne());
        assertTrue(releves.get(1).panne());
    }
}
