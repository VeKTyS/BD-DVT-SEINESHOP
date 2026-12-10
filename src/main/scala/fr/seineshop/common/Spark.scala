package fr.seineshop.common

import org.apache.spark.sql.SparkSession

/** Point unique de création de la SparkSession, partagé par tous les jobs. */
object Spark {

  def session(appName: String): SparkSession =
    SparkSession
      .builder()
      .appName(appName)
      // Le master n'est pas fixé ici : spark-submit le passe (--master),
      // les tests le fixent eux-mêmes. Défaut "local[*]" pour un lancement direct.
      .master(sys.props.getOrElse("spark.master", "local[*]"))
      // Toutes les dates sont ramenées en UTC (exigence 4.3 du sujet).
      .config("spark.sql.session.timeZone", "UTC")
      .config("spark.mongodb.write.connection.uri", Config.mongoUri)
      .config("spark.mongodb.read.connection.uri", Config.mongoUri)
      .getOrCreate()
}
