package com.maintenance.flux

import com.maintenance.Donnees._
import com.maintenance.detection.{DetecteurTurbine, Parametres}
import com.maintenance.lot.HistoriqueJournalier
import com.maintenance.modele.{Mesure, Resultat}
import com.maintenance.stockage.Postgres
import org.apache.spark.sql.functions._
import org.apache.spark.sql.{SQLContext, SparkSession}
import org.apache.spark.sql.execution.streaming.MemoryStream
import org.scalatest.BeforeAndAfterAll
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class PipelineSpec extends AnyFunSuite with Matchers with BeforeAndAfterAll {

  private lazy val spark: SparkSession = SparkSession.builder()
    .master("local[2]")
    .appName("tests")
    .config("spark.ui.enabled", "false")
    .config("spark.sql.shuffle.partitions", "2")
    .config("spark.sql.session.timeZone", "UTC")
    .getOrCreate()

  override def afterAll(): Unit = spark.stop()

  private val valide =
    """{"machine_id":"TURB-01","source":"TURBINE","vie_id":"v1","cycle":3,
      |"horodatage":"2025-01-06T08:00:00.123456Z","variante":null,"capteurs":{"T24":641.8,"T30":1589},
      |"panne":true,"capteur_injecte":"T24"}""".stripMargin.replace("\n", "")

  test("un message valide est décodé") {
    val s = spark
    import s.implicits._
    val decodes = LectureMesures.decoder(Seq(valide).toDF("value"))
    val Array(m) = LectureMesures.valides(decodes).collect()
    m.machine_id shouldBe "TURB-01"
    m.capteurs shouldBe Map("T24" -> 641.8, "T30" -> 1589.0)
    m.variante shouldBe None
    m.horodatage.toInstant.toString should startWith("2025-01-06T08:00:00.123")
    LectureMesures.rejets(decodes).count() shouldBe 0
  }

  test("les messages inexploitables sont rejetés avec leur motif") {
    val s = spark
    import s.implicits._
    val messages = Seq(
      "pas du json",
      valide.replace("\"TURBINE\"", "\"AUTRE\""),
      valide.replace("\"cycle\":3", "\"cycle\":0"),
      valide.replace("2025-01-06T08:00:00.123456Z", "hier"),
      valide.replace("""{"T24":641.8,"T30":1589}""", "{}"),
      valide.replace("641.8", "null"))
    val decodes = LectureMesures.decoder(messages.toDF("value"))
    LectureMesures.valides(decodes).count() shouldBe 0
    decodes.select("motif").as[String].collect().toSeq shouldBe Seq(
      "json illisible ou machine_id absent", "source inconnue", "cycle invalide",
      "horodatage invalide", "aucun capteur", "valeur de capteur invalide")
  }

  test("la détection garde son état d'un micro-lot à l'autre") {
    val s = spark
    import s.implicits._
    implicit val contexte: SQLContext = spark.sqlContext
    val entree = MemoryStream[Mesure]
    val requete = PipelineTempsReel.detecter(entree.toDS(), Parametres())
      .writeStream.format("memory").queryName("resultats").outputMode("update").start()
    try {
      entree.addData(saines(1 to 40))
      requete.processAllAvailable()
      val m = saines(41 to 41).head
      entree.addData(m.copy(capteurs = m.capteurs.updated("c", 130.0)))
      requete.processAllAvailable()
    } finally requete.stop()

    val resultats = spark.table("resultats").as[Resultat]
    resultats.collect().flatMap(_.anomalies).map(a => (a.type_anomalie, a.capteur, a.cycle)).toSeq shouldBe
      Seq((DetecteurTurbine.Pic, "c", 41))
    PipelineTempsReel.derniersEtats(resultats).select(max("cycle")).as[Int].first() shouldBe 41
  }

  test("pannes et pics injectés alimentent la vérité terrain") {
    val s = spark
    import s.implicits._
    val base = saines(1 to 3)
    val mesures = Seq(base(0), base(1).copy(capteur_injecte = Some("a")),
      base(2).copy(panne = true, capteur_injecte = Some("b"))).toDS()
    PipelineTempsReel.evenementsReels(mesures)
      .select("cycle", "type_evenement", "capteur").as[(Int, String, Option[String])].collect().toSet shouldBe Set(
      (2, "PIC_INJECTE", Some("a")), (3, "PANNE", None), (3, "PIC_INJECTE", Some("b")))
  }

  test("les agrégats sont calculés par minute") {
    val s = spark
    import s.implicits._
    val lignes = Agregats.parMinute(saines(1 to 90).toDS())
      .where(col("capteur") === "a").orderBy("fenetre_debut")
      .select("nb_mesures", "minimum", "maximum").as[(Long, Double, Double)].collect().toSeq
    lignes shouldBe Seq((59L, 99.0, 101.0), (31L, 99.0, 101.0))
  }

  test("le résumé journalier ignore les doublons") {
    val s = spark
    import s.implicits._
    val brut = (saines(1 to 10) ++ saines(1 to 10)).toDS().withColumn("jour", to_date(col("horodatage")))
    val Array(ligne) = HistoriqueJournalier.resumer(HistoriqueJournalier.dedoublonner(brut))
      .where(col("capteur") === "a").select("nb_mesures", "moyenne").as[(Long, Double)].collect()
    ligne shouldBe ((10L, 100.0))
  }

  test("la requête d'écriture est idempotente") {
    Postgres.requeteUpsert("t", Seq("id", "valeur"), Seq("id")) shouldBe
      "INSERT INTO t (id, valeur) VALUES (?, ?) ON CONFLICT (id) DO UPDATE SET valeur = EXCLUDED.valeur"
    Postgres.requeteUpsert("t", Seq("id"), Seq("id")) should endWith("DO NOTHING")
  }
}
