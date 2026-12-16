package proyecto

import org.scalameter._
import Similitud._
import SimilitudPar._

/**
 * ./gradlew run -> corre los ejemplos del enunciado y luego imprime las
 * tablas de tiempos para el informe de paralelizacion.
 */
object App {

  val ejemplo1: Corpus = Vector(
    ("d0", normalizar("el gato duerme en el sofa")),
    ("d1", normalizar("el gato duerme en la alfombra")),
    ("d2", normalizar("la lluvia moja el parque")))

  val ejemplo2: Corpus = Vector(
    ("e0", normalizar("la funcion recursiva termina cuando llega al caso base")),
    ("e1", normalizar("toda funcion recursiva termina cuando llega al caso base")),
    ("e2", normalizar("el paralelismo divide el trabajo en tareas independientes")),
    ("e3", normalizar("el paralelismo divide el trabajo en hilos independientes")))

  // Configuracion de las pruebas
  val tamanosCorpus = Vector(50, 100, 200, 400)
  val palabrasPorDocumento = 1000
  val vocabulario = 40
  val tamanoFragmento = 4
  val umbral = 0.05
  val cantidadResultados = 20
  val corte = 128

  // Tiempo medio en milisegundos de ejecutar f
  def ms(f: => Any): Double = (measure { f }).value

  def aceleracion(seq: Double, par: Double): Double = (seq - par) / seq * 100

  def fmt(x: Double): String = "%.1f".formatLocal(java.util.Locale.US, x)

  /**
   * Una tabla secuencial contra paralela. `preparar` arma los datos de entrada
   * a partir del corpus y no se mide: asi cada tabla mide solo su funcion.
   */
  def tabla[A](titulo: String, corpus: Vector[(Int, Corpus)])(
    preparar: Corpus => A)(seq: A => Any, par: A => Any): Unit = {
    println("\n## " + titulo)
    println("| n | Secuencial (ms) | Paralela (ms) | Aceleracion (%) |")
    println("|---|---|---|---|")
    corpus.foreach { case (n, c) =>
      val datos = preparar(c)
      val s = ms(seq(datos))
      val p = ms(par(datos))
      println("| " + n + " | " + fmt(s) + " | " + fmt(p) + " | " +
        fmt(aceleracion(s, p)) + " |")
    }
  }

  // Directo contra con indice, ambos secuenciales, con parejas candidatas
  def tablaAlgoritmos(corpus: Vector[(Int, Corpus)]): Unit = {
    println("\n## Directo vs con indice (secuenciales)")
    println("| n | Parejas | Candidatas | Sobreviven (%) | Directo (ms) | Con indice (ms) |")
    println("|---|---|---|---|---|---|")
    corpus.foreach { case (n, c) =>
      val total = parejas(n).length
      val candidatas =
        parejasCandidatas(indiceInvertido(huellas(c, tamanoFragmento))).length
      val d = ms(detectarDirecto(c, tamanoFragmento, umbral, cantidadResultados))
      val i = ms(detectarConIndice(c, tamanoFragmento, umbral, cantidadResultados))
      println("| " + n + " | " + total + " | " + candidatas + " | " +
        fmt(candidatas.toDouble / total * 100) + " | " + fmt(d) + " | " + fmt(i) + " |")
    }
  }

  // Curva del corte: similitudesPar con cada corte, cada uno 4 veces el anterior
  def tablaCorte(c: Corpus): Unit = {
    val hs = huellas(c, tamanoFragmento)
    val ps = parejas(c.length)
    val s = ms(similitudes(hs, ps))
    println("\n## Curva del corte (n = " + c.length + ", secuencial = " + fmt(s) + " ms)")
    println("| Corte | Paralela (ms) | Aceleracion (%) |")
    println("|---|---|---|")
    Vector(16, 64, 256, 1024, 4096).foreach { cr =>
      val p = ms(similitudesPar(hs, ps, cr))
      println("| " + cr + " | " + fmt(p) + " | " + fmt(aceleracion(s, p)) + " |")
    }
  }

  // Tiempo de cada etapa de la solucion con indice y techo de Amdahl
  def etapas(c: Corpus): Unit = {
    val hs = huellas(c, tamanoFragmento)
    val idx = indiceInvertido(hs)
    val candidatas = parejasCandidatas(idx)
    val medidas = similitudes(hs, candidatas)

    val tHuellas = ms(huellas(c, tamanoFragmento))
    val tIndice = ms(indiceInvertido(hs))
    val tCandidatas = ms(parejasCandidatas(idx))
    val tSimilitudes = ms(similitudes(hs, candidatas))
    val tRanking = ms(ranking(medidas, umbral, cantidadResultados))
    val total = tHuellas + tIndice + tCandidatas + tSimilitudes + tRanking

    // Solo parejasCandidatas y ranking quedan sin repartir
    val f = (tCandidatas + tRanking) / total
    val nucleos = Runtime.getRuntime.availableProcessors
    val techo = 1.0 / (f + (1.0 - f) / nucleos)

    println("\n## Etapas de detectarConIndice (n = " + c.length + ")")
    println("huellas:           " + fmt(tHuellas) + " ms")
    println("indiceInvertido:   " + fmt(tIndice) + " ms")
    println("parejasCandidatas: " + fmt(tCandidatas) + " ms (secuencial)")
    println("similitudes:       " + fmt(tSimilitudes) + " ms")
    println("ranking:           " + fmt(tRanking) + " ms (secuencial)")
    println("Fraccion secuencial f = " + "%.3f".formatLocal(java.util.Locale.US, f))
    println("Nucleos N = " + nucleos)
    println("Techo de Amdahl = " + "%.2f".formatLocal(java.util.Locale.US, techo) + "x")
  }

  def benchmark(): Unit = {
    // El mismo corpus por tamano para todas las tablas
    val corpus = tamanosCorpus.map(n =>
      (n, corpusAlAzar(n, palabrasPorDocumento, vocabulario)))

    tabla("Huellas", corpus)(
      c => c)(
      c => huellas(c, tamanoFragmento),
      c => huellasPar(c, tamanoFragmento))

    tabla("Similitudes", corpus)(
      c => (huellas(c, tamanoFragmento), parejas(c.length)))(
      d => similitudes(d._1, d._2),
      d => similitudesPar(d._1, d._2, corte))

    tabla("Indice invertido", corpus)(
      c => huellas(c, tamanoFragmento))(
      hs => indiceInvertido(hs),
      hs => indiceInvertidoPar(hs))

    tabla("Solucion directa", corpus)(
      c => c)(
      c => detectarDirecto(c, tamanoFragmento, umbral, cantidadResultados),
      c => detectarDirectoPar(c, tamanoFragmento, umbral, cantidadResultados, corte))

    tabla("Solucion con indice", corpus)(
      c => c)(
      c => detectarConIndice(c, tamanoFragmento, umbral, cantidadResultados),
      c => detectarConIndicePar(c, tamanoFragmento, umbral, cantidadResultados, corte))

    tablaAlgoritmos(corpus)
    tablaCorte(corpus(2)._2)
    etapas(corpus.last._2)
  }

  def main(args: Array[String]): Unit = {
    println("Ejemplo 1: " + detectarDirecto(ejemplo1, 3, 0.1, 10))
    println("Ejemplo 2: " + detectarConIndice(ejemplo2, 3, 0.1, 10))
    println("Paralelo directo:    " + detectarDirectoPar(ejemplo2, 3, 0.1, 10, 2))
    println("Paralelo con indice: " + detectarConIndicePar(ejemplo2, 3, 0.1, 10, 2))
    benchmark()
  }
}
