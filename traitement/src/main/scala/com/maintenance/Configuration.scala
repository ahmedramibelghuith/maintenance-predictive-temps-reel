package com.maintenance

import com.maintenance.detection.Parametres

final case class ConfigPostgres(url: String, utilisateur: String, motDePasse: String)

final case class ConfigS3(endpoint: Option[String], bucket: String) {
  def brut: String = s"s3a://$bucket/brut"
  def historique: String = s"s3a://$bucket/historique"
}

final case class Configuration(
    kafka: String,
    topicMesures: String,
    topicAnomalies: String,
    topicRejets: String,
    checkpoints: String,
    declencheur: String,
    declencheurArchive: String,
    offsetsMaxParLot: Long,
    detection: Parametres)

/** Toute la configuration vient de l'environnement : aucun secret ni adresse dans le code. */
object Configuration {

  type Env = Map[String, String]

  def flux(env: Env): Configuration = {
    val defaut = Parametres()
    Configuration(
      kafka = requis(env, "KAFKA_BOOTSTRAP_SERVERS"),
      topicMesures = env.getOrElse("TOPIC_MESURES", "capteurs.mesures"),
      topicAnomalies = env.getOrElse("TOPIC_ANOMALIES", "capteurs.anomalies"),
      topicRejets = env.getOrElse("TOPIC_REJETS", "capteurs.rejets"),
      checkpoints = env.getOrElse("DOSSIER_CHECKPOINTS", "/checkpoints"),
      declencheur = env.getOrElse("DECLENCHEUR", "5 seconds"),
      declencheurArchive = env.getOrElse("DECLENCHEUR_ARCHIVE", "1 minute"),
      offsetsMaxParLot = env.getOrElse("OFFSETS_MAX_PAR_LOT", "20000").toLong,
      detection = Parametres(
        cyclesReference = env.get("CYCLES_REFERENCE").map(_.toInt).getOrElse(defaut.cyclesReference),
        lissage = env.get("LISSAGE_EWMA").map(_.toDouble).getOrElse(defaut.lissage),
        seuilPic = env.get("SEUIL_PIC").map(_.toDouble).getOrElse(defaut.seuilPic),
        seuilDerive = env.get("SEUIL_DERIVE").map(_.toDouble).getOrElse(defaut.seuilDerive),
        capteursDeriveMin = env.get("CAPTEURS_DERIVE_MIN").map(_.toInt).getOrElse(defaut.capteursDeriveMin)))
  }

  def postgres(env: Env): ConfigPostgres = ConfigPostgres(
    url = s"jdbc:postgresql://${requis(env, "POSTGRES_HOTE")}:${env.getOrElse("POSTGRES_PORT", "5432")}/${requis(env, "POSTGRES_DB")}",
    utilisateur = requis(env, "POSTGRES_USER"),
    motDePasse = requis(env, "POSTGRES_PASSWORD"))

  /** S3_ENDPOINT vide signifie qu'on parle au vrai S3 d'AWS. */
  def s3(env: Env): ConfigS3 =
    ConfigS3(env.get("S3_ENDPOINT").map(_.trim).filter(_.nonEmpty), requis(env, "S3_BUCKET"))

  private def requis(env: Env, nom: String): String =
    env.get(nom).filter(_.nonEmpty).getOrElse(
      throw new IllegalArgumentException(s"Variable d'environnement manquante : $nom"))
}
