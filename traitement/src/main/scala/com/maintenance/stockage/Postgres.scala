package com.maintenance.stockage

import com.maintenance.ConfigPostgres
import org.apache.spark.sql.{DataFrame, Row}

import java.sql.{Connection, DriverManager}

/**
 * Écriture par INSERT ... ON CONFLICT. Le connecteur JDBC de Spark ne sait qu'ajouter ou écraser,
 * or Spark peut rejouer un micro-lot après un arrêt : l'écriture doit être idempotente.
 */
object Postgres {

  private val TailleLot = 500

  def requeteUpsert(table: String, colonnes: Seq[String], cle: Seq[String]): String = {
    val aMettreAJour = colonnes.filterNot(cle.contains)
    val conflit =
      if (aMettreAJour.isEmpty) "DO NOTHING"
      else aMettreAJour.map(c => s"$c = EXCLUDED.$c").mkString("DO UPDATE SET ", ", ", "")
    s"INSERT INTO $table (${colonnes.mkString(", ")}) VALUES (${colonnes.map(_ => "?").mkString(", ")}) " +
      s"ON CONFLICT (${cle.mkString(", ")}) $conflit"
  }

  def upsert(df: DataFrame, table: String, cle: Seq[String], config: ConfigPostgres): Unit = {
    val sql = requeteUpsert(table, df.columns.toSeq, cle)
    val nbColonnes = df.columns.length
    val ecrire: Iterator[Row] => Unit = lignes =>
      if (lignes.hasNext) avecConnexion(config) { connexion =>
        val instruction = connexion.prepareStatement(sql)
        lignes.grouped(TailleLot).foreach { lot =>
          lot.foreach { ligne =>
            (0 until nbColonnes).foreach(i => instruction.setObject(i + 1, ligne.get(i)))
            instruction.addBatch()
          }
          instruction.executeBatch()
        }
      }
    df.foreachPartition(ecrire)
  }

  private def avecConnexion(config: ConfigPostgres)(action: Connection => Unit): Unit = {
    val connexion = DriverManager.getConnection(config.url, config.utilisateur, config.motDePasse)
    try {
      connexion.setAutoCommit(false)
      action(connexion)
      connexion.commit()
    } catch {
      case e: Throwable =>
        connexion.rollback()
        throw e
    } finally connexion.close()
  }
}
