package fr.seineshop.common

object Config {

  val dataDir: String = env("DATA_DIR", "data")
  val outputDir: String = env("OUTPUT_DIR", "output")
  val rawDir: String = s"$outputDir/raw"

  val mongoUri: String = env("MONGO_URI", "mongodb://localhost:27017")
  val mongoDatabase: String = env("MONGO_DB", "seineshop")

  private def env(name: String, default: String): String =
    sys.env.get(name).filter(_.trim.nonEmpty).getOrElse(default)
}
