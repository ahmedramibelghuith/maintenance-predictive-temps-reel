package com.maintenance.flux

import com.maintenance.detection.{Detecteur, EtatDetecteur, Parametres}
import com.maintenance.modele.{Mesure, Resultat}
import com.maintenance.stockage.Postgres
import com.maintenance.{ConfigPostgres, ConfigS3, Configuration, Session}
import org.apache.spark.sql.functions._
import org.apache.spark.sql.streaming._
import org.apache.spark.sql.{DataFrame, Dataset, SparkSession}

/**
 * Application Spark Structured Streaming. Cinq requêtes lisent le même topic, chacune avec son
 * checkpoint : une sortie en panne n'empêche pas de reprendre les autres là où elles en étaient.
 */
object PipelineTempsReel {

  def main(args: Array[String]): Unit = {
    val config = Configuration.flux(sys.env)
    val postgres = Configuration.postgres(sys.env)
    val s3 = Configuration.s3(sys.env)
    val spark = Session.ouvrir("maintenance-temps-reel", s3)

    val decodes = LectureMesures.decoder(lireKafka(spark, config))
    val mesures = LectureMesures.valides(decodes)

    detection(mesures, config, postgres)
    agregats(mesures, config, postgres)
    veriteTerrain(mesures, config, postgres)
    archive(mesures, config, s3)
    rejets(decodes, config)

    // si une requête tombe, on arrête tout : Docker relance le conteneur et chaque requête reprend
    spark.streams.awaitAnyTermination()
  }

  private def lireKafka(spark: SparkSession, config: Configuration): DataFrame =
    spark.readStream
      .format("kafka")
      .option("kafka.bootstrap.servers", config.kafka)
      .option("subscribe", config.topicMesures)
      .option("startingOffsets", "earliest")
      .option("maxOffsetsPerTrigger", config.offsetsMaxParLot)
      .option("failOnDataLoss", "false")
      .load()

  def detecter(mesures: Dataset[Mesure], parametres: Parametres): Dataset[Resultat] = {
    import mesures.sparkSession.implicits._
    mesures
      .groupByKey(_.machine_id)
      .flatMapGroupsWithState[EtatDetecteur, Resultat](OutputMode.Update(), GroupStateTimeout.NoTimeout()) {
        (_: String, lot: Iterator[Mesure], etat: GroupState[EtatDetecteur]) =>
          val (nouvelEtat, resultat) = Detecteur.traiter(etat.getOption, lot.toSeq, parametres)
          nouvelEtat.foreach(etat.update)
          Iterator(resultat)
      }
  }

  private def detection(mesures: Dataset[Mesure], config: Configuration, pg: ConfigPostgres): StreamingQuery = {
    val ecrire: (Dataset[Resultat], Long) => Unit = (lot, _) => {
      lot.persist()
      try {
        val etats = lot.select(explode(col("etats")).as("e")).select("e.*")
        Postgres.upsert(etats, "sante_historique", Seq("machine_id", "vie_id", "cycle"), pg)
        Postgres.upsert(derniersEtats(lot), "etat_machines", Seq("machine_id"), pg)

        val anomalies = lot.select(explode(col("anomalies")).as("a")).select("a.*")
        Postgres.upsert(anomalies, "anomalies",
          Seq("machine_id", "vie_id", "cycle", "type_anomalie", "capteur"), pg)
        anomalies
          .select(col("machine_id").as("key"), to_json(struct(col("*"))).as("value"))
          .write
          .format("kafka")
          .option("kafka.bootstrap.servers", config.kafka)
          .option("topic", config.topicAnomalies)
          .save()
      } finally lot.unpersist()
      ()
    }
    detecter(mesures, config.detection).writeStream
      .queryName("detection")
      .outputMode(OutputMode.Update())
      .option("checkpointLocation", s"${config.checkpoints}/detection")
      .trigger(Trigger.ProcessingTime(config.declencheur))
      .foreachBatch(ecrire)
      .start()
  }

  /** Une ligne de résultat correspond à une machine, et ses états sont déjà dans l'ordre. */
  def derniersEtats(resultats: Dataset[Resultat]): DataFrame =
    resultats.where(size(col("etats")) > 0).select(element_at(col("etats"), -1).as("e")).select("e.*")

  private def agregats(mesures: Dataset[Mesure], config: Configuration, pg: ConfigPostgres): StreamingQuery =
    versPostgres(Agregats.parMinute(mesures), "agregats", "mesures_agregees",
      Seq("machine_id", "capteur", "fenetre_debut"), config, pg)

  private def veriteTerrain(mesures: Dataset[Mesure], config: Configuration, pg: ConfigPostgres): StreamingQuery =
    versPostgres(evenementsReels(mesures), "verite_terrain", "verite_terrain",
      Seq("machine_id", "vie_id", "cycle", "type_evenement"), config, pg)

  def evenementsReels(mesures: Dataset[Mesure]): DataFrame =
    mesures
      .withColumn("type_evenement", explode(array_compact(array(
        when(col("panne"), "PANNE"),
        when(col("capteur_injecte").isNotNull, "PIC_INJECTE")))))
      .select(
        col("machine_id"), col("vie_id"), col("cycle"), col("type_evenement"), col("source"), col("horodatage"),
        when(col("type_evenement") === "PIC_INJECTE", col("capteur_injecte")).as("capteur"))

  private def versPostgres(df: DataFrame, nom: String, table: String, cle: Seq[String],
                           config: Configuration, pg: ConfigPostgres): StreamingQuery = {
    val ecrire: (DataFrame, Long) => Unit = (lot, _) => Postgres.upsert(lot, table, cle, pg)
    df.writeStream
      .queryName(nom)
      .outputMode(OutputMode.Update())
      .option("checkpointLocation", s"${config.checkpoints}/$nom")
      .trigger(Trigger.ProcessingTime(config.declencheur))
      .foreachBatch(ecrire)
      .start()
  }

  private def archive(mesures: Dataset[Mesure], config: Configuration, s3: ConfigS3): StreamingQuery =
    mesures
      .withColumn("jour", to_date(col("horodatage")))
      .writeStream
      .queryName("archive")
      .format("parquet")
      .partitionBy("jour", "source")
      .option("path", s3.brut)
      .option("checkpointLocation", s"${config.checkpoints}/archive")
      .trigger(Trigger.ProcessingTime(config.declencheurArchive))
      .start()

  private def rejets(decodes: DataFrame, config: Configuration): StreamingQuery =
    LectureMesures.rejets(decodes).writeStream
      .queryName("rejets")
      .format("kafka")
      .option("kafka.bootstrap.servers", config.kafka)
      .option("topic", config.topicRejets)
      .option("checkpointLocation", s"${config.checkpoints}/rejets")
      .trigger(Trigger.ProcessingTime(config.declencheur))
      .start()
}
