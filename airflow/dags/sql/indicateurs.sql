-- On laisse deux minutes de marge pour que toutes les requêtes Spark aient écrit leurs résultats.
WITH evenements AS (
    SELECT * FROM verite_terrain WHERE horodatage < now() - interval '2 minutes'
),
alertes AS (
    SELECT * FROM anomalies WHERE horodatage < now() - interval '2 minutes'
),
turbines AS (
    SELECT avance_cycles FROM avance_detection WHERE panne_le < now() - interval '2 minutes'
),
-- un pic injecté pendant l'apprentissage ne peut pas être détecté, on ne le compte pas
pics_injectes AS (
    SELECT EXISTS (SELECT 1 FROM alertes a
                   WHERE a.type_anomalie = 'PIC'
                     AND (a.machine_id, a.vie_id, a.cycle, a.capteur)
                       = (e.machine_id, e.vie_id, e.cycle, e.capteur)) AS trouve
    FROM evenements e
    WHERE e.type_evenement = 'PIC_INJECTE' AND e.cycle > %(cycles_reference)s
),
pics_signales AS (
    SELECT EXISTS (SELECT 1 FROM evenements e
                   WHERE e.type_evenement = 'PIC_INJECTE'
                     AND (a.machine_id, a.vie_id, a.cycle, a.capteur)
                       = (e.machine_id, e.vie_id, e.cycle, e.capteur)) AS justifie
    FROM alertes a
    WHERE a.type_anomalie = 'PIC'
),
alertes_usinage AS (
    SELECT DISTINCT machine_id, vie_id, cycle
    FROM alertes
    WHERE type_anomalie IN ('DISSIPATION_THERMIQUE', 'PUISSANCE', 'SURCHARGE')
),
pannes_usinage AS (
    SELECT machine_id, vie_id, cycle
    FROM evenements
    WHERE type_evenement = 'PANNE' AND source = 'MACHINE_OUTIL'
),
resultats (indicateur, valeur, effectif) AS (
    SELECT 'turbines_pannes_anticipees', avg((avance_cycles IS NOT NULL)::int), count(*) FROM turbines
    UNION ALL
    SELECT 'turbines_avance_mediane_cycles',
           percentile_cont(0.5) WITHIN GROUP (ORDER BY avance_cycles), count(avance_cycles)
    FROM turbines
    UNION ALL
    SELECT 'pics_rappel', avg(trouve::int), count(*) FROM pics_injectes
    UNION ALL
    SELECT 'pics_precision', avg(justifie::int), count(*) FROM pics_signales
    UNION ALL
    SELECT 'usinage_rappel', avg((a.cycle IS NOT NULL)::int), count(*)
    FROM pannes_usinage p LEFT JOIN alertes_usinage a USING (machine_id, vie_id, cycle)
    UNION ALL
    SELECT 'usinage_precision', avg((p.cycle IS NOT NULL)::int), count(*)
    FROM alertes_usinage a LEFT JOIN pannes_usinage p USING (machine_id, vie_id, cycle)
)
INSERT INTO indicateurs_detection (calcule_le, indicateur, valeur, effectif)
SELECT now(), indicateur, valeur, effectif
FROM resultats
WHERE effectif > 0;
