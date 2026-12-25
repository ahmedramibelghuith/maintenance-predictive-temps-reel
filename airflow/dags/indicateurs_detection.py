"""Compare chaque heure les alertes émises aux pannes réelles pour suivre la qualité de la détection."""
import os
from datetime import datetime

from airflow.decorators import dag
from airflow.providers.common.sql.operators.sql import SQLExecuteQueryOperator

from commun import ARGUMENTS, CONNEXION


@dag(
    schedule="@hourly",
    start_date=datetime(2025, 1, 1),
    catchup=False,
    max_active_runs=1,
    default_args=ARGUMENTS,
    tags=["qualité"],
    doc_md=__doc__,
)
def indicateurs_detection():
    SQLExecuteQueryOperator(
        task_id="calculer_indicateurs",
        conn_id=CONNEXION,
        sql="sql/indicateurs.sql",
        parameters={"cycles_reference": int(os.environ.get("CYCLES_REFERENCE", "30"))},
    )


indicateurs_detection()
