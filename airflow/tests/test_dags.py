"""Charge tous les DAGs et vérifie leur structure."""
from airflow.models import DagBag

ATTENDUS = {
    "supervision_flux": {"verifier_fraicheur", "verifier_machines_muettes"},
    "indicateurs_detection": {"calculer_indicateurs"},
    "historique_quotidien": {"historiser", "controler", "purger"},
}

sac = DagBag("/opt/airflow/dags", include_examples=False)
assert not sac.import_errors, sac.import_errors
assert {nom: set(dag.task_ids) for nom, dag in sac.dags.items()} == ATTENDUS

historique = sac.dags["historique_quotidien"]
assert historique.get_task("purger").upstream_task_ids == {"controler"}, "la purge doit suivre le contrôle"
print(f"{len(sac.dags)} DAGs valides")
