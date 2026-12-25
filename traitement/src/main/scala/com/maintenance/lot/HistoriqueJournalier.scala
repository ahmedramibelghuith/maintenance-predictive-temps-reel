package com.maintenance.lot

import com.maintenance.stockage.Postgres
import com.maintenance.{Configuration, Session}
import org.apache.spark.sql.functions._
import org.apache.spark.sql.{DataFrame, SaveMode}
import org.slf4j.LoggerFactory

import java.sql.Date
import java.time.LocalDate

/**
 * Traitement quotidien lancé par Airflow : relit le brut d'une journée sur S3, le dédoublonne, le
 * réécrit en peu de fichiers et calcule un résumé par capteur. Relançable sans effet de bord.
 */
object HistoriqueJournalier {

  private val log = LoggerFactory.getLogger(getClass)

  def main(args: Array[String]): Unit = {
    val jour = args match {
      case Array("--jour", valeur) => LocalDate.parse(valeur)
      case _ => throw new IllegalArgumentException("Usage : HistoriqueJournalier --jour AAAA-MM-JJ")
    }
    val pg = Configuration.postgres(sys.env)
    val s3 = Configuration.s3(sys.env)
    val spark = Session.ouvrir(s"historique-$jour", s3)
    try {
      val brut = spark.read.parquet(s3.brut).where(col("jour") === lit(Date.valueOf(jour)))
      val mesures = dedoublonner(brut).persist()
      val nbLignes = mesures.count()
      log.info(s"$nbLignes mesures pour le $jour")

      if (nbLignes > 0) {
        mesures.drop("jour")
          .repartition(1, col("source"))
          .sortWithinPartitions("source", "machine_id", "horodatage")
          .write
          .mode(SaveMode.Overwrite)
          .partitionBy("source")
          .parquet(s"${s3.historique}/jour=$jour")
        Postgres.upsert(resumer(mesures), "resume_journalier", Seq("jour", "machine_id", "capteur"), pg)
      }

      // écrit en dernier : la purge Airflow s'appuie sur cette ligne pour savoir que S3 est à jour
      val journal = spark.range(1).select(
        lit(Date.valueOf(jour)).as("jour"), lit(nbLignes).as("nb_mesures"), current_timestamp().as("archive_le"))
      Postgres.upsert(journal, "journal_archivage", Seq("jour"), pg)
    } finally spark.stop()
  }

  def dedoublonner(brut: DataFrame): DataFrame =
    brut.dropDuplicates("machine_id", "vie_id", "cycle")

  def resumer(mesures: DataFrame): DataFrame =
    mesures
      .select(col("jour"), col("machine_id"), explode(col("capteurs")).as(Seq("capteur", "valeur")))
      .groupBy("jour", "machine_id", "capteur")
      .agg(
        count(lit(1)).as("nb_mesures"),
        min("valeur").as("minimum"),
        max("valeur").as("maximum"),
        avg("valeur").as("moyenne"),
        expr("percentile_approx(valeur, 0.5)").as("mediane"),
        coalesce(stddev_samp("valeur"), lit(0.0)).as("ecart_type"))
}
