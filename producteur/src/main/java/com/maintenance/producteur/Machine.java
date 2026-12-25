package com.maintenance.producteur;

import java.time.Instant;

/** Équipement simulé, qui rejoue une série de relevés réels. */
public interface Machine {

    String id();

    Mesure prochaineMesure(Instant maintenant);
}
