package com.maintenance

import org.apache.spark.sql.SparkSession

object Session {

  def ouvrir(nom: String, s3: ConfigS3): SparkSession = {
    val base = SparkSession.builder()
      .appName(nom)
      .config("spark.sql.session.timeZone", "UTC")
      // lit AWS_ACCESS_KEY_ID et AWS_SECRET_ACCESS_KEY, ou le rôle IAM sur AWS
      .config("spark.hadoop.fs.s3a.aws.credentials.provider",
        "com.amazonaws.auth.DefaultAWSCredentialsProviderChain")

    s3.endpoint.fold(base) { adresse =>
      base
        .config("spark.hadoop.fs.s3a.endpoint", adresse)
        .config("spark.hadoop.fs.s3a.path.style.access", "true")
        .config("spark.hadoop.fs.s3a.connection.ssl.enabled", adresse.startsWith("https").toString)
    }.getOrCreate()
  }
}
