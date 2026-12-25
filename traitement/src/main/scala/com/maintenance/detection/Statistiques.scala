package com.maintenance.detection

object Statistiques {

  /** Rapport entre l'écart absolu médian et l'écart-type pour une loi normale. */
  private val FacteurMad = 1.4826
  private val SeuilRejet = 6.0

  def mediane(valeurs: Seq[Double]): Double = {
    val v = valeurs.sorted
    val milieu = v.size / 2
    if (v.size % 2 == 1) v(milieu) else (v(milieu - 1) + v(milieu)) / 2
  }

  /**
   * Moyenne et écart-type après retrait des valeurs aberrantes. Sans ce filtre, un seul pic pendant
   * l'apprentissage gonfle l'écart-type et rend le capteur aveugle pour toute la vie de la machine.
   */
  def moyenneEtEcartType(valeurs: Seq[Double]): (Double, Double) = {
    val centre = mediane(valeurs)
    val mad = FacteurMad * mediane(valeurs.map(v => math.abs(v - centre)))
    val gardees = if (mad == 0) valeurs else valeurs.filter(v => math.abs(v - centre) <= SeuilRejet * mad)
    val moyenne = gardees.sum / gardees.size
    val variance =
      if (gardees.size < 2) 0.0
      else gardees.map(v => math.pow(v - moyenne, 2)).sum / (gardees.size - 1)
    (moyenne, math.sqrt(variance))
  }
}
