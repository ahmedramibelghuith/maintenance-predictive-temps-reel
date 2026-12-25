package com.maintenance.detection

import com.maintenance.modele._

import java.util.Locale

/**
 * Détection statistique, sans données de panne pour l'entraînement.
 *
 * Chaque moteur apprend sa propre référence sur ses premiers cycles, puis on surveille :
 *  - les pics, quand une valeur s'éloigne brutalement de la tendance récente ;
 *  - la dérive, quand la tendance de plusieurs capteurs quitte la référence en même temps.
 */
object DetecteurTurbine {

  val Pic = "PIC"
  val Derive = "DERIVE"

  /** Au-delà, l'écart est plafonné avant d'entrer dans la moyenne mobile, pour qu'un pic ne la déplace pas. */
  private val PlafondLissage = 3.0

  def evaluer(etat: EtatDetecteur, m: Mesure, p: Parametres): Evaluation = {
    val evolutions = m.capteurs.toSeq.sortBy(_._1).map { case (nom, valeur) =>
      val avant = etat.capteurs.getOrElse(nom, SuiviCapteur.vide)
      (nom, valeur, avant, suivre(avant, valeur, p))
    }
    val suivis = evolutions.map { case (nom, _, _, apres) => nom -> apres }.toMap

    val pics = evolutions.flatMap { case (nom, valeur, avant, _) => pic(m, nom, valeur, avant, p) }

    val enDerive = suivis.toSeq
      .map { case (nom, s) => nom -> s.derive }
      .filter { case (_, d) => math.abs(d) > p.seuilDerive }
      .sortBy { case (_, d) => -math.abs(d) }
    val nouvelleDerive = enDerive.size >= p.capteursDeriveMin && !etat.alertesEmises.contains(Derive)
    val derives = if (nouvelleDerive) Seq(derive(m, enDerive, suivis)) else Seq.empty

    val score = scoreSante(suivis.values.toSeq)
    val statut =
      if (suivis.values.exists(_.pret)) Statut.depuisScore(score) else Statut.Apprentissage

    Evaluation(
      EtatDetecteur(m.vie_id, m.cycle, etat.capteurs ++ suivis, etat.alertesEmises ++ derives.map(_.type_anomalie)),
      score,
      statut,
      pics ++ derives)
  }

  private[detection] def suivre(s: SuiviCapteur, valeur: Double, p: Parametres): SuiviCapteur =
    if (!s.pret) {
      val reference = s.reference :+ valeur
      if (reference.size < p.cyclesReference) s.copy(reference = reference)
      else {
        val (moyenne, ecartType) = Statistiques.moyenneEtEcartType(reference)
        SuiviCapteur(Seq.empty, pret = true, moyenne, ecartType, moyenne)
      }
    } else if (s.ecartType == 0) s
    else {
      val residu = (valeur - s.ewma) / s.ecartType
      val borne = math.max(-PlafondLissage, math.min(PlafondLissage, residu))
      s.copy(ewma = s.ewma + p.lissage * borne * s.ecartType)
    }

  private def pic(m: Mesure, nom: String, valeur: Double, s: SuiviCapteur, p: Parametres): Option[Anomalie] =
    if (!s.pret || s.ecartType == 0) None
    else {
      val ecart = (valeur - s.ewma) / s.ecartType
      if (math.abs(ecart) <= p.seuilPic) None
      else Some(Anomalie(m.machine_id, m.vie_id, m.cycle, Pic, nom, m.horodatage, valeur, s.ewma, ecart,
        if (math.abs(ecart) > 2 * p.seuilPic) Severite.Majeure else Severite.Mineure,
        "%s à %.2f pour %.2f attendu".formatLocal(Locale.ROOT, nom, valeur, s.ewma)))
    }

  private def derive(m: Mesure, enDerive: Seq[(String, Double)], suivis: Map[String, SuiviCapteur]): Anomalie = {
    val (nom, ecart) = enDerive.head
    val liste = enDerive.map { case (c, d) => "%s %+.1f".formatLocal(Locale.ROOT, c, d) }.mkString(", ")
    Anomalie(m.machine_id, m.vie_id, m.cycle, Derive, nom, m.horodatage, suivis(nom).ewma, suivis(nom).moyenne,
      ecart, Severite.Critique, s"${enDerive.size} capteurs en dérive : $liste")
  }

  /** 100 = conforme à la référence. On ignore le premier écart-type, qui relève du bruit normal. */
  private[detection] def scoreSante(suivis: Seq[SuiviCapteur]): Double =
    if (suivis.isEmpty) 100.0
    else {
      val exces = suivis.map(s => math.max(0.0, math.abs(s.derive) - 1.0)).sum / suivis.size
      100.0 * math.exp(-exces / 2)
    }
}
