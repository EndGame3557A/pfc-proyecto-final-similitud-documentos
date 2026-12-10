package proyecto

import common._
import Similitud._

/**
 * Detección de similitud entre documentos — versión paralela.
 *
 * Hay paralelismo de datos donde cada documento se resume por separado, y
 * paralelismo de tareas, dividir y vencer, donde se reparten las parejas por
 * comparar, que es donde está el grueso del trabajo.
 *
 * Complete cada función con `parallel` y `task` del paquete `common`. Las
 * firmas no se modifican, y cada versión paralela tiene que dar exactamente lo
 * mismo que su versión secuencial.
 */
object SimilitudPar {

  /** Resume las dos mitades del corpus en paralelo. */
  def huellasPar(c: Corpus, k: Int): Vector[Huella] = {
    val m = c.size/2
    val (a,b) = parallel(
      huellas(c.slice(0,m),k), huellas(c.slice(m,c.size),k)
    )
    a ++ b
  }

  /**
   * Dividir y vencer sobre el vector de parejas: por debajo de `corte` se
   * resuelve secuencialmente, y por encima se parte en dos mitades que se
   * calculan en paralelo. El orden de las mediciones es el de `ps`.
   */
  def similitudesPar(hs: Vector[Huella], ps: Vector[Pareja],
                     corte: Int): Vector[Medicion] = {
    if(ps.size <= corte || corte <= 0) similitudes(hs,ps)
    else {
      val m = ps.size/2
      val (a,b) = parallel(
      similitudesPar(hs,ps.slice(0,m),corte), similitudesPar(hs,ps.slice(m,ps.size),corte)
    )
      a++b
    }
  }

  /**
   * Une dos índices. Cuando un fragmento está en los dos, el conjunto
   * resultante es la unión de los dos conjuntos de documentos.
   */
  def fusionar(i1: Indice, i2: Indice): Indice = {
    i1.foldLeft(i2) {
      case (resultado, (fragmento, documentos)) => {
        val conjuntos = resultado.get(fragmento).map(_ ++ documentos).getOrElse(documentos)
        resultado + (fragmento -> conjuntos)
      }
    }
  }

  /**
   * Construye el índice de cada mitad en paralelo y los fusiona.
   *
   * Cuidado con las posiciones: la mitad derecha se indexa sobre un vector que
   * empieza en cero, así que sus documentos quedan desplazados respecto del
   * corpus completo, y nada en los tipos lo advierte.
   */
  def indiceInvertidoPar(hs: Vector[Huella]): Indice = {
    val m = hs.size/2
    val (a,b) = parallel(
      indiceInvertido(hs.slice(0,m)), indiceInvertido(hs.slice(m,hs.size)).map({
        case(fragmento, documentos) => fragmento -> documentos.map(_ + m)
      })
    )
    fusionar(a,b)
  }

  /**
   * Solución directa: calcula en paralelo huellas y parejas, mide todas las
   * parejas con división por tareas y devuelve el ranking según umbral y p.
   */
  def detectarDirectoPar(c: Corpus, k: Int, umbral: Double, p: Int,
                         corte: Int): Vector[Medicion] = {
    val (a,b) = parallel(
      huellasPar(c,k),parejas(c.size)
    )
    ranking(similitudesPar(a,b,corte),umbral,p)
  }

  /**
   * Solución con índice: calcula huellas e índice en paralelo, genera las
   * parejas candidatas, las mide con división por tareas y aplica el ranking.
   */
  def detectarConIndicePar(c: Corpus, k: Int, umbral: Double, p: Int,
                           corte: Int): Vector[Medicion] = {
    val hs = huellasPar(c,k)
    val indice = indiceInvertidoPar(hs)
    val ps = parejasCandidatas(indice)
    ranking(similitudesPar(hs,ps,corte),umbral,p)
  }
}
