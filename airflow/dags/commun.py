"""Réglages partagés par les DAGs."""
import json
import logging
import os
import urllib.request
from datetime import timedelta

CONNEXION = "entrepot"

log = logging.getLogger(__name__)


def signaler_echec(context):
    """Prévient le webhook configuré, s'il y en a un."""
    url = os.environ.get("ALERTE_WEBHOOK_URL")
    if not url:
        return
    ti = context["task_instance"]
    message = f"Échec de {ti.dag_id}.{ti.task_id} : {context.get('exception')}"
    requete = urllib.request.Request(
        url,
        data=json.dumps({"text": message}).encode(),
        headers={"Content-Type": "application/json"},
    )
    try:
        urllib.request.urlopen(requete, timeout=10).close()
    except OSError:
        log.exception("Webhook injoignable")


ARGUMENTS = {
    "owner": "maintenance",
    "retries": 2,
    "retry_delay": timedelta(minutes=2),
    "on_failure_callback": signaler_echec,
}
