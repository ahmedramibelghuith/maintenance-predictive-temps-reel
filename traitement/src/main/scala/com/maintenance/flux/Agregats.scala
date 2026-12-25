package com.maintenance.flux

import com.maintenance.modele.Mesure
import org.apache.spark.sql.functions._
import org.apache.spark.sql.{DataFrame, Dataset}

object Agregats {

  /** Statistiques par machine, capteur et minute. */
  def parMinute(mesures: Dataset[Mesure]): DataFrame =
    mesures
      .withWatermark("horodatage", "2 minutes")
      .select(col("machine_id"), col("horodatage"), explode(col("capteurs")).as(Seq("capteur", "valeur")))
      .groupBy(window(col("horodatage"), "1 minute"), col("machine_id"), col("capteur"))
      .agg(
        count(lit(1)).as("nb_mesures"),
        min("valeur").as("minimum"),
        max("valeur").as("maximum"),
        avg("valeur").as("moyenne"),
        coalesce(stddev_samp("valeur"), lit(0.0)).as("ecart_type"))
      .select(
        col("machine_id"), col("capteur"), col("window.start").as("fenetre_debut"),
        col("nb_mesures"), col("minimum"), col("maximum"), col("moyenne"), col("ecart_type"))
}
