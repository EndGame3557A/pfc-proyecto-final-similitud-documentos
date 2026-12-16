package proyecto

import org.scalatest.funsuite.AnyFunSuite
import org.junit.runner.RunWith
import org.scalatestplus.junit.JUnitRunner
import Similitud._
import SimilitudPar._

/**
 * Pruebas de contrato de la versión paralela: cada una compara contra la
 * versión secuencial, que es la condición que pide el enunciado. No se
 * modifican.
 */
@RunWith(classOf[JUnitRunner])
class SimilitudParTest extends AnyFunSuite {

  val c1: Corpus = Vector(
    ("d0", Vector("el", "gato", "duerme", "en", "el", "sofa")),
    ("d1", Vector("el", "gato", "duerme", "en", "la", "alfombra")),
    ("d2", Vector("la", "lluvia", "moja", "el", "parque")))

  val c2: Corpus = Vector(
    ("e0", Vector("la", "funcion", "recursiva", "termina", "cuando", "llega",
      "al", "caso", "base")),
    ("e1", Vector("toda", "funcion", "recursiva", "termina", "cuando", "llega",
      "al", "caso", "base")),
    ("e2", Vector("el", "paralelismo", "divide", "el", "trabajo", "en",
      "tareas", "independientes")),
    ("e3", Vector("el", "paralelismo", "divide", "el", "trabajo", "en",
      "hilos", "independientes")))

  test("huellasPar: da lo mismo que la secuencial") {
    assert(huellasPar(c1, 3) == huellas(c1, 3))
    assert(huellasPar(c2, 3) == huellas(c2, 3))
  }

  test("similitudesPar: da lo mismo que la secuencial, y conserva el orden") {
    val hs = huellas(c2, 3)
    val ps = parejas(c2.length)
    assert(similitudesPar(hs, ps, 1) == similitudes(hs, ps))
    assert(similitudesPar(hs, ps, 100) == similitudes(hs, ps))
  }

  test("fusionar: une los conjuntos del fragmento que está en los dos") {
    val g: Fragmento = Vector("a", "b")
    val h: Fragmento = Vector("c", "d")
    val i1: Indice = Map(g -> Set(0), h -> Set(1))
    val i2: Indice = Map(g -> Set(2))
    assert(fusionar(i1, i2) == Map(g -> Set(0, 2), h -> Set(1)))
    assert(fusionar(i1, Map()) == i1)
  }

  test("indiceInvertidoPar: da lo mismo que la secuencial en los ejemplos") {
    assert(indiceInvertidoPar(huellas(c1, 3)) == indiceInvertido(huellas(c1, 3)))
    assert(indiceInvertidoPar(huellas(c2, 3)) == indiceInvertido(huellas(c2, 3)))
  }

  test("detectar: las cuatro versiones coinciden") {
    val directo = detectarDirecto(c2, 3, 0.3, 5)
    assert(detectarConIndice(c2, 3, 0.3, 5) == directo)
    assert(detectarDirectoPar(c2, 3, 0.3, 5, 2) == directo)
    assert(detectarConIndicePar(c2, 3, 0.3, 5, 2) == directo)
  }



  val eps = 1e-9  //


  // _________________________ TEST ADICIONALES ___________________________

  // huellasPar: 5 casos propios

  test("huellasPar propio 1: un corpus vacío da un vector vacío") {
    assert(huellasPar(Vector(), 3) == Vector())
  }

  test("huellasPar propio 2: con un solo documento una de las mitades queda vacía") {
    val c: Corpus = Vector(c1(0))
    assert(huellasPar(c, 3) == huellas(c, 3))
    assert(huellasPar(c, 3).length == 1)
    assert(huellasPar(c, 3).head.size == 4)
  }

  test("huellasPar propio 3: con cantidad par e impar de documentos da lo mismo que la secuencial") {
    // 5 documentos (m = 2) y 8 documentos (m = 4)
    val impar = corpusAlAzar(5, 50, 20)
    val par = corpusAlAzar(8, 50, 20)
    assert(huellasPar(impar, 3) == huellas(impar, 3))
    assert(huellasPar(par, 3) == huellas(par, 3))
  }

  test("huellasPar propio 4: los documentos más cortos que k dan huella vacía en su posición") {
    val c: Corpus = Vector(("corto", Vector("x")), c1(0), ("vacio", Vector()), c1(1))
    val hs = huellasPar(c, 3)
    assert(hs.length == 4)
    assert(hs(0).isEmpty && hs(2).isEmpty)
    assert(hs(1).size == 4 && hs(3).size == 4)
    assert(hs == huellas(c, 3))
  }

  test("huellasPar propio 5: la huella i corresponde al documento i, también en la mitad derecha") {
    val c = corpusAlAzar(7, 40, 15)
    val hs = huellasPar(c, 2)
    assert(hs.length == c.length)
    assert(c.indices.forall(i => hs(i) == huella(c(i), 2)))
  }

  // similitudesPar: 5 casos propios

  test("similitudesPar propio 1: sin parejas da un vector vacío para cualquier corte") {
    val hs = huellas(c2, 3)
    assert(similitudesPar(hs, Vector(), 1) == Vector())
    assert(similitudesPar(hs, Vector(), 5) == Vector())
  }

  test("similitudesPar propio 2: un corte cero o negativo resuelve todo en secuencial") {
    val hs = huellas(c2, 3)
    val ps = parejas(c2.length)
    assert(similitudesPar(hs, ps, 0) == similitudes(hs, ps))
    assert(similitudesPar(hs, ps, -3) == similitudes(hs, ps))
  }

  test("similitudesPar propio 3: da lo mismo que la secuencial con muchos valores de corte") {
    // 12 documentos: 66 parejas, y cortes que dan árboles de distinta forma
    val c = corpusAlAzar(12, 60, 10)
    val hs = huellas(c, 3)
    val ps = parejas(c.length)
    val esperado = similitudes(hs, ps)
    assert(Vector(1, 2, 3, 7, 33, 66, 1000).forall(corte => similitudesPar(hs, ps, corte) == esperado))
  }

  test("similitudesPar propio 4: respeta el orden de las parejas recibidas, aunque no sea el natural") {
    val hs = huellas(c2, 3)
    val ps: Vector[Pareja] = Vector((2, 3), (0, 1), (1, 3))
    val r = similitudesPar(hs, ps, 1)
    assert(r.map(m => (m._1, m._2)) == ps)
    assert(math.abs(r(0)._3 - 0.5) < eps)
    assert(math.abs(r(1)._3 - 0.75) < eps)
    assert(r(2)._3 == 0.0)
  }

  test("similitudesPar propio 5: devuelve una medición por pareja, ni una más ni una menos") {
    // 10 documentos: 45 parejas, con un corte que parte en tramos desiguales
    val c = corpusAlAzar(10, 40, 8)
    val hs = huellas(c, 2)
    val ps = parejas(10)
    val r = similitudesPar(hs, ps, 4)
    assert(r.length == 45)
    assert(r.map(m => (m._1, m._2)) == ps)
    assert(r == similitudes(hs, ps))
  }

  // fusionar: 5 casos propios

  test("fusionar propio 1: fusionar un índice vacío con otro deja el otro igual") {
    val g: Fragmento = Vector("a", "b")
    val i: Indice = Map(g -> Set(0, 1))
    assert(fusionar(Map(), i) == i)
    assert(fusionar(i, Map()) == i)
  }

  test("fusionar propio 2: dos índices vacíos dan un índice vacío") {
    val vacio: Indice = Map()
    assert(fusionar(vacio, vacio) == Map())
  }

  test("fusionar propio 3: sin fragmentos en común el resultado reúne todas las entradas") {
    val g: Fragmento = Vector("a", "b")
    val h: Fragmento = Vector("c", "d")
    val i1: Indice = Map(g -> Set(0))
    val i2: Indice = Map(h -> Set(1))
    assert(fusionar(i1, i2) == Map(g -> Set(0), h -> Set(1)))
  }

  test("fusionar propio 4: es conmutativa, y un documento repetido en los dos conjuntos no se duplica") {
    val g: Fragmento = Vector("a", "b")
    val h: Fragmento = Vector("c", "d")
    val i1: Indice = Map(g -> Set(0, 1), h -> Set(3))
    val i2: Indice = Map(g -> Set(1, 2))
    assert(fusionar(i1, i2) == Map(g -> Set(0, 1, 2), h -> Set(3)))
    assert(fusionar(i1, i2) == fusionar(i2, i1))
  }

  test("fusionar propio 5: es asociativa, así que no importa cómo se agrupe la fusión") {
    val g: Fragmento = Vector("a", "b")
    val h: Fragmento = Vector("c", "d")
    val i1: Indice = Map(g -> Set(0))
    val i2: Indice = Map(g -> Set(1), h -> Set(1))
    val i3: Indice = Map(g -> Set(2), h -> Set(3))
    val izquierda = fusionar(fusionar(i1, i2), i3)
    val derecha = fusionar(i1, fusionar(i2, i3))
    assert(izquierda == derecha)
    assert(izquierda == Map(g -> Set(0, 1, 2), h -> Set(1, 3)))
  }

  // indiceInvertidoPar: 5 casos propios

  test("indiceInvertidoPar propio 1: sin huellas o con una sola da lo mismo que la secuencial") {
    assert(indiceInvertidoPar(Vector[Huella]()) == Map())
    val una = huellas(Vector(c1(0)), 3)
    assert(indiceInvertidoPar(una) == indiceInvertido(una))
    assert(indiceInvertidoPar(una).size == 4)
  }

  test("indiceInvertidoPar propio 2: un fragmento que está en un documento de cada mitad apunta a las posiciones reales") {
    // Los documentos 0 y 3 comparten (x, y, z) y caen en mitades distintas.
    // Sin sumar m = 2 a la mitad derecha, saldría Set(0, 1) y no Set(0, 3).
    val c: Corpus = Vector(
      ("a", Vector("x", "y", "z")),
      ("b", Vector("p", "q", "r")),
      ("c", Vector("s", "t", "u")),
      ("d", Vector("x", "y", "z")))
    val idx = indiceInvertidoPar(huellas(c, 3))
    assert(idx(Vector("x", "y", "z")) == Set(0, 3))
    assert(idx(Vector("p", "q", "r")) == Set(1))
    assert(idx(Vector("s", "t", "u")) == Set(2))
    assert(idx.values.flatten.forall(i => i >= 0 && i < c.length))
  }

  test("indiceInvertidoPar propio 3: si todos los documentos son iguales cada fragmento apunta a todos") {
    val c: Corpus = Vector.fill(4)(("copia", Vector("a", "b", "c", "d")))
    val idx = indiceInvertidoPar(huellas(c, 3))
    assert(idx == Map(
      Vector("a", "b", "c") -> Set(0, 1, 2, 3),
      Vector("b", "c", "d") -> Set(0, 1, 2, 3)))
  }

  test("indiceInvertidoPar propio 4: con cantidad impar de documentos y sin fragmentos compartidos cada uno apunta solo a su posición") {
    // 5 documentos distintos, m = 2: las posiciones 2, 3 y 4 vienen de la mitad derecha
    val c: Corpus = Vector.tabulate(5)(i => ("doc" + i, Vector("a" + i, "b" + i, "c" + i)))
    val idx = indiceInvertidoPar(huellas(c, 3))
    assert(idx.size == 5)
    assert(c.indices.forall(i => idx(Vector("a" + i, "b" + i, "c" + i)) == Set(i)))
  }

  test("indiceInvertidoPar propio 5: da lo mismo que la secuencial con corpus de 0 a 10 documentos") {
    assert((0 to 10).forall { n =>
      val hs = huellas(corpusAlAzar(n, 30, 6), 2)
      indiceInvertidoPar(hs) == indiceInvertido(hs)
    })
  }

  // detectarDirectoPar: 5 casos propios

  test("detectarDirectoPar propio 1: encuentra las copias parciales y da lo mismo que la secuencial") {
    // Los 3 primeros documentos tienen copia en las posiciones 8, 9 y 10
    val c = corpusConCopias(8, 100, 5000, 3, 0.75)
    val r = detectarDirectoPar(c, 3, 0.2, 10, 16)
    assert(r == detectarDirecto(c, 3, 0.2, 10))
    assert(r.map(m => (m._1, m._2)).toSet == Set((0, 8), (1, 9), (2, 10)))
    assert(r.forall(_._3 >= 0.5))
  }

  test("detectarDirectoPar propio 2: umbral y tope sobre el ejemplo 2") {
    val alto = detectarDirectoPar(c2, 3, 0.6, 5, 2)
    assert(alto.map(m => (m._1, m._2)) == Vector((0, 1)) && math.abs(alto.head._3 - 0.75) < eps)
    val tope = detectarDirectoPar(c2, 3, 0.3, 1, 2)
    assert(tope.map(m => (m._1, m._2)) == Vector((0, 1)) && math.abs(tope.head._3 - 0.75) < eps)
    assert(detectarDirectoPar(c2, 3, 0.8, 5, 2) == Vector())
  }

  test("detectarDirectoPar propio 3: con corpus vacío o de un solo documento no hay parejas") {
    assert(detectarDirectoPar(Vector(), 3, 0.1, 5, 2) == Vector())
    assert(detectarDirectoPar(Vector(c1(0)), 3, 0.1, 5, 2) == Vector())
  }

  test("detectarDirectoPar propio 4: el resultado no depende del valor de corte") {
    val c = corpusAlAzar(15, 60, 12)
    val esperado = detectarDirecto(c, 3, 0.01, 1000)
    assert(esperado.nonEmpty)
    assert(Vector(0, 1, 2, 5, 50, 10000).forall(corte =>
      detectarDirectoPar(c, 3, 0.01, 1000, corte) == esperado))
  }

  test("detectarDirectoPar propio 5: los documentos más cortos que k no entran al ranking") {
    val c: Corpus = Vector(("corto", Vector("a")), c1(0), c1(1))
    val r = detectarDirectoPar(c, 3, 0.2, 5, 2)
    assert(r.map(m => (m._1, m._2)) == Vector((1, 2)))
    assert(math.abs(r.head._3 - (1.0 / 3.0)) < eps)
    assert(r == detectarDirecto(c, 3, 0.2, 5))
  }

  // detectarConIndicePar: 5 casos propios

  test("detectarConIndicePar propio 1: valores exactos en los ejemplos 1 y 2") {
    val r1 = detectarConIndicePar(c1, 3, 0.2, 5, 2)
    assert(r1.map(m => (m._1, m._2)) == Vector((0, 1)) && math.abs(r1.head._3 - (1.0 / 3.0)) < eps)
    val r2 = detectarConIndicePar(c2, 3, 0.6, 5, 2)
    assert(r2.map(m => (m._1, m._2)) == Vector((0, 1)) && math.abs(r2.head._3 - 0.75) < eps)
  }

  test("detectarConIndicePar propio 2: encuentra las copias parciales y respeta el tope p") {
    // Las 4 primeras tienen copia en las posiciones 10, 11, 12 y 13
    val c = corpusConCopias(10, 100, 5000, 4, 0.75)
    val esperado = Set((0, 10), (1, 11), (2, 12), (3, 13))
    val r = detectarConIndicePar(c, 3, 0.2, 10, 16)
    assert(r == detectarConIndice(c, 3, 0.2, 10))
    assert(r.map(m => (m._1, m._2)).toSet == esperado)
    val top2 = detectarConIndicePar(c, 3, 0.2, 2, 16)
    assert(top2.length == 2 && top2.map(m => (m._1, m._2)).forall(p => esperado.contains(p)))
  }

  test("detectarConIndicePar propio 3: detecta la pareja entre el primer y el último documento, de mitades distintas") {
    // Los documentos 0 y 3 son iguales y caen en mitades distintas del reparto.
    // Con el desplazamiento mal, la pareja (0, 3) no aparecería como candidata.
    val c: Corpus = Vector(
      ("a", Vector("x", "y", "z", "w")),
      ("b", Vector("p", "q", "r", "s")),
      ("c", Vector("m", "n", "o", "l")),
      ("d", Vector("x", "y", "z", "w")))
    val r = detectarConIndicePar(c, 3, 0.1, 5, 1)
    assert(r.map(m => (m._1, m._2)) == Vector((0, 3)))
    assert(math.abs(r.head._3 - 1.0) < eps)
  }

  test("detectarConIndicePar propio 4: coincide con detectarDirecto para varios umbrales positivos y cortes") {
    // v = 10 y k = 4: el índice descarta una parte de las parejas, no todas
    val c = corpusAlAzar(20, 80, 10)
    assert(detectarDirecto(c, 4, 0.005, 1000).nonEmpty)
    assert(Vector(0.005, 0.01, 0.02, 0.1).forall(u =>
      Vector(1, 8, 64).forall(corte =>
        detectarConIndicePar(c, 4, u, 1000, corte) == detectarDirecto(c, 4, u, 1000))))
  }

  test("detectarConIndicePar propio 5: sin fragmentos compartidos no hay nada, y con umbral 0 no reporta las parejas de similitud cero") {
    val disjuntos: Corpus = Vector(
      ("a", Vector("a1", "a2", "a3", "a4")),
      ("b", Vector("b1", "b2", "b3", "b4")),
      ("c", Vector("c1", "c2", "c3", "c4")))
    assert(detectarConIndicePar(disjuntos, 2, 0.01, 5, 2) == Vector())

    // En el ejemplo 1 la directa con umbral 0 devuelve las 3 parejas; la del índice, solo (0, 1)
    val directo = detectarDirectoPar(c1, 3, 0.0, 10, 2)
    assert(directo.map(m => (m._1, m._2)) == Vector((0, 1), (0, 2), (1, 2)))
    val conIndice = detectarConIndicePar(c1, 3, 0.0, 10, 2)
    assert(conIndice.map(m => (m._1, m._2)) == Vector((0, 1)))
    assert(math.abs(conIndice.head._3 - (1.0 / 3.0)) < eps)
  }
}
