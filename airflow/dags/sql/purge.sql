-- Seules les journées dont l'archivage sur S3 est confirmé sont supprimées.
DELETE FROM sante_historique s
USING journal_archivage j
WHERE j.nb_mesures > 0
  AND j.jour < current_date - %(retention)s
  AND s.horodatage >= j.jour::timestamp AT TIME ZONE 'UTC'
  AND s.horodatage < (j.jour + 1)::timestamp AT TIME ZONE 'UTC';

DELETE FROM mesures_agregees m
USING journal_archivage j
WHERE j.nb_mesures > 0
  AND j.jour < current_date - %(retention)s
  AND m.fenetre_debut >= j.jour::timestamp AT TIME ZONE 'UTC'
  AND m.fenetre_debut < (j.jour + 1)::timestamp AT TIME ZONE 'UTC';
