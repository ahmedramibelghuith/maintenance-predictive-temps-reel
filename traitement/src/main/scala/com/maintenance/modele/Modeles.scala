package com.maintenance.modele

import java.sql.Timestamp

// Les champs sont en snake_case parce qu'ils correspondent directement au JSON et aux colonnes SQL.

final case class Mesure(
    machine_id: String,
    source: String,
    vie_id: String,
    cycle: Int,
    horodatage: Timestamp,
    variante: Option[String],
    capteurs: Map[String, Double],
    panne: Boolean,
    capteur_injecte: Option[String])

final case class Anomalie(
    machine_id: String,
    vie_id: String,
    cycle: Int,
    type_anomalie: String,
    capteur: String,
    horodatage: Timestamp,
    valeur: Double,
    attendu: Double,
    ecart: Double,
    severite: String,
    detail: String)

final case class EtatMachine(
    machine_id: String,
    vie_id: String,
    cycle: Int,
    source: String,
    horodatage: Timestamp,
    score_sante: Double,
    statut: String)

/** Sortie du détecteur pour une machine et un micro-lot. */
final case class Resultat(etats: Seq[EtatMachine], anomalies: Seq[Anomalie])

object Source {
  val Turbine = "TURBINE"
  val MachineOutil = "MACHINE_OUTIL"
  val Toutes: Seq[String] = Seq(Turbine, MachineOutil)
}

object Severite {
  val Mineure = "MINEURE"
  val Majeure = "MAJEURE"
  val Critique = "CRITIQUE"
}

object Statut {
  val Apprentissage = "APPRENTISSAGE"
  val Normal = "NORMAL"
  val Surveillance = "SURVEILLANCE"
  val Critique = "CRITIQUE"

  def depuisScore(score: Double): String =
    if (score >= 70) Normal else if (score >= 40) Surveillance else Critique
}
