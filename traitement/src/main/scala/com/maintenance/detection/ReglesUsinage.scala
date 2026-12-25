package com.maintenance.detection

import com.maintenance.modele._

import java.util.Locale

/**
 * Règles physiques pour les machines-outils. Les limites sont celles publiées avec le jeu AI4I 2020
 * (S. Matzka, 2020). Les relevés successifs portent sur des pièces différentes, une approche par
 * tendance n'aurait pas de sens ici.
 */
object ReglesUsinage {

  val Dissipation = "DISSIPATION_THERMIQUE"
  val Puissance = "PUISSANCE"
  val Surcharge = "SURCHARGE"
  val UsureOutil = "USURE_OUTIL"

  private val EcartTemperatureMin = 8.6
  private val VitesseMin = 1380.0
  private val PuissanceMin = 3500.0
  private val PuissanceMax = 9000.0
  private val UsureMax = 200.0
  private val LimiteSurcharge = Map("L" -> 11000.0, "M" -> 12000.0, "H" -> 13000.0)

  def evaluer(etat: EtatDetecteur, m: Mesure): Evaluation = {
    val defauts = Seq(dissipation(m), puissance(m), surcharge(m)).flatten
    // l'usure ne fait que croître : une seule alerte par outil suffit
    val usure = if (etat.alertesEmises.contains(UsureOutil)) None else usureOutil(m)
    val anomalies = defauts ++ usure

    val partUsure = m.capteurs.get("usure_min").map(u => math.min(1.0, u / UsureMax)).getOrElse(0.0)
    val score = math.max(0.0, 100.0 - 30.0 * partUsure - 50.0 * defauts.size)

    Evaluation(
      EtatDetecteur(m.vie_id, m.cycle, Map.empty, etat.alertesEmises ++ usure.map(_.type_anomalie)),
      score,
      Statut.depuisScore(score),
      anomalies)
  }

  private def dissipation(m: Mesure): Option[Anomalie] =
    for {
      air <- m.capteurs.get("temp_air_k")
      process <- m.capteurs.get("temp_process_k")
      vitesse <- m.capteurs.get("vitesse_rpm")
      ecart = process - air
      if ecart < EcartTemperatureMin && vitesse < VitesseMin
    } yield anomalie(m, Dissipation, "temp_process_k", ecart, EcartTemperatureMin, Severite.Critique,
      "écart air/process de %.1f K à %.0f tr/min".formatLocal(Locale.ROOT, ecart, vitesse))

  private def puissance(m: Mesure): Option[Anomalie] =
    for {
      couple <- m.capteurs.get("couple_nm")
      vitesse <- m.capteurs.get("vitesse_rpm")
      watts = couple * vitesse * 2 * math.Pi / 60
      if watts < PuissanceMin || watts > PuissanceMax
      limite = if (watts < PuissanceMin) PuissanceMin else PuissanceMax
    } yield anomalie(m, Puissance, "couple_nm", watts, limite, Severite.Critique,
      "puissance de %.0f W hors de [%.0f, %.0f]".formatLocal(Locale.ROOT, watts, PuissanceMin, PuissanceMax))

  private def surcharge(m: Mesure): Option[Anomalie] =
    for {
      variante <- m.variante
      limite <- LimiteSurcharge.get(variante)
      usure <- m.capteurs.get("usure_min")
      couple <- m.capteurs.get("couple_nm")
      effort = usure * couple
      if effort > limite
    } yield anomalie(m, Surcharge, "couple_nm", effort, limite, Severite.Critique,
      "effort de %.0f min.Nm pour une pièce %s".formatLocal(Locale.ROOT, effort, variante))

  private def usureOutil(m: Mesure): Option[Anomalie] =
    m.capteurs.get("usure_min").filter(_ >= UsureMax).map { usure =>
      anomalie(m, UsureOutil, "usure_min", usure, UsureMax, Severite.Majeure,
        "outil à changer après %.0f min".formatLocal(Locale.ROOT, usure))
    }

  private def anomalie(m: Mesure, regle: String, capteur: String, valeur: Double, limite: Double,
                       severite: String, detail: String): Anomalie =
    Anomalie(m.machine_id, m.vie_id, m.cycle, regle, capteur, m.horodatage, valeur, limite,
      valeur - limite, severite, detail)
}
