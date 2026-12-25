package com.maintenance.detection

import com.maintenance.Donnees._
import com.maintenance.modele.{Severite, Statut}
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class DetecteurTurbineSpec extends AnyFunSuite with Matchers {

  private val p = Parametres()

  test("une machine saine ne déclenche rien") {
    val (_, r) = Detecteur.traiter(None, saines(1 to 100), p)
    r.anomalies shouldBe empty
    r.etats should have size 100
    r.etats.head.statut shouldBe Statut.Apprentissage
    r.etats.last.statut shouldBe Statut.Normal
    r.etats.last.score_sante shouldBe 100.0
  }

  test("un pic est signalé sur le bon capteur sans perturber la suite") {
    val saine = turbine(41, Map("a" -> 99.0, "b" -> 101.0, "c" -> 99.0, "d" -> 101.0))
    val avecPic = saine.copy(capteurs = saine.capteurs.updated("b", 120.0))
    val (_, r) = Detecteur.traiter(None, saines(1 to 40) ++ Seq(avecPic) ++ saines(42 to 80), p)

    r.anomalies.map(a => (a.type_anomalie, a.capteur, a.cycle)) shouldBe
      Seq((DetecteurTurbine.Pic, "b", 41))
    r.anomalies.head.severite shouldBe Severite.Majeure
  }

  test("un pic pendant l'apprentissage ne rend pas le capteur aveugle") {
    val mesures = saines(1 to 60)
    def fausser(cycle: Int) = {
      val m = mesures(cycle - 1)
      m.copy(capteurs = m.capteurs.updated("a", 150.0))
    }
    val serie = mesures.updated(9, fausser(10)).updated(49, fausser(50))
    val (_, r) = Detecteur.traiter(None, serie, p)
    r.anomalies.map(_.cycle) shouldBe Seq(50)
  }

  test("une dérive commune à plusieurs capteurs lève une seule alerte") {
    val derive = saines(31 to 90).map { m =>
      m.copy(capteurs = m.capteurs.map { case (c, v) => c -> (v + (m.cycle - 30) * 0.2) })
    }
    val (_, r) = Detecteur.traiter(None, saines(1 to 30) ++ derive, p)

    r.anomalies.map(_.type_anomalie) shouldBe Seq(DetecteurTurbine.Derive)
    r.anomalies.head.severite shouldBe Severite.Critique
    r.etats.last.score_sante should be < 40.0
    r.etats.last.statut shouldBe Statut.Critique
  }

  test("la dérive d'un seul capteur ne suffit pas") {
    val derive = saines(31 to 90).map { m =>
      m.copy(capteurs = m.capteurs.updated("a", m.capteurs("a") + (m.cycle - 30) * 0.2))
    }
    val (_, r) = Detecteur.traiter(None, saines(1 to 30) ++ derive, p)
    r.anomalies shouldBe empty
  }

  test("le découpage en micro-lots ne change pas le résultat") {
    val derive = saines(31 to 80).map { m =>
      m.copy(capteurs = m.capteurs.map { case (c, v) => c -> (v + (m.cycle - 30) * 0.2) })
    }
    val serie = saines(1 to 30) ++ derive
    val (_, enUneFois) = Detecteur.traiter(None, serie, p)
    val parLots = serie.grouped(7).foldLeft((Option.empty[EtatDetecteur], Seq.empty[String])) {
      case ((etat, vus), lot) =>
        val (suivant, r) = Detecteur.traiter(etat, lot, p)
        (suivant, vus ++ r.anomalies.map(_.toString))
    }
    parLots._2 shouldBe enUneFois.anomalies.map(_.toString)
  }

  test("les mesures déjà traitées sont ignorées") {
    val (etat, _) = Detecteur.traiter(None, saines(1 to 40), p)
    val (_, r) = Detecteur.traiter(etat, saines(35 to 42), p)
    r.etats.map(_.cycle) shouldBe Seq(41, 42)
  }

  test("une nouvelle vie dans le même lot repart en apprentissage") {
    val lot = saines(1 to 40) ++ saines(1 to 5, vie = "vie-2", decalage = 100)
    val (etat, r) = Detecteur.traiter(None, scala.util.Random.shuffle(lot), p)
    etat.map(e => (e.vieId, e.cycle)) shouldBe Some(("vie-2", 5))
    r.etats.last.statut shouldBe Statut.Apprentissage
    r.etats should have size 45
  }

  test("un capteur constant est ignoré") {
    val constant = (1 to 40).map(c => turbine(c, Map("a" -> 10.0)))
    val (_, r) = Detecteur.traiter(None, constant :+ turbine(41, Map("a" -> 50.0)), p)
    r.anomalies shouldBe empty
  }
}
