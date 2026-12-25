package com.maintenance.detection

import com.maintenance.Donnees._
import com.maintenance.modele.Mesure
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ReglesUsinageSpec extends AnyFunSuite with Matchers {

  private def types(mesures: Mesure*): Seq[String] =
    Detecteur.traiter(None, mesures, Parametres())._2.anomalies.map(_.type_anomalie)

  test("un point de fonctionnement normal ne déclenche rien") {
    types(outil(1)) shouldBe empty
  }

  test("dissipation thermique : il faut un faible écart de température et une vitesse basse") {
    types(outil(1, process = 308, vitesse = 1300, couple = 50)) shouldBe Seq(ReglesUsinage.Dissipation)
    types(outil(1, process = 308, vitesse = 1500)) shouldBe empty
    types(outil(1, process = 310, vitesse = 1300, couple = 50)) shouldBe empty
  }

  test("puissance trop faible ou trop forte") {
    types(outil(1, vitesse = 1500, couple = 15)) shouldBe Seq(ReglesUsinage.Puissance)
    types(outil(1, vitesse = 1500, couple = 65)) shouldBe Seq(ReglesUsinage.Puissance)
  }

  test("la limite de surcharge dépend de la gamme de la pièce") {
    types(outil(1, couple = 57.5, vitesse = 1400, usure = 195, variante = "L")) shouldBe Seq(ReglesUsinage.Surcharge)
    types(outil(1, couple = 57.5, vitesse = 1400, usure = 195, variante = "M")) shouldBe empty
  }

  test("l'usure n'est signalée qu'une fois par outil") {
    types(outil(1, usure = 198), outil(2, usure = 201), outil(3, usure = 204)) shouldBe Seq(ReglesUsinage.UsureOutil)
  }
}
