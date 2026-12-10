package fr.seineshop.jobs

import fr.seineshop.common.{Config, Spark}
import fr.seineshop.ingestion.Lecteurs

object SmokeTest {

  def main(args: Array[String]): Unit = {
    val spark = Spark.session("seineshop-smoke")
    import spark.implicits._

    // 1. Lecture d'une source.
    val catalogue = Lecteurs.catalogue(spark, s"${Config.dataDir}/catalogue_produits.csv")
    println(s"[smoke] catalogue : ${catalogue.count()} lignes, colonnes = ${catalogue.columns.mkString(", ")}")
    catalogue.show(5, truncate = false)

    // 2. Aller-retour MongoDB. _id fixe : relancer le job remplace les mêmes
    //    documents au lieu d'en ajouter (écriture idempotente).
    val probe = Seq(("smoke-1", "spark"), ("smoke-2", "mongo")).toDF("_id", "label")
    probe.write
      .format("mongodb")
      .mode("append")
      .option("database", Config.mongoDatabase)
      .option("collection", "_smoke")
      .option("operationType", "replace")
      .save()

    val back = spark.read
      .format("mongodb")
      .option("database", Config.mongoDatabase)
      .option("collection", "_smoke")
      .load()
    println(s"[smoke] mongo : ${back.count()} documents relus dans ${Config.mongoDatabase}._smoke")
    back.orderBy("_id").show(truncate = false)

    spark.stop()
  }
}
