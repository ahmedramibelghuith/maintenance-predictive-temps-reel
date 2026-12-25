-- Dernier état connu de chaque machine
CREATE TABLE etat_machines (
    machine_id   text PRIMARY KEY,
    vie_id       text             NOT NULL,
    cycle        integer          NOT NULL,
    source       text             NOT NULL,
    horodatage   timestamptz      NOT NULL,
    score_sante  double precision NOT NULL CHECK (score_sante BETWEEN 0 AND 100),
    statut       text             NOT NULL
);

CREATE TABLE sante_historique (
    machine_id   text             NOT NULL,
    vie_id       text             NOT NULL,
    cycle        integer          NOT NULL,
    source       text             NOT NULL,
    horodatage   timestamptz      NOT NULL,
    score_sante  double precision NOT NULL,
    statut       text             NOT NULL,
    PRIMARY KEY (machine_id, vie_id, cycle)
);
CREATE INDEX ON sante_historique (horodatage);

CREATE TABLE anomalies (
    machine_id     text             NOT NULL,
    vie_id         text             NOT NULL,
    cycle          integer          NOT NULL,
    type_anomalie  text             NOT NULL,
    capteur        text             NOT NULL,
    horodatage     timestamptz      NOT NULL,
    valeur         double precision NOT NULL,
    attendu        double precision NOT NULL,
    ecart          double precision NOT NULL,
    severite       text             NOT NULL CHECK (severite IN ('MINEURE', 'MAJEURE', 'CRITIQUE')),
    detail         text             NOT NULL,
    PRIMARY KEY (machine_id, vie_id, cycle, type_anomalie, capteur)
);
CREATE INDEX ON anomalies (horodatage);

CREATE TABLE mesures_agregees (
    machine_id     text             NOT NULL,
    capteur        text             NOT NULL,
    fenetre_debut  timestamptz      NOT NULL,
    nb_mesures     bigint           NOT NULL,
    minimum        double precision NOT NULL,
    maximum        double precision NOT NULL,
    moyenne        double precision NOT NULL,
    ecart_type     double precision NOT NULL,
    PRIMARY KEY (machine_id, capteur, fenetre_debut)
);
CREATE INDEX ON mesures_agregees (fenetre_debut);

-- Ce qui s'est réellement passé, pour évaluer la détection
CREATE TABLE verite_terrain (
    machine_id      text        NOT NULL,
    vie_id          text        NOT NULL,
    cycle           integer     NOT NULL,
    type_evenement  text        NOT NULL CHECK (type_evenement IN ('PANNE', 'PIC_INJECTE')),
    source          text        NOT NULL,
    horodatage      timestamptz NOT NULL,
    capteur         text,
    PRIMARY KEY (machine_id, vie_id, cycle, type_evenement)
);

-- Alimentées par Airflow
CREATE TABLE resume_journalier (
    jour        date             NOT NULL,
    machine_id  text             NOT NULL,
    capteur     text             NOT NULL,
    nb_mesures  bigint           NOT NULL,
    minimum     double precision NOT NULL,
    maximum     double precision NOT NULL,
    moyenne     double precision NOT NULL,
    mediane     double precision NOT NULL,
    ecart_type  double precision NOT NULL,
    PRIMARY KEY (jour, machine_id, capteur)
);

CREATE TABLE journal_archivage (
    jour        date        PRIMARY KEY,
    nb_mesures  bigint      NOT NULL,
    archive_le  timestamptz NOT NULL
);

CREATE TABLE indicateurs_detection (
    calcule_le  timestamptz      NOT NULL,
    indicateur  text             NOT NULL,
    valeur      double precision NOT NULL,
    effectif    integer          NOT NULL,
    PRIMARY KEY (calcule_le, indicateur)
);

-- Avance de l'alerte de dérive sur la panne réelle. avance_cycles est NULL si la panne n'a pas été vue venir.
-- La jointure sur etat_machines écarte les pannes que le détecteur n'a pas encore atteintes (reprise après arrêt).
CREATE VIEW avance_detection AS
SELECT p.machine_id,
       p.vie_id,
       p.horodatage      AS panne_le,
       p.cycle           AS cycle_panne,
       a.cycle           AS cycle_alerte,
       p.cycle - a.cycle AS avance_cycles
FROM verite_terrain p
JOIN etat_machines e
  ON e.machine_id = p.machine_id
 AND e.horodatage >= p.horodatage
LEFT JOIN anomalies a
       ON a.machine_id = p.machine_id
      AND a.vie_id = p.vie_id
      AND a.type_anomalie = 'DERIVE'
WHERE p.type_evenement = 'PANNE'
  AND p.source = 'TURBINE';
