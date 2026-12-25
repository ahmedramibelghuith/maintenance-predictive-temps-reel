package com.maintenance

import com.maintenance.modele.{Mesure, Source}

import java.sql.Timestamp
import java.time.Instant

/** Fabriques de mesures partagées par les tests. */
object Donnees {

  private val Debut = Instant.parse("2025-01-06T08:00:00Z")

  def instant(secondes: Long): Timestamp = Timestamp.from(Debut.plusSeconds(secondes))

  def turbine(cycle: Int, capteurs: Map[String, Double], vie: String = "vie-1", decalage: Long = 0): Mesure =
    Mesure("TURB-01", Source.Turbine, vie, cycle, instant(decalage + cycle), None, capteurs,
      panne = false, None)

  def outil(cycle: Int, air: Double = 300, process: Double = 310, vitesse: Double = 1500,
            couple: Double = 40, usure: Double = 10, variante: String = "M"): Mesure =
    Mesure("CNC-01", Source.MachineOutil, "vie-1", cycle, instant(cycle.toLong), Some(variante),
      Map("temp_air_k" -> air, "temp_process_k" -> process, "vitesse_rpm" -> vitesse,
        "couple_nm" -> couple, "usure_min" -> usure),
      panne = false, None)

  /** Quatre capteurs qui oscillent autour de 100 avec une amplitude de 1. */
  def saines(cycles: Range, vie: String = "vie-1", decalage: Long = 0): Seq[Mesure] =
    cycles.map { c =>
      val bruit = if (c % 2 == 0) 1.0 else -1.0
      turbine(c, Map("a" -> (100 + bruit), "b" -> (100 - bruit), "c" -> (100 + bruit), "d" -> (100 - bruit)),
        vie, decalage)
    }
}
