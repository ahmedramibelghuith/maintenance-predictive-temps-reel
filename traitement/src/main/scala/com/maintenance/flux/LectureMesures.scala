package com.maintenance.flux

import com.maintenance.modele.{Mesure, Source}
import org.apache.spark.sql.functions._
import org.apache.spark.sql.types._
import org.apache.spark.sql.{Column, DataFrame, Dataset}

/** Décodage et contrôle des messages Kafka. */
object LectureMesures {

  val Schema: StructType = StructType(Seq(
    StructField("machine_id", StringType),
    StructField("source", StringType),
    StructField("vie_id", StringType),
    StructField("cycle", IntegerType),
    StructField("horodatage", TimestampType),
    StructField("variante", StringType),
    StructField("capteurs", MapType(StringType, DoubleType)),
    StructField("panne", BooleanType),
    StructField("capteur_injecte", StringType)))

  /** Premier défaut rencontré, ou null si le message est exploitable. */
  private val motifRejet: Column =
    when(col("m").isNull || col("m.machine_id").isNull, "json illisible ou machine_id absent")
      .when(col("m.vie_id").isNull, "vie_id absent")
      .when(col("m.source").isNull || !col("m.source").isin(Source.Toutes: _*), "source inconnue")
      .when(col("m.cycle").isNull || col("m.cycle") < 1, "cycle invalide")
      .when(col("m.horodatage").isNull, "horodatage invalide")
      .when(col("m.capteurs").isNull || size(col("m.capteurs")) === 0, "aucun capteur")
      .when(exists(map_values(col("m.capteurs")), v => v.isNull || isnan(v)), "valeur de capteur invalide")

  /** Attend une colonne `value` binaire ou texte, telle que fournie par la source Kafka. */
  def decoder(kafka: DataFrame): DataFrame =
    kafka
      .select(col("value").cast(StringType).as("brut"))
      .withColumn("m", from_json(col("brut"), Schema))
      .withColumn("motif", motifRejet)

  def valides(decodes: DataFrame): Dataset[Mesure] = {
    import decodes.sparkSession.implicits._
    decodes
      .where(col("motif").isNull)
      .select("m.*")
      .withColumn("panne", coalesce(col("panne"), lit(false)))
      .as[Mesure]
  }

  def rejets(decodes: DataFrame): DataFrame =
    decodes
      .where(col("motif").isNotNull)
      .select(to_json(struct(col("motif"), col("brut"), current_timestamp().as("rejete_le"))).as("value"))
}
