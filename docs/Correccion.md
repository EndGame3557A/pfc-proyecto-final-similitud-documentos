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

