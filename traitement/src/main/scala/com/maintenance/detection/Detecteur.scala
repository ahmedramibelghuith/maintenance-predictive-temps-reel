package com.maintenance.detection

import com.maintenance.modele._

final case class Evaluation(etat: EtatDetecteur, score: Double, statut: String, anomalies: Seq[Anomalie])

/** Point d'entrée de la détection. Aucune dépendance à Spark, donc testable directement. */
object Detecteur {

  def traiter(precedent: Option[EtatDetecteur], mesures: Seq[Mesure],
              p: Parametres): (Option[EtatDetecteur], Resultat) = {
    // une vie peut se terminer et la suivante commencer dans le même lot : on trie par date, pas par cycle
    val ordonnees = mesures.sortBy(m => (m.horodatage.getTime, m.cycle))

    val (etat, etats, anomalies) =
      ordonnees.foldLeft((precedent, Vector.empty[EtatMachine], Vector.empty[Anomalie])) {
        case ((courant, etats, anomalies), m) =>
          val memeVie = courant.filter(_.vieId == m.vie_id)
          if (memeVie.exists(_.cycle >= m.cycle)) (courant, etats, anomalies) // déjà traitée
          else {
            val e = evaluer(memeVie.getOrElse(EtatDetecteur.nouveau(m.vie_id)), m, p)
            val point = EtatMachine(m.machine_id, m.vie_id, m.cycle, m.source, m.horodatage, e.score, e.statut)
            (Some(e.etat), etats :+ point, anomalies ++ e.anomalies)
          }
      }
    (etat, Resultat(etats, anomalies))
  }

  private def evaluer(etat: EtatDetecteur, m: Mesure, p: Parametres): Evaluation =
    if (m.source == Source.MachineOutil) ReglesUsinage.evaluer(etat, m)
    else DetecteurTurbine.evaluer(etat, m, p)
}
