
package proyecto

import org.scalameter._

object App {

  def main(args: Array[String]): Unit = {

    // Configuracion de las pruebas
    val tamanosCorpus = Vector(50, 100, 200, 400)
    val palabrasPorDocumento = 500
    val vocabulario = 40
    val tamanoFragmento = 4
    val umbral = 0.05
    val cantidadResultados = 20
    val corte = 128

    // Se prueban diferentes cantidades de documentos
    for (cantidadDocumentos <- tamanosCorpus) {

      println("\n================================")
      println("DOCUMENTOS: " + cantidadDocumentos)
      println("================================")

      // Generar el corpus que utilizaran ambos algoritmos
      val corpus = Similitud.corpusAlAzar(
        cantidadDocumentos,
        palabrasPorDocumento,
        vocabulario
      )

      // Preparar los datos necesarios para las comparaciones
      val huellas = Similitud.huellas(corpus, tamanoFragmento)
      val parejas = Similitud.parejas(cantidadDocumentos)

      println("Total de parejas: " + parejas.length)

      // Comparar el calculo de huellas
      println("\n--- CALCULO DE HUELLAS ---")

      val tiempoHuellasSecuencial = measure {
        Similitud.huellas(corpus, tamanoFragmento)
      }

      val tiempoHuellasParalelo = measure {
        SimilitudPar.huellasPar(corpus, tamanoFragmento)
      }

      println("Secuencial: " + tiempoHuellasSecuencial)
      println("Paralelo: " + tiempoHuellasParalelo)

      // Comparar el calculo de similitudes
      println("\n--- COMPARACION DE SIMILITUDES ---")

      val tiempoSimilitudesSecuencial = measure {
        Similitud.similitudes(huellas, parejas)
      }

      val tiempoSimilitudesParalelo = measure {
        SimilitudPar.similitudesPar(huellas, parejas, corte)
      }

      println("Secuencial: " + tiempoSimilitudesSecuencial)
      println("Paralelo: " + tiempoSimilitudesParalelo)

      // Comparar la construccion del indice invertido
      println("\n--- INDICE INVERTIDO ---")

      val tiempoIndiceSecuencial = measure {
        Similitud.indiceInvertido(huellas)
      }

      val tiempoIndiceParalelo = measure {
        SimilitudPar.indiceInvertidoPar(huellas)
      }

      println("Secuencial: " + tiempoIndiceSecuencial)
      println("Paralelo: " + tiempoIndiceParalelo)

      // Comparar la solucion completa sin utilizar el indice
      println("\n--- DETECTOR DIRECTO ---")

      val tiempoDirectoSecuencial = measure {
        Similitud.detectarDirecto(
          corpus, tamanoFragmento, umbral, cantidadResultados
        )
      }

      val tiempoDirectoParalelo = measure {
        SimilitudPar.detectarDirectoPar(
          corpus, tamanoFragmento, umbral, cantidadResultados, corte
        )
      }

      println("Secuencial: " + tiempoDirectoSecuencial)
      println("Paralelo: " + tiempoDirectoParalelo)

      // Comparar la solucion completa utilizando el indice
      println("\n--- DETECTOR CON INDICE ---")

      val tiempoIndiceCompletoSecuencial = measure {
        Similitud.detectarConIndice(
          corpus, tamanoFragmento, umbral, cantidadResultados
        )
      }

      val tiempoIndiceCompletoParalelo = measure {
        SimilitudPar.detectarConIndicePar(
          corpus, tamanoFragmento, umbral, cantidadResultados, corte
        )
      }

      println("Secuencial: " + tiempoIndiceCompletoSecuencial)
      println("Paralelo: " + tiempoIndiceCompletoParalelo)
    }
  }
}
