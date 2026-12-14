# Informe de Corrección


## 1. Corrección de las funciones

### 1.1. `normalizar`
```scala
def normalizar(texto: String): Vector[String] = {
  texto.toLowerCase.map(c => if (c.isLetterOrDigit) c else ' ')
    .split(' ')
    .filter(_.nonEmpty)
    .toVector
}
```
La función recibe una cadena $S$ y debe devolver el vector de palabras en minúsculas, sin signos de puntuación y sin vacías.
- `toLowerCase` pasa todo a minúsculas.
- `map` deja letras y dígitos tal cual, y cualquier otro carácter (signos, tildes raras o símbolos) lo vuelve `' '`.
- `split(' ')` separa por espacios y `filter(_.nonEmpty)` borra las cadenas vacías `""` que salen cuando hay espacios o símbolos seguidos.
- `.toVector` devuelve el vector final.

Si el texto está vacío o solo tiene símbolos, da `Vector()`.

---

### 1.2. `fragmentos`
```scala
def fragmentos(ts: Vector[String], k: Int): Vector[Fragmento] = {
  @scala.annotation.tailrec
  def aux(resto: Vector[String], acc: Vector[Fragmento]): Vector[Fragmento] =
    if (resto.length < k) acc
    else aux(resto.tail, acc :+ resto.take(k))

  aux(ts, Vector())
}
```
Dado un vector $ts = \langle w_0, w_1, \dots, w_{t-1} \rangle$ de tamaño $t$ y un entero $k \ge 1$, debe dar los $t - k + 1$ fragmentos de tamaño $k$ si $t \ge k$, o `Vector()` si $t < k$, donde cada fragmento $i$ es $g_i = \langle w_i, \dots, w_{i+k-1} \rangle$.

Como `aux` es recursiva de cola, la vemos como un proceso iterativo:
- **Estado:** $s = (\text{resto}, \text{acc})$.
- **Estado inicial:** $s_0 = (ts, \langle \rangle)$.
- **Cuándo termina:** cuando `resto.length < k`.
- **Invariante:** $\text{Inv}(\text{resto}, \text{acc}) \equiv \text{acc} = \langle g_0, \dots, g_{m-1} \rangle \land \text{resto} = \langle w_m, \dots, w_{t-1} \rangle$, con $0 \le m \le \max(0, t - k + 1)$.
- **Paso siguiente:** $\text{transformar}((\text{resto}, \text{acc})) = (\text{resto.tail}, \text{acc} :+ \text{resto.take}(k))$.

Revisión de la iteración:
1. Al inicio en $s_0 = (ts, \langle \rangle)$, tenemos $m = 0$, $\text{acc} = \langle \rangle$ y $\text{resto} = ts$, así que el invariante se cumple.
2. Si `resto.length >= k` y vale el invariante, `resto.take(k)` es $g_m$, `acc :+ resto.take(k)` agrega $g_m$ al final y `resto.tail` queda desde $w_{m+1}$, manteniendo el invariante en el siguiente paso.
3. Cuando `resto.length < k`, se acaba: si $t < k$ pasa desde el inicio y devuelve `Vector()`; si $t \ge k$, pasa cuando ya se metieron todos los fragmentos de $g_0$ hasta $g_{t-k}$.
4. En cada llamada `resto.length` baja en $1$, así que siempre llega a terminar en un número finito de pasos.

---

### 1.3. `huella` y `huellas`
```scala
def huella(d: Documento, k: Int): Huella =
  fragmentos(d._2, k).toSet

def huellas(c: Corpus, k: Int): Vector[Huella] =
  c.map(d => huella(d, k))
```
- `huella` saca los fragmentos de `d._2` con `fragmentos` y los pasa a `Set` con `.toSet`, quedando $H_k(d) = \{ g_i \mid 0 \le i \le t - k \}$ sin repetidos.
- `huellas` aplica `huella(_, k)` a cada documento del corpus $C = \langle d_0, \dots, d_{n-1} \rangle$ en el mismo orden con `map`.

---

### 1.4. `jaccard`
```scala
def jaccard(h1: Huella, h2: Huella): Double = {
  val inter = h1.intersect(h2).size
  val union = h1.size + h2.size - inter
  if (union == 0) 0.0 else inter.toDouble / union
}
```
Calcula $J(A, B) = \frac{\vert{}A \cap B\vert{}}{\vert{}A \cup B\vert{}}$, y $0.0$ si ambas huellas están vacías.
- `inter` es el tamaño de la intersección $\vert{}A \cap B\vert{}$.
- `union` calcula $\vert{}A \cup B\vert{} = \vert{}A\vert{} + \vert{}B\vert{} - \vert{}A \cap B\vert{}$.
- Si `union == 0` devuelve `0.0` para no dividir por cero; si no, divide `inter.toDouble / union`.

---

### 1.5. `parejas`
```scala
def parejas(n: Int): Vector[Pareja] =
  (for {
    i <- 0 until n
    j <- (i + 1) until n
  } yield (i, j)).toVector
```
Saca todas las parejas `(i, j)` con $0 \le i < j < n$ en orden, sin repetir y sin `(i, i)`. En total son:
$$\sum_{i=0}^{n-1} (n - 1 - i) = \frac{n(n-1)}{2}$$
Si `n` es $0$ o $1$, devuelve `Vector()`.

---

### 1.6. `similitudes`
```scala
def similitudes(hs: Vector[Huella], ps: Vector[Pareja]): Vector[Medicion] =
  ps.map { case (i, j) => (i, j, jaccard(hs(i), hs(j))) }
```
Por cada pareja `(i, j)` en `ps`, calcula `(i, j, jaccard(hs(i), hs(j)))` y mantiene el orden de `ps`.

---

### 1.7. `indiceInvertido`
```scala
def indiceInvertido(hs: Vector[Huella]): Indice = {
  val pares = for {
    (h, i) <- hs.zipWithIndex
    g <- h
  } yield (g, i)
  pares.groupBy(_._1).map { case (g, lista) => (g, lista.map(_._2).toSet) }
}
```
Arma el mapa donde cada fragmento `g` apunta al conjunto de índices `i` de los documentos donde aparece. `hs.zipWithIndex` junta cada huella con su posición `i`, el `for` saca los pares `(g, i)`, `groupBy(_._1)` agrupa por fragmento `g` y `lista.map(_._2).toSet` arma el conjunto de documentos.

---

### 1.8. `parejasCandidatas`
```scala
def parejasCandidatas(idx: Indice): Vector[Pareja] = {
  val todas = for {
    docs <- idx.values.toVector
    a <- docs
    b <- docs
    if a < b
  } yield (a, b)
  todas.distinct.sorted
}
```
De cada conjunto `docs` del índice saca las parejas `(a, b)` con `a < b`. Con `.distinct` quita las parejas repetidas (cuando dos documentos comparten más de un fragmento) y con `.sorted` las deja ordenadas. Si ningún fragmento se repite entre dos documentos o más, da `Vector()`.

---

### 1.9. `ranking`
```scala
def ranking(ss: Vector[Medicion], umbral: Double, p: Int): Vector[Medicion] =
  ss.filter(_._3 >= umbral)
    .sortBy { case (i, j, s) => (-s, i, j) }
    .take(p)
```
Filtra las mediciones con similitud mayor o igual al umbral, las ordena de mayor a menor similitud (`-s`), si hay empate ordena por `(i, j)` para que no cambie según el orden de entrada, y corta con `take(p)`.

---

### 1.10. Versiones paralelas (`SimilitudPar.scala`)
- `huellasPar`: parte el corpus en dos mitades, las calcula en paralelo y las pega con `a ++ b` en el mismo orden.
- `similitudesPar`: si `ps.size <= corte || corte <= 0` llama a `similitudes`; si no, divide `ps` en dos, calcula ambas partes en paralelo y las une con `a ++ b`.
- `indiceInvertidoPar`: calcula el índice de cada mitad en paralelo, a la mitad derecha le suma `+ m` en los índices de documentos para que coincidan con el corpus completo, y luego los une con `fusionar`.

---

## 2. Propiedades importantes del diseño

### 2.1. Tamaño de la huella: $|H_k(d)| \le t - k + 1$
Dado un documento $d$ con $t$ palabras y un tamaño de fragmento $k \ge 1$:
- Si $t < k$, no hay fragmentos de tamaño $k$, entonces $H_k(d) = \emptyset$ y $|H_k(d)| = 0$.
- Si $t \ge k$, salen $t - k + 1$ fragmentos consecutivos desde la posición $0$ hasta $t - k$. Como $H_k(d)$ es un conjunto de esos fragmentos, su tamaño nunca puede pasar de $t - k + 1$:
  $$|H_k(d)| \le t - k + 1$$
  La igualdad $|H_k(d)| = t - k + 1$ se cumple **si y solo si** no hay fragmentos repetidos en $d$, porque si algún fragmento se repite, al pasarlo a `Set` solo cuenta una vez y el tamaño queda menor.

---

### 2.2. Si $(i, j)$ no es candidata, su Jaccard es $0$ (y equivalencia con $\tau > 0$)
Si una pareja `(i, j)` con `i < j` no está en las parejas candidatas, es porque no hay ningún fragmento `g` en el que aparezcan los dos documentos a la vez. Entonces su intersección es vacía:
$$H_k(d_i) \cap H_k(d_j) = \emptyset \implies |H_k(d_i) \cap H_k(d_j)| = 0$$
Por lo tanto:
$$J(H_k(d_i), H_k(d_j)) = \frac{0}{|H_k(d_i) \cup H_k(d_j)|} = 0$$
(o `0.0` si las dos huellas son vacías).

Como `detectarDirecto` y `detectarConIndice` usan las mismas huellas y al final llaman a `ranking(..., umbral, p)` con `_._3 >= umbral`, cuando $\tau > 0$ las parejas que no son candidatas tienen similitud $0 < \tau$ y quedan descartadas igual en `detectarDirecto`. Así que ambas dan el mismo ranking para cualquier $\tau > 0$. Si $\tau = 0$, ya no dan lo mismo porque `detectarDirecto` sí mete parejas con similitud `0.0` hasta completar `p`.

---

## 3. Casos de prueba:

Las pruebas están en `SimilitudTest.scala` y `SimilitudParTest.scala`, en la carpeta  `src/test/scala/proyecto/`:
- **Pruebas secuenciales:** cada función tiene sus pruebas base más 5 pruebas propias que revisan casos vacíos, signos de puntuación, textos más cortos que $k$, fragmentos repetidos, división por cero en `jaccard`, desempates en `ranking` y el caso de umbral `0.0`.
- **Pruebas con copias:** se usan `corpusConCopias` y `copiaParcial` con distintas fracciones para revisar que las copias salgan arriba en el ranking según qué tanto copian y que se respete el límite `p`.
- **Pruebas paralelas:** `SimilitudParTest` comprueba que `huellasPar`, `similitudesPar`, `fusionar`, `indiceInvertidoPar`, `detectarDirectoPar` y `detectarConIndicePar` dan lo mismo que las versiones secuenciales.