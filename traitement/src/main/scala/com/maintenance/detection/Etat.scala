package com.maintenance.detection

/**
 * @param cyclesReference   cycles de début de vie utilisés pour apprendre le comportement sain
 * @param lissage           poids de la dernière valeur dans la moyenne mobile exponentielle
 * @param seuilPic          écart instantané toléré, en écarts-types
 * @param seuilDerive       écart de la moyenne mobile toléré, en écarts-types
 * @param capteursDeriveMin nombre de capteurs qui doivent dériver ensemble pour lever une alerte
 */
final case class Parametres(
    cyclesReference: Int = 30,
    lissage: Double = 0.2,
    seuilPic: Double = 8.0,
    seuilDerive: Double = 3.0,
    capteursDeriveMin: Int = 3)

/** Suivi d'un capteur. `reference` se remplit pendant l'apprentissage puis est vidée. */
final case class SuiviCapteur(
    reference: Seq[Double],
    pret: Boolean,
    moyenne: Double,
    ecartType: Double,
    ewma: Double) {

  /** Écart normalisé de la tendance par rapport au comportement sain. */
  def derive: Double = if (pret && ecartType > 0) (ewma - moyenne) / ecartType else 0.0
}

object SuiviCapteur {
  val vide: SuiviCapteur = SuiviCapteur(Seq.empty, pret = false, 0.0, 0.0, 0.0)
}

/** État conservé par Spark pour chaque machine, remis à zéro à chaque nouvelle vie. */
final case class EtatDetecteur(
    vieId: String,
    cycle: Int,
    capteurs: Map[String, SuiviCapteur],
    alertesEmises: Seq[String])

object EtatDetecteur {
  def nouveau(vieId: String): EtatDetecteur = EtatDetecteur(vieId, 0, Map.empty, Seq.empty)
}
