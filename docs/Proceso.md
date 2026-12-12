# Informe de proceso — Detección de similitud entre documentos

## Contenido

1. Introducción
2. Contexto y modelo de datos
3. Normalizar y fragmentar el texto
4. Huellas y similitud entre dos documentos
5. Parejas y comparación de parejas
6. El índice invertido
7. Ranking y soluciones completas secuenciales
8. Versiones paralelas
9. Diagramas del proceso
10. El resultado no depende del reparto
11. Uso de programación funcional
12. Conclusiones

----------

## 1. Introducción

El objetivo del proyecto es detectar qué documentos de un corpus se parecen entre sí. Cada documento se resume por el conjunto de sus fragmentos de $k$ palabras consecutivas (su huella) y dos documentos se comparan con el índice de Jaccard de sus huellas. Se implementan dos soluciones, la directa, que compara todas las parejas, y la que usa un índice invertido para descartar las parejas que no comparten nada. Después se construye una versión paralela de cada una con `parallel` del paquete `common`.

El desarrollo respeta las reglas del curso: sin variables mutables, sin ciclos `while` y sin `return`. El `for` aparece solo con `yield`, de modo que el compilador lo traduce a `map`, `flatMap` y `filter`. La única función auxiliar (`aux`, dentro de `fragmentos`) está definida dentro de la función que la usa.

Cada función se documenta con las mismas partes: **Descripción**, **Código**, **Ejecución paso a paso**, **Pila de llamados** y **Resultado**. En el proyecto solo hay dos funciones recursivas, y son las que reciben la traza más detallada del estado de la pila:

- `fragmentos`, con su función interna `aux`, que usa **recursión de cola** con un acumulador.
- `similitudesPar`, que usa **recursión binaria** de tipo dividir y vencer.

Las demás funciones se resuelven con funciones de alto orden (`map`, `filter`, `foldLeft`, `groupBy`, `sortBy`, entre otras). En ellas la pila tiene un solo marco por función y la traza muestra cómo se encadenan las funciones de orden superior.

| Función | ¿Recursiva? | Herramienta principal |
|---------|-------------|-----------------------|
| `normalizar` | No | `map`, `split`, `filter` |
| `fragmentos` | Sí, de cola (con `aux` y acumulador) | `@tailrec`, `take`, `tail` |
| `huella` y `huellas` | No | `toSet`, `map` |
| `jaccard` | No | `intersect`, `size` |
| `parejas` | No | `for` con `yield` (`flatMap` y `map`) |
| `similitudes` | No | `map` |
| `indiceInvertido` | No | `for` con `yield`, `groupBy`, `map` |
| `parejasCandidatas` | No | `for` con `yield`, `distinct`, `sorted` |
| `ranking` | No | `filter`, `sortBy`, `take` |
| `detectarDirecto` y `detectarConIndice` | No | composición de las anteriores |
| `huellasPar` | No (un solo reparto en dos mitades) | `parallel`, `slice`, `++` |
| `similitudesPar` | Sí, binaria (dividir y vencer) | `parallel`, `slice`, `++` |
| `fusionar` | No | `foldLeft` |
| `indiceInvertidoPar` | No (un solo reparto en dos mitades) | `parallel`, `map`, `fusionar` |
| `detectarDirectoPar` y `detectarConIndicePar` | No | `parallel` y composición |

----------
## 2. Contexto y modelo de datos

Los tipos son los que entrega el profesor y no se modifican:

```scala
type Fragmento = Vector[String]
type Documento = (String, Vector[String])
type Corpus    = Vector[Documento]
type Huella    = Set[Fragmento]
type Indice    = Map[Fragmento, Set[Int]]
type Pareja    = (Int, Int)
type Medicion  = (Int, Int, Double)
```

Para las trazas se usan los dos corpus pequeños del enunciado, siempre con $k = 3$.

**Corpus A** (el del Ejemplo 1):

| Documento | Texto | Palabras | Fragmentos de 3 |
|-----------|-------|----------|-----------------|
| d0 | el gato duerme en el sofa | 6 | 4 |
| d1 | el gato duerme en la alfombra | 6 | 4 |
| d2 | la lluvia moja el parque | 5 | 3 |

**Corpus B** (el del Ejemplo 2):

| Documento | Texto | Palabras | Fragmentos de 3 |
|-----------|-------|----------|-----------------|
| d0 | la funcion recursiva termina cuando llega al caso base | 9 | 7 |
| d1 | toda funcion recursiva termina cuando llega al caso base | 9 | 7 |
| d2 | el paralelismo divide el trabajo en tareas independientes | 8 | 6 |
| d3 | el paralelismo divide el trabajo en hilos independientes | 8 | 6 |

Se escribe $H_i$ para la huella del documento $d_i$. Del enunciado se sabe que en el Corpus B $J(H_0, H_1) = 0{,}75$, $J(H_2, H_3) = 0{,}5$ y las otras cuatro parejas valen 0.

Un detalle que conviene tener presente: el orden en que Scala recorre un `Set` o un `Map` no está garantizado, así que en las trazas el orden de los elementos de un conjunto es solo ilustrativo. Lo que sí es exacto es el contenido de cada conjunto.

----------

## 3. Normalizar y fragmentar el texto

### 3.1. Función `normalizar`

#### Descripción

`normalizar` convierte una cadena en el vector de sus palabras: en minúsculas, sin signos de puntuación y sin cadenas vacías. Solo se conservan letras y dígitos, y cualquier otro carácter separa palabras.

La función **no es recursiva**: es una cadena de cuatro transformaciones, cada una de las cuales recibe el resultado de la anterior.

| Paso | Función | Qué hace |
|------|---------|----------|
| 1 | `toLowerCase` | Pasa todo el texto a minúsculas. |
| 2 | `map(c => if (c.isLetterOrDigit) c else ' ')` | Cambia por un espacio cada carácter que no sea letra ni dígito. `map` es de alto orden: recibe la función que decide el reemplazo. |
| 3 | `split(' ')` | Parte la cadena en cada espacio. Los espacios seguidos dejan cadenas vacías. |
| 4 | `filter(_.nonEmpty)` | Descarta las cadenas vacías. `filter` recibe el predicado. |
| 5 | `toVector` | Convierte el arreglo en `Vector`. |

#### Código

Scala

```scala
def normalizar(texto: String): Vector[String] = {
  texto.toLowerCase.map(c => if (c.isLetterOrDigit) c else ' ')
    .split(' ')
    .filter(_.nonEmpty)
    .toVector
}
```

#### Ejecución paso a paso

Se usa el ejemplo:

Scala

```scala
normalizar("¡El gato, duerme en el SOFA!")
```

Se eligió porque tiene mayúsculas, un signo al inicio, una coma seguida de un espacio y un signo al final.

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `toLowerCase` | `¡el gato, duerme en el sofa!` |
| 2 | `map` reemplaza `¡`, `,` y `!` por espacio | ` el gato  duerme en el sofa ` |
| 3 | `split(' ')` | `Array("", "el", "gato", "", "duerme", "en", "el", "sofa")` |
| 4 | `filter(_.nonEmpty)` quita las dos cadenas vacías | `Array("el", "gato", "duerme", "en", "el", "sofa")` |
| 5 | `toVector` | `Vector("el", "gato", "duerme", "en", "el", "sofa")` |

En el paso 3 aparece una cadena vacía al principio (por el espacio que dejó `¡`) y otra en medio (por la coma seguida de un espacio). El espacio final no genera una cadena vacía porque `split` descarta las vacías del final. El `filter` del paso 4 es el que garantiza que no quede ninguna.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as normalizar(texto)
    participant L as toLowerCase
    participant M as map(reemplazo)
    participant S as split(' ')
    participant F as filter(nonEmpty)

    Main->>L: texto original
    L-->>Main: texto en minúsculas
    Main->>M: aplica el reemplazo a cada carácter
    M-->>Main: texto con espacios en lugar de signos
    Main->>S: parte en cada espacio
    S-->>Main: arreglo con cadenas vacías
    Main->>F: conserva solo las no vacías
    F-->>Main: arreglo de palabras
    Note over Main: toVector y return Vector de seis palabras
```

#### Resultado

```
normalizar("¡El gato, duerme en el SOFA!")
-> Vector("el", "gato", "duerme", "en", "el", "sofa")
```

Casos particulares: una cadena vacía o formada solo por signos da `Vector()`. Las letras con tilde (por ejemplo `á`) cuentan como letras y se conservan.

## 3.2. Función `fragmentos`

#### Descripción

`fragmentos` devuelve los $t - k + 1$ fragmentos de $k$ palabras consecutivas, en el orden en que aparecen, o el vector vacío si el documento tiene menos de $k$ palabras. El enunciado pide resolverla de forma recursiva.

Se resuelve con una función interna `aux(resto, acc)`:

- `resto` es lo que falta por recorrer del vector de palabras.
- `acc` es el acumulador con los fragmentos ya construidos.

| Caso | Condición | Qué hace |
|------|-----------|----------|
| Base | `resto.length < k` | Ya no cabe un fragmento completo: devuelve `acc`. |
| Recursivo | `resto.length >= k` | Agrega `resto.take(k)` a `acc` y sigue con `resto.tail`. |

**Tipo de recursión: de cola (lineal).** La llamada recursiva es lo último que hace la función y no queda ninguna operación pendiente: el resultado parcial viaja en el acumulador y, cuando se llega al caso base, ese acumulador ya es la respuesta final. La anotación `@scala.annotation.tailrec` hace que el compilador verifique esto y reutilice el mismo marco de pila en cada paso.

**Justificación de los casos:**

- *Caso recursivo.* Si quedan al menos $k$ palabras, las primeras $k$ forman un fragmento completo que empieza en la posición actual. Al quitar la primera palabra con `tail`, el siguiente fragmento queda al inicio.
- *Terminación.* Cada llamada trabaja sobre un `resto` con una palabra menos, de modo que la longitud baja de a 1 y tarde o temprano es menor que $k$. Esto ocurre después de exactamente $t - k + 1$ llamadas recursivas, que es el número de fragmentos.
- *Caso base.* Con menos de $k$ palabras no se puede formar otro fragmento. Si desde el inicio $t < k$, se devuelve el acumulador vacío.

Se asume $k \ge 1$, como pide el enunciado.

#### Código

Scala

```scala
def fragmentos(ts: Vector[String], k: Int): Vector[Fragmento] = {
  @scala.annotation.tailrec
  def aux(resto: Vector[String], acc: Vector[Fragmento]): Vector[Fragmento] =
    if (resto.length < k) acc
    else aux(resto.tail, acc :+ resto.take(k))

  aux(ts, Vector())
}
```

#### Ejecución paso a paso

Se usa el ejemplo:

Scala

```scala
fragmentos(Vector("el", "gato", "duerme", "en", "el"), 3)
```

Son 5 palabras y $k = 3$, así que se esperan $5 - 3 + 1 = 3$ fragmentos. Para escribir menos se nombran:

```
F0 = Vector(el, gato, duerme)
F1 = Vector(gato, duerme, en)
F2 = Vector(duerme, en, el)
```

| Llamado | `resto` | `acc` | ¿`resto.length < 3`? | Qué ocurre |
|---------|---------|-------|----------------------|------------|
| `aux0` | `(el, gato, duerme, en, el)` | `()` | No (5) | Agrega `F0` y llama a `aux1` con el `tail`. |
| `aux1` | `(gato, duerme, en, el)` | `(F0)` | No (4) | Agrega `F1` y llama a `aux2`. |
| `aux2` | `(duerme, en, el)` | `(F0, F1)` | No (3) | Agrega `F2` y llama a `aux3`. |
| `aux3` | `(en, el)` | `(F0, F1, F2)` | Sí (2) | Caso base: devuelve `acc`. |

Hay cuatro llamados a `aux`: tres que agregan un fragmento y uno que corta. Los tres fragmentos coinciden con los $t - k + 1$ esperados.

#### Estado de la pila

Esta tabla muestra la pila lógica, es decir, los marcos que habría si cada llamado esperara al siguiente:

| Paso | Pila (de abajo hacia arriba) | Acción |
|------|------------------------------|--------|
| 1 | `fragmentos` | Se llama a `aux0`. |
| 2 | `fragmentos`, `aux0` | `aux0` agrega `F0` y llama a `aux1`. |
| 3 | `fragmentos`, `aux0`, `aux1` | `aux1` agrega `F1` y llama a `aux2`. |
| 4 | `fragmentos`, `aux0`, `aux1`, `aux2` | `aux2` agrega `F2` y llama a `aux3`. |
| 5 | `fragmentos`, `aux0`, `aux1`, `aux2`, `aux3` | `aux3` es el caso base y devuelve `acc`. |
| 6 | Se desapila todo sin operaciones pendientes | Cada llamado devuelve lo mismo que recibió. |

Como `aux` es de cola, en la práctica la pila **no crece**: el compilador convierte cada llamada recursiva en un salto y reutiliza un único marco para `aux`. La pila real tiene siempre dos marcos (`fragmentos` y `aux`), sin importar el tamaño del documento. Por eso `@tailrec` no solo documenta la intención, sino que evita el desbordamiento de pila con documentos largos.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as fragmentos(ts, 3)
    participant A0 as aux(resto de 5, acc vacío)
    participant A1 as aux(resto de 4, acc con F0)
    participant A2 as aux(resto de 3, acc con F0 y F1)
    participant A3 as aux(resto de 2, acc con F0, F1 y F2)

    Main->>A0: aux(ts, Vector())
    A0->>A1: acc :+ F0, resto.tail
    A1->>A2: acc :+ F1, resto.tail
    A2->>A3: acc :+ F2, resto.tail
    Note over A3: resto tiene menos de k palabras, caso base
    A3-->>A2: return Vector(F0, F1, F2)
    A2-->>A1: return Vector(F0, F1, F2)
    A1-->>A0: return Vector(F0, F1, F2)
    A0-->>Main: return Vector(F0, F1, F2)
```

#### Resultado

```
fragmentos(Vector("el", "gato", "duerme", "en", "el"), 3)
-> Vector(Vector(el, gato, duerme), Vector(gato, duerme, en), Vector(duerme, en, el))
```

Casos particulares:

- Con 2 palabras y $k = 3$, `aux` entra directamente por el caso base y devuelve `Vector()`.
- Con exactamente $k$ palabras, se agrega un solo fragmento y el siguiente llamado tiene un `resto` de $k - 1$ palabras, que corta.
- Con $k = 1$, cada palabra es un fragmento.

----------
## 4. Huellas y similitud entre dos documentos

### 4.1. Funciones `huella` y `huellas`

#### Descripción

`huella` devuelve el conjunto de fragmentos de un documento. Se apoya en `fragmentos` y convierte el vector resultante en `Set` con `toSet`, que elimina los fragmentos repetidos: un fragmento que aparece tres veces cuenta una sola vez. `huellas` aplica `huella` a todos los documentos del corpus con `map`, y conserva el orden.

Ninguna de las dos es recursiva por sí misma. La recursión ocurre dentro de `fragmentos`, que `huella` usa como una caja negra.

#### Código

Scala

```scala
def huella(d: Documento, k: Int): Huella =
  fragmentos(d._2, k).toSet

def huellas(c: Corpus, k: Int): Vector[Huella] =
  c.map(d => huella(d, k))
```

#### Ejecución paso a paso

**Ejemplo 1: un documento con fragmentos repetidos.**

Scala

```scala
huella(("x", Vector("el", "gato", "el", "gato", "el")), 2)
```

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `fragmentos(d._2, 2)` | `Vector((el, gato), (gato, el), (el, gato), (gato, el))` |
| 2 | `toSet` elimina los repetidos | `Set((el, gato), (gato, el))` |

El vector tiene $t - k + 1 = 4$ fragmentos y el conjunto solo 2, porque cada uno aparece dos veces. Esto ilustra que $|H_k(d)| \le t - k + 1$, con igualdad solo cuando el documento no repite ningún fragmento.

**Ejemplo 2: `huellas` sobre el Corpus A con $k = 3$.**

| Elemento | Documento | Fragmentos que devuelve `huella` | Tamaño |
|----------|-----------|-----------------------------------|--------|
| 0 | d0 | `(el, gato, duerme)`, `(gato, duerme, en)`, `(duerme, en, el)`, `(en, el, sofa)` | 4 |
| 1 | d1 | `(el, gato, duerme)`, `(gato, duerme, en)`, `(duerme, en, la)`, `(en, la, alfombra)` | 4 |
| 2 | d2 | `(la, lluvia, moja)`, `(lluvia, moja, el)`, `(moja, el, parque)` | 3 |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as huellas(corpusA, 3)
    participant M as c.map(d => huella(d, 3))
    participant H as huella(d, 3)
    participant Fr as fragmentos(d._2, 3)

    Main->>M: recorre los tres documentos
    M->>H: huella(d0, 3)
    H->>Fr: fragmentos de d0
    Fr-->>H: Vector de 4 fragmentos
    H-->>M: Set de 4 fragmentos
    M->>H: huella(d1, 3)
    H-->>M: Set de 4 fragmentos
    M->>H: huella(d2, 3)
    H-->>M: Set de 3 fragmentos
    M-->>Main: Vector(H0, H1, H2)
```

#### Resultado

```
huellas(corpusA, 3) -> Vector(H0, H1, H2), con tamaños 4, 4 y 3
```
### 4.2. Función `jaccard`

#### Descripción

El índice de Jaccard mide cuánto se parecen dos huellas:

$$J(A, B) = \frac{|A \cap B|}{|A \cup B|}, \qquad J(\emptyset, \emptyset) = 0$$

No hace falta calcular la unión: como $|A \cup B| = |A| + |B| - |A \cap B|$, basta con la intersección y los dos tamaños.

| Parte del código | Qué hace |
|------------------|----------|
| `h1.intersect(h2).size` | Cuenta los fragmentos comunes. |
| `h1.size + h2.size - inter` | Calcula el tamaño de la unión sin construirla. |
| `if (union == 0) 0.0` | Protege el caso de dos huellas vacías, para no dividir entre cero. |
| `inter.toDouble / union` | Convierte a `Double` antes de dividir, de lo contrario la división sería entera y daría 0. |

La función no es recursiva.

#### Código

Scala

```scala
def jaccard(h1: Huella, h2: Huella): Double = {
  val inter = h1.intersect(h2).size
  val union = h1.size + h2.size - inter
  if (union == 0) 0.0 else inter.toDouble / union
}
```

#### Ejecución paso a paso

Se usan las huellas $H_0$ y $H_1$ del Corpus A.

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `h1.intersect(h2)` | `Set((el, gato, duerme), (gato, duerme, en))` |
| 2 | `inter = ....size` | 2 |
| 3 | `union = 4 + 4 - 2` | 6 |
| 4 | `union == 0` | No |
| 5 | `inter.toDouble / union = 2.0 / 6` | 0.3333... |

Con $H_0$ y $H_2$ la intersección es vacía: `inter = 0`, `union = 4 + 3 - 0 = 7` y el resultado es $0/7 = 0{,}0$.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as jaccard(H0, H1)
    participant I as h1.intersect(h2)
    participant S as size

    Main->>I: fragmentos comunes
    I-->>Main: Set de 2 fragmentos
    Main->>S: tamaño de la intersección
    S-->>Main: return 2
    Note over Main: union = 4 + 4 - 2 = 6, distinta de cero
    Note over Main: return 2.0 / 6
```

#### Resultado

```
jaccard(H0, H1) -> 0.3333333333333333
jaccard(H0, H2) -> 0.0
jaccard(Set(), Set()) -> 0.0
```

----------
## 5. Parejas y comparación de parejas

### 5.1. Función `parejas`

#### Descripción

`parejas(n)` genera las $n(n-1)/2$ parejas $(i, j)$ con $0 \le i < j < n$, en orden, sin repetir y sin incluir $(i, i)$.

Se escribe con un `for` con `yield` de dos generadores. El segundo generador arranca en $i + 1$, y eso es lo que garantiza que $i < j$. El compilador traduce la expresión a `flatMap` y `map`:

```scala
(0 until n).flatMap(i => ((i + 1) until n).map(j => (i, j)))
```

La función no es recursiva. El `flatMap` exterior recorre los valores de $i$ y el `map` interior recorre los valores de $j$ para cada $i$.

#### Código

Scala

```scala
def parejas(n: Int): Vector[Pareja] =
  (for {
    i <- 0 until n
    j <- (i + 1) until n
  } yield (i, j)).toVector
```

#### Ejecución paso a paso

Se usa `parejas(4)`.

| `i` | Rango de `j` (`(i + 1) until 4`) | Parejas que produce |
|-----|-----------------------------------|---------------------|
| 0 | 1, 2, 3 | `(0,1)`, `(0,2)`, `(0,3)` |
| 1 | 2, 3 | `(1,2)`, `(1,3)` |
| 2 | 3 | `(2,3)` |
| 3 | (vacío) | ninguna |

Total: $3 + 2 + 1 + 0 = 6 = 4 \cdot 3 / 2$.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as parejas(4)
    participant FM as (0 until 4).flatMap(i => ...)
    participant MP as ((i + 1) until 4).map(j => (i, j))

    Main->>FM: recorre i = 0, 1, 2, 3
    FM->>MP: i = 0
    MP-->>FM: (0,1), (0,2), (0,3)
    FM->>MP: i = 1
    MP-->>FM: (1,2), (1,3)
    FM->>MP: i = 2
    MP-->>FM: (2,3)
    FM->>MP: i = 3
    MP-->>FM: vacío
    FM-->>Main: seis parejas concatenadas
    Note over Main: toVector y return
```

#### Resultado

```
parejas(4) -> Vector((0,1), (0,2), (0,3), (1,2), (1,3), (2,3))
```

Con $n = 0$ o $n = 1$ el resultado es `Vector()`.

### 5.2. Función `similitudes`

#### Descripción

`similitudes` recibe las huellas de todo el corpus y un vector de parejas, y devuelve para cada pareja su medición `(i, j, similitud)`, en el mismo orden de las parejas.

Es un `map` sobre `ps`. La función que se le pasa a `map` usa reconocimiento de patrones, `{ case (i, j) => ... }`, para separar la pareja en sus dos componentes, y luego calcula `jaccard(hs(i), hs(j))`. No es recursiva.

Recibe todas las huellas y las parejas por separado a propósito: así la misma función sirve para la solución directa (todas las parejas) y para la del índice (solo las candidatas).

#### Código

Scala

```scala
def similitudes(hs: Vector[Huella], ps: Vector[Pareja]): Vector[Medicion] =
  ps.map { case (i, j) => (i, j, jaccard(hs(i), hs(j))) }
```

#### Ejecución paso a paso

Se usa el Corpus B con $k = 3$ y `ps = parejas(4)`.

| Pareja `(i, j)` | $\lvert H_i \rvert$ | $\lvert H_j \rvert$ | Intersección | Unión | Medición |
|-----------------|---------------------|---------------------|--------------|-------|----------|
| `(0,1)` | 7 | 7 | 6 | 7 + 7 - 6 = 8 | `(0, 1, 0.75)` |
| `(0,2)` | 7 | 6 | 0 | 13 | `(0, 2, 0.0)` |
| `(0,3)` | 7 | 6 | 0 | 13 | `(0, 3, 0.0)` |
| `(1,2)` | 7 | 6 | 0 | 13 | `(1, 2, 0.0)` |
| `(1,3)` | 7 | 6 | 0 | 13 | `(1, 3, 0.0)` |
| `(2,3)` | 6 | 6 | 4 | 6 + 6 - 4 = 8 | `(2, 3, 0.5)` |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as similitudes(hs, ps)
    participant M as ps.map(...)
    participant J as jaccard(hs(i), hs(j))

    Main->>M: recorre las 6 parejas
    M->>J: pareja (0,1)
    J-->>M: 0.75
    M->>J: pareja (0,2)
    J-->>M: 0.0
    Note over M: así con (0,3), (1,2) y (1,3)
    M->>J: pareja (2,3)
    J-->>M: 0.5
    M-->>Main: Vector de 6 mediciones en el orden de ps
```

#### Resultado

```
similitudes(hs, parejas(4))
-> Vector((0,1,0.75), (0,2,0.0), (0,3,0.0), (1,2,0.0), (1,3,0.0), (2,3,0.5))
```

----------
## 6. El índice invertido

### 6.1. Función `indiceInvertido`

#### Descripción

`indiceInvertido` asocia a cada fragmento el conjunto de documentos en los que aparece, identificando cada documento por su posición en el vector de huellas. Se construye en tres etapas:

| Etapa | Código | Qué produce |
|-------|--------|-------------|
| 1 | `for { (h, i) <- hs.zipWithIndex; g <- h } yield (g, i)` | Un vector con una pareja `(fragmento, documento)` por cada fragmento de cada huella. |
| 2 | `pares.groupBy(_._1)` | Un mapa que agrupa las parejas por fragmento. |
| 3 | `.map { case (g, lista) => (g, lista.map(_._2).toSet) }` | Deja en cada fragmento solo el conjunto de posiciones de documento. |

`zipWithIndex` es lo que permite saber de qué documento viene cada huella sin usar una variable de conteo que cambie. La función no es recursiva.

#### Código

Scala

```scala
def indiceInvertido(hs: Vector[Huella]): Indice = {
  val pares = for {
    (h, i) <- hs.zipWithIndex
    g <- h
  } yield (g, i)
  pares.groupBy(_._1).map { case (g, lista) => (g, lista.map(_._2).toSet) }
}
```

#### Ejecución paso a paso

Se usa el Corpus A con $k = 3$, es decir, `hs = Vector(H0, H1, H2)`. Para escribir menos, los fragmentos se abrevian por su primera palabra y se escriben completos en la tabla del paso 3.

**Paso 1.** `hs.zipWithIndex` produce `Vector((H0, 0), (H1, 1), (H2, 2))`.

**Paso 2.** El `for` genera una pareja por cada fragmento de cada huella: 4 de $H_0$, 4 de $H_1$ y 3 de $H_2$, es decir, 11 parejas `(fragmento, documento)`.

**Paso 3.** `groupBy(_._1)` junta las parejas con el mismo fragmento. Salen 9 grupos, porque dos fragmentos están repetidos entre $d_0$ y $d_1$:

| Fragmento | Parejas agrupadas | Conjunto de documentos |
|-----------|-------------------|------------------------|
| `(el, gato, duerme)` | `(g,0)`, `(g,1)` | `{0, 1}` |
| `(gato, duerme, en)` | `(g,0)`, `(g,1)` | `{0, 1}` |
| `(duerme, en, el)` | `(g,0)` | `{0}` |
| `(en, el, sofa)` | `(g,0)` | `{0}` |
| `(duerme, en, la)` | `(g,1)` | `{1}` |
| `(en, la, alfombra)` | `(g,1)` | `{1}` |
| `(la, lluvia, moja)` | `(g,2)` | `{2}` |
| `(lluvia, moja, el)` | `(g,2)` | `{2}` |
| `(moja, el, parque)` | `(g,2)` | `{2}` |

**Paso 4.** El `map` final transforma cada lista de parejas en el conjunto de sus posiciones de documento (la última columna de la tabla).

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as indiceInvertido(hs)
    participant Z as hs.zipWithIndex
    participant FY as for con yield (flatMap y map)
    participant G as pares.groupBy(_._1)
    participant M as map(g, lista => g, ids.toSet)

    Main->>Z: numera las huellas
    Z-->>Main: (H0,0), (H1,1), (H2,2)
    Main->>FY: un par por cada fragmento
    FY-->>Main: vector de 11 pares (fragmento, documento)
    Main->>G: agrupa por fragmento
    G-->>Main: mapa con 9 grupos
    Main->>M: deja solo los documentos de cada grupo
    M-->>Main: Map de 9 fragmentos a Set de documentos
```

#### Resultado

```
indiceInvertido(Vector(H0, H1, H2))
-> Map(
     (el, gato, duerme)   -> Set(0, 1),
     (gato, duerme, en)   -> Set(0, 1),
     (duerme, en, el)     -> Set(0),
     (en, el, sofa)       -> Set(0),
     (duerme, en, la)     -> Set(1),
     (en, la, alfombra)   -> Set(1),
     (la, lluvia, moja)   -> Set(2),
     (lluvia, moja, el)   -> Set(2),
     (moja, el, parque)   -> Set(2))
```

### 6.2. Función `parejasCandidatas`

#### Descripción

`parejasCandidatas` recibe el índice y devuelve, sin repetir, las parejas $(i, j)$ con $i < j$ que comparten al menos un fragmento. Una pareja es candidata si algún conjunto del índice contiene a los dos documentos.

| Parte del código | Qué hace |
|------------------|----------|
| `idx.values.toVector` | Toma solo los conjuntos de documentos (los valores del mapa). |
| `docs <- ...; a <- docs; b <- docs; if a < b` | Para cada conjunto, forma todas las parejas $(a, b)$ con $a < b$. El `if` evita la pareja de un documento consigo mismo y las parejas repetidas en sentido contrario. |
| `todas.distinct` | Quita las repeticiones: una misma pareja puede salir de varios fragmentos. |
| `.sorted` | Ordena las parejas. El orden en que se recorre un `Map` no está garantizado, y así el resultado siempre sale igual. |

El `for` con `yield` se traduce a `flatMap`, `withFilter` y `map`. La función no es recursiva.

#### Código

Scala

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

#### Ejecución paso a paso

Se usa el índice del Corpus A calculado en la sección anterior.

| Conjunto del índice | Parejas $(a, b)$ con $a < b$ |
|---------------------|------------------------------|
| `{0, 1}` (de `(el, gato, duerme)`) | `(0,1)` |
| `{0, 1}` (de `(gato, duerme, en)`) | `(0,1)` |
| Los otros siete conjuntos, de un solo documento | ninguna (no hay $a < b$ con un solo elemento) |

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `todas` | `Vector((0,1), (0,1))` |
| 2 | `distinct` | `Vector((0,1))` |
| 3 | `sorted` | `Vector((0,1))` |

La pareja `(0,1)` apareció dos veces porque $d_0$ y $d_1$ comparten dos fragmentos, y `distinct` la reduce a una. De las tres parejas posibles `(0,1)`, `(0,2)` y `(1,2)`, solo se queda una candidata, como dice el enunciado.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as parejasCandidatas(idx)
    participant V as idx.values.toVector
    participant FM as for con yield (flatMap, withFilter, map)
    participant D as distinct
    participant S as sorted

    Main->>V: conjuntos de documentos
    V-->>Main: Vector de 9 conjuntos
    Main->>FM: forma las parejas a menor que b de cada conjunto
    FM-->>Main: Vector((0,1), (0,1))
    Main->>D: quita repetidas
    D-->>Main: Vector((0,1))
    Main->>S: ordena
    S-->>Main: Vector((0,1))
```

#### Resultado

```
parejasCandidatas(indice del Corpus A) -> Vector((0,1))
```

----------

## 7. Ranking y soluciones completas secuenciales

### 7.1. Función `ranking`

#### Descripción

`ranking` se queda con las mediciones que alcanzan el umbral $\tau$, las ordena de mayor a menor similitud y las trunca a las primeras $p$.

| Etapa | Código | Qué hace |
|-------|--------|----------|
| 1 | `filter(_._3 >= umbral)` | Conserva las mediciones cuya similitud llega al umbral. |
| 2 | `sortBy { case (i, j, s) => (-s, i, j) }` | Ordena por similitud descendente (con `-s`) y desempata por $i$ y luego por $j$. |
| 3 | `take(p)` | Se queda con las $p$ primeras. |

El desempate es importante: sin él, dos mediciones con la misma similitud quedarían en el orden en que llegaron, y ese orden puede cambiar entre la versión secuencial y la paralela. Con la clave `(-s, i, j)` el resultado depende solo de los datos. La función no es recursiva.

#### Código

Scala

```scala
def ranking(ss: Vector[Medicion], umbral: Double, p: Int): Vector[Medicion] =
  ss.filter(_._3 >= umbral)
    .sortBy { case (i, j, s) => (-s, i, j) }
    .take(p)
```

#### Ejecución paso a paso

**Ejemplo 1: las mediciones del Corpus B**, con `umbral = 0.3` y `p = 5`.

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `filter(_._3 >= 0.3)` | `Vector((0,1,0.75), (2,3,0.5))` (las otras cuatro valen 0.0) |
| 2 | Claves de `sortBy` | `(0,1,0.75)` tiene la clave `(-0.75, 0, 1)` y `(2,3,0.5)` tiene `(-0.5, 2, 3)`. Como $-0{,}75 < -0{,}5$, la primera va antes |
| 3 | `take(5)` | Quedan solo 2, y los devuelve todos |

**Ejemplo 2: empate y truncamiento.** Con

```scala
ss = Vector((2,3,0.5), (0,1,0.5), (0,2,0.9), (1,3,0.1))
```

`umbral = 0.3` y `p = 2`:

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `filter` quita `(1,3,0.1)` | `Vector((2,3,0.5), (0,1,0.5), (0,2,0.9))` |
| 2 | Claves de `sortBy` | `(0,2,0.9)` → `(-0.9, 0, 2)`; `(0,1,0.5)` → `(-0.5, 0, 1)`; `(2,3,0.5)` → `(-0.5, 2, 3)` |
| 3 | Orden resultante | `(0,2,0.9)`, `(0,1,0.5)`, `(2,3,0.5)`. El empate de 0.5 se rompe por $i$: gana `(0,1)` |
| 4 | `take(2)` | `Vector((0,2,0.9), (0,1,0.5))` |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as ranking(ss, 0.3, 2)
    participant F as filter(_._3 mayor o igual que umbral)
    participant S as sortBy(-s, i, j)
    participant T as take(2)

    Main->>F: 4 mediciones
    F-->>Main: 3 mediciones
    Main->>S: ordena por clave
    S-->>Main: (0,2,0.9), (0,1,0.5), (2,3,0.5)
    Main->>T: primeras 2
    T-->>Main: (0,2,0.9), (0,1,0.5)
```

#### Resultado

```
ranking(mediciones del Corpus B, 0.3, 5) -> Vector((0,1,0.75), (2,3,0.5))
ranking(Vector((2,3,0.5), (0,1,0.5), (0,2,0.9), (1,3,0.1)), 0.3, 2)
-> Vector((0,2,0.9), (0,1,0.5))
```

### 7.2. Función `detectarDirecto`

#### Descripción

Es la solución directa: calcula las huellas, compara las $n(n-1)/2$ parejas y arma el ranking. No tiene lógica propia, sino que compone las funciones anteriores:

```
ranking( similitudes( huellas(c, k), parejas(n) ), umbral, p )
```

Se calcula `hs = huellas(c, k)` una sola vez, y de ahí sale `hs.length` como número de documentos para generar las parejas.

#### Código

Scala

```scala
def detectarDirecto(c: Corpus, k: Int, umbral: Double,
                    p: Int): Vector[Medicion] = {
  val hs = huellas(c, k)
  ranking(similitudes(hs, parejas(hs.length)), umbral, p)
}
```

#### Ejecución paso a paso

Se usa el Corpus B con `k = 3`, `umbral = 0.3` y `p = 5`.

| Etapa | Función | Resultado |
|-------|---------|-----------|
| 1 | `huellas(c, 3)` | 4 huellas de tamaños 7, 7, 6 y 6 |
| 2 | `parejas(4)` | 6 parejas |
| 3 | `similitudes(hs, ps)` | 6 mediciones (todas las parejas se comparan) |
| 4 | `ranking(ss, 0.3, 5)` | `Vector((0,1,0.75), (2,3,0.5))` |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as detectarDirecto(c, 3, 0.3, 5)
    participant H as huellas
    participant P as parejas
    participant S as similitudes
    participant R as ranking

    Main->>H: huellas(c, 3)
    H-->>Main: Vector de 4 huellas
    Main->>P: parejas(4)
    P-->>Main: 6 parejas
    Main->>S: similitudes(hs, ps)
    S-->>Main: 6 mediciones
    Main->>R: ranking(ss, 0.3, 5)
    R-->>Main: (0,1,0.75), (2,3,0.5)
```

#### Resultado

```
detectarDirecto(corpusB, 3, 0.3, 5) -> Vector((0,1,0.75), (2,3,0.5))
```

### 7.3. Función `detectarConIndice`

#### Descripción

Es la solución con índice. Igual que la directa, pero entre las huellas y las comparaciones intercala el índice invertido y solo compara las parejas candidatas:

```
ranking( similitudes( hs, parejasCandidatas( indiceInvertido(hs) ) ), umbral, p )
```

La idea de fondo es que una pareja que no es candidata comparte cero fragmentos, así que su similitud es 0 sin necesidad de calcularla. Por eso, para todo $\tau > 0$ las dos soluciones deben dar el mismo ranking.

#### Código

Scala

```scala
def detectarConIndice(c: Corpus, k: Int, umbral: Double,
                      p: Int): Vector[Medicion] = {
  val hs = huellas(c, k)
  ranking(similitudes(hs, parejasCandidatas(indiceInvertido(hs))), umbral, p)
}
```

#### Ejecución paso a paso

Se usa el mismo Corpus B con `k = 3`, `umbral = 0.3` y `p = 5`.

| Etapa | Función | Resultado |
|-------|---------|-----------|
| 1 | `huellas(c, 3)` | 4 huellas de tamaños 7, 7, 6 y 6 |
| 2 | `indiceInvertido(hs)` | 16 fragmentos distintos, 10 de ellos presentes en dos documentos (6 en `{0, 1}` y 4 en `{2, 3}`) |
| 3 | `parejasCandidatas(idx)` | `Vector((0,1), (2,3))`: solo 2 de las 6 parejas |
| 4 | `similitudes(hs, candidatas)` | `Vector((0,1,0.75), (2,3,0.5))`: solo se calculan 2 similitudes |
| 5 | `ranking(ss, 0.3, 5)` | `Vector((0,1,0.75), (2,3,0.5))` |

El resultado es igual al de `detectarDirecto`, pero se calcularon 2 índices de Jaccard en lugar de 6.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as detectarConIndice(c, 3, 0.3, 5)
    participant H as huellas
    participant I as indiceInvertido
    participant C as parejasCandidatas
    participant S as similitudes
    participant R as ranking

    Main->>H: huellas(c, 3)
    H-->>Main: Vector de 4 huellas
    Main->>I: indiceInvertido(hs)
    I-->>Main: Map de 16 fragmentos
    Main->>C: parejasCandidatas(idx)
    C-->>Main: (0,1), (2,3)
    Main->>S: similitudes(hs, candidatas)
    S-->>Main: (0,1,0.75), (2,3,0.5)
    Main->>R: ranking(ss, 0.3, 5)
    R-->>Main: (0,1,0.75), (2,3,0.5)
```

#### Resultado

```
detectarConIndice(corpusB, 3, 0.3, 5) -> Vector((0,1,0.75), (2,3,0.5))
```

----------
## 8. Versiones paralelas

Todas las versiones paralelas usan `parallel` del paquete `common`. La expresión `parallel(a, b)` evalúa `a` y `b` al mismo tiempo y devuelve la pareja `(resultadoA, resultadoB)` solo cuando las dos terminaron. Por eso la pareja que devuelve se puede desestructurar con `val (x, y) = parallel(...)`.

Dos tipos de paralelismo aparecen en el proyecto:

- **Paralelismo de datos**: la misma operación sobre partes distintas de los datos (`huellasPar`, `indiceInvertidoPar`).
- **Paralelismo de tareas**: tareas distintas que no dependen entre sí (`detectarDirectoPar`) y reparto recursivo de las comparaciones (`similitudesPar`).

### 8.1. Función `huellasPar`

#### Descripción

Cada documento se resume por separado, sin mirar a los demás, así que es paralelismo de datos en su forma más directa. La función parte el corpus en dos mitades, resume cada una con la función secuencial `huellas` y concatena los resultados.

| Parte | Qué hace |
|-------|----------|
| `val m = c.size / 2` | Calcula el punto de corte. |
| `c.slice(0, m)` y `c.slice(m, c.size)` | Las dos mitades. No comparten documentos y juntas cubren todo el corpus. |
| `parallel(huellas(..., k), huellas(..., k))` | Resume las dos mitades a la vez. |
| `a ++ b` | Concatena primero la mitad izquierda y luego la derecha, de modo que el orden original se conserva. |

No es recursiva: el reparto se hace una sola vez en dos mitades.

#### Código

Scala

```scala
def huellasPar(c: Corpus, k: Int): Vector[Huella] = {
  val m = c.size/2
  val (a,b) = parallel(
    huellas(c.slice(0,m),k), huellas(c.slice(m,c.size),k)
  )
  a ++ b
}
```

#### Ejecución paso a paso

Se usa el Corpus A con $k = 3$ (3 documentos).

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `m = 3 / 2` | 1 |
| 2 | Mitad izquierda: `c.slice(0, 1)` | `Vector(d0)` |
| 3 | Mitad derecha: `c.slice(1, 3)` | `Vector(d1, d2)` |
| 4 | Tarea 1: `huellas(Vector(d0), 3)` | `Vector(H0)` |
| 4 | Tarea 2 (a la vez): `huellas(Vector(d1, d2), 3)` | `Vector(H1, H2)` |
| 5 | `a ++ b` | `Vector(H0, H1, H2)` |

Es el mismo resultado de `huellas(corpusA, 3)`, en el mismo orden.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as huellasPar(c, 3)
    participant T1 as huellas(Vector(d0), 3)
    participant T2 as huellas(Vector(d1, d2), 3)

    Note over Main: m = 3 / 2 = 1
    Main->>T1: mitad izquierda (en paralelo con T2)
    Main->>T2: mitad derecha (en paralelo con T1)
    T1-->>Main: Vector(H0)
    T2-->>Main: Vector(H1, H2)
    Note over Main: a ++ b conserva el orden
    Note over Main: return Vector(H0, H1, H2)
```

#### Resultado

```
huellasPar(corpusA, 3) -> Vector(H0, H1, H2)
```

Con un corpus de 0 o 1 documentos funciona igual: `m = 0` y una de las mitades queda vacía.

### 8.2. Función `similitudesPar`

#### Descripción

Aquí está el grueso del trabajo, porque el número de parejas crece con el cuadrado del número de documentos. Se reparte con **dividir y vencer** sobre el vector de parejas:

| Caso | Condición | Qué hace |
|------|-----------|----------|
| Base | `ps.size <= corte \|\| corte <= 0` | Resuelve secuencialmente con `similitudes(hs, ps)`. |
| Recursivo | `ps.size > corte` y `corte > 0` | Parte `ps` en dos mitades, las resuelve con `parallel` y concatena con `++`. |

**Tipo de recursión: binaria (en árbol).** Cada llamado recursivo genera dos llamados, y la concatenación `a ++ b` queda pendiente hasta que ambos terminan, de modo que no es de cola.

**Justificación de los casos y terminación:**

- Si `corte >= 1` y el tramo tiene más de `corte` parejas, entonces tiene al menos 2. Por eso $m = \lfloor |ps| / 2 \rfloor \ge 1$ y las dos mitades son no vacías y estrictamente más cortas que el tramo original. La recursión termina porque cada llamado trabaja sobre un vector más corto.
- Si `corte <= 0` se resuelve todo en secuencial, sin repartir. Este caso evita una recursión que nunca llegaría a su base.
- Todas las ramas comparten el mismo `hs`, que solo se lee. Como los datos son inmutables, las tareas paralelas no pueden interferir entre sí.
- `a ++ b` conserva el orden de `ps`, de modo que el resultado sale en el mismo orden que el de la versión secuencial.

El valor de `corte` decide cuánto se reparte. Con un corte grande hay pocas tareas y se desaprovechan núcleos. Con uno pequeño hay muchas tareas y el costo de crearlas empieza a pesar. Ese análisis con tiempos medidos se presenta en el informe de paralelización.

#### Código

Scala

```scala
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
```

#### Ejecución paso a paso

Se usa el Corpus B con $k = 3$, `ps = parejas(4)` (6 parejas) y `corte = 2`. Las huellas $H_0, \dots, H_3$ son las del Corpus B.

Los llamados se nombran de la `A` a la `G`:

| Llamado | Tramo de parejas | Tamaño | ¿Tamaño > 2? | Acción |
|---------|------------------|--------|--------------|--------|
| A | `(0,1)`, `(0,2)`, `(0,3)`, `(1,2)`, `(1,3)`, `(2,3)` | 6 | Sí | `m = 3`: se parte en B y C, que van en paralelo |
| B | `(0,1)`, `(0,2)`, `(0,3)` | 3 | Sí | `m = 1`: se parte en D y E |
| C | `(1,2)`, `(1,3)`, `(2,3)` | 3 | Sí | `m = 1`: se parte en F y G |
| D | `(0,1)` | 1 | No | `similitudes` → `(0,1,0.75)` |
| E | `(0,2)`, `(0,3)` | 2 | No | `similitudes` → `(0,2,0.0)`, `(0,3,0.0)` |
| F | `(1,2)` | 1 | No | `similitudes` → `(1,2,0.0)` |
| G | `(1,3)`, `(2,3)` | 2 | No | `similitudes` → `(1,3,0.0)`, `(2,3,0.5)` |

B y C se ejecutan en paralelo entre sí. Dentro de B, D y E también van en paralelo, y dentro de C lo hacen F y G. Las cuatro hojas (D, E, F y G) son las únicas que calculan índices de Jaccard.

#### Estado de la pila

Cada tarea tiene su propia pila. Esta tabla muestra los marcos activos en la rama de B (la de C es simétrica):

| Paso | Marcos activos en la rama de B (de abajo hacia arriba) | Acción |
|------|--------------------------------------------------------|--------|
| 1 | `similitudesPar(A)` | A parte el tramo y lanza B y C. |
| 2 | `similitudesPar(A)`, `similitudesPar(B)` | B parte su tramo y lanza D y E. |
| 3 | `similitudesPar(A)`, `similitudesPar(B)`, `similitudesPar(D)` | D es base: calcula `(0,1,0.75)`. |
| 4 | `similitudesPar(A)`, `similitudesPar(B)`, `similitudesPar(E)` | E es base: calcula `(0,2,0.0)`, `(0,3,0.0)`. |
| 5 | `similitudesPar(A)`, `similitudesPar(B)` | B combina `D ++ E`. |
| 6 | `similitudesPar(A)` | A combina `B ++ C` cuando las dos ramas terminaron. |

La profundidad máxima de la pila de una rama es $\lceil \log_2(6 / 2) \rceil + 1$ marcos de `similitudesPar`, que crece como $\log_2$ del tamaño y no como el tamaño mismo.

#### Combinación de los resultados

| Llamado | Combinación | Resultado |
|---------|-------------|-----------|
| B | `D ++ E` | `Vector((0,1,0.75), (0,2,0.0), (0,3,0.0))` |
| C | `F ++ G` | `Vector((1,2,0.0), (1,3,0.0), (2,3,0.5))` |
| A | `B ++ C` | `Vector((0,1,0.75), (0,2,0.0), (0,3,0.0), (1,2,0.0), (1,3,0.0), (2,3,0.5))` |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant A as A: 6 parejas
    participant B as B: 3 parejas
    participant C as C: 3 parejas
    participant D as D: 1 pareja
    participant E as E: 2 parejas
    participant F as F: 1 pareja
    participant G as G: 2 parejas

    Note over A: 6 es mayor que el corte 2, m = 3
    A->>B: mitad izquierda (en paralelo con C)
    A->>C: mitad derecha (en paralelo con B)
    Note over B: 3 es mayor que 2, m = 1
    B->>D: primera parte (en paralelo con E)
    B->>E: segunda parte (en paralelo con D)
    D-->>B: return (0,1,0.75), caso base
    E-->>B: return (0,2,0.0), (0,3,0.0), caso base
    Note over B: B = D ++ E
    Note over C: 3 es mayor que 2, m = 1
    C->>F: primera parte (en paralelo con G)
    C->>G: segunda parte (en paralelo con F)
    F-->>C: return (1,2,0.0), caso base
    G-->>C: return (1,3,0.0), (2,3,0.5), caso base
    Note over C: C = F ++ G
    B-->>A: return 3 mediciones
    C-->>A: return 3 mediciones
    Note over A: A = B ++ C
```

#### Resultado

```
similitudesPar(hs, parejas(4), 2)
-> Vector((0,1,0.75), (0,2,0.0), (0,3,0.0), (1,2,0.0), (1,3,0.0), (2,3,0.5))
```

Es idéntico a `similitudes(hs, parejas(4))`, con las mismas mediciones en el mismo orden.

Casos particulares:

- Con `corte >= ps.size` no se reparte nada: se llama directamente a `similitudes`.
- Con `corte = 1` se parte hasta llegar a tramos de una sola pareja.
- Con `corte <= 0` se resuelve todo en secuencial.
### 8.3. Función `fusionar`

#### Descripción

`fusionar` une dos índices en uno solo. No es una unión cualquiera de mapas: cuando un fragmento está en los dos, el conjunto resultante es la **unión de los dos conjuntos de documentos**. Con la unión de mapas normal de Scala, el valor de un lado pisaría al del otro y se perderían documentos.

Se resuelve con `foldLeft`, una función de alto orden que va acumulando un resultado:

| Parte | Qué hace |
|-------|----------|
| `i1.foldLeft(i2)` | El acumulador arranca en `i2`; se recorre cada entrada de `i1`. |
| `resultado.get(fragmento)` | Busca si el fragmento ya está en el acumulador. |
| `.map(_ ++ documentos).getOrElse(documentos)` | Si está, une los dos conjuntos; si no, usa los documentos de `i1`. |
| `resultado + (fragmento -> conjuntos)` | Devuelve un mapa nuevo con la entrada actualizada. |

No es recursiva: `foldLeft` encapsula el recorrido y no se usa ninguna variable que cambie, sino que cada paso produce un mapa nuevo.

#### Código

Scala

```scala
def fusionar(i1: Indice, i2: Indice): Indice = {
  i1.foldLeft(i2) {
    case (resultado, (fragmento, documentos)) => {
      val conjuntos = resultado.get(fragmento).map(_ ++ documentos).getOrElse(documentos)
      resultado + (fragmento -> conjuntos)
    }
  }
}
```

#### Ejecución paso a paso

Se usan dos índices pequeños que salen de partir el Corpus A (los de la sección siguiente). `i1` es el de la mitad izquierda y `i2` es el de la mitad derecha **ya con las posiciones corregidas**:

```
i1 = Map( (el, gato, duerme) -> Set(0),  (gato, duerme, en) -> Set(0),
          (duerme, en, el)   -> Set(0),  (en, el, sofa)     -> Set(0) )

i2 = Map( (el, gato, duerme) -> Set(1),  (gato, duerme, en) -> Set(1),
          (duerme, en, la)   -> Set(1),  (en, la, alfombra) -> Set(1),
          (la, lluvia, moja) -> Set(2),  (lluvia, moja, el) -> Set(2),
          (moja, el, parque) -> Set(2) )
```

El acumulador arranca en `i2` (7 entradas). Se recorren las 4 entradas de `i1`:

| Paso | Entrada de `i1` | ¿Está en el acumulador? | Conjunto que se guarda | Tamaño del acumulador |
|------|-----------------|-------------------------|------------------------|-----------------------|
| 1 | `(el, gato, duerme) -> {0}` | Sí, con `{1}` | `{1} ++ {0}` = `{0, 1}` | 7 |
| 2 | `(gato, duerme, en) -> {0}` | Sí, con `{1}` | `{1} ++ {0}` = `{0, 1}` | 7 |
| 3 | `(duerme, en, el) -> {0}` | No | `{0}` | 8 |
| 4 | `(en, el, sofa) -> {0}` | No | `{0}` | 9 |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as fusionar(i1, i2)
    participant FL as i1.foldLeft(i2)
    participant Acc as acumulador (mapa)

    Main->>FL: acumulador inicial i2 (7 entradas)
    FL->>Acc: entrada (el, gato, duerme) -> {0}
    Acc-->>FL: mapa con esa entrada en {0, 1}
    FL->>Acc: entrada (gato, duerme, en) -> {0}
    Acc-->>FL: mapa con esa entrada en {0, 1}
    FL->>Acc: entrada (duerme, en, el) -> {0}
    Acc-->>FL: mapa de 8 entradas
    FL->>Acc: entrada (en, el, sofa) -> {0}
    Acc-->>FL: mapa de 9 entradas
    FL-->>Main: return el mapa final
```

#### Resultado

```
fusionar(i1, i2) -> índice de 9 fragmentos,
                    igual a indiceInvertido(Vector(H0, H1, H2))
```
### 8.4. Función `indiceInvertidoPar`

#### Descripción

Construye en paralelo el índice de cada mitad del corpus y luego los fusiona con `fusionar`. Como en `huellasPar`, el reparto se hace una sola vez, así que la función no es recursiva.

La mitad derecha requiere un cuidado especial. `indiceInvertido(hs.slice(m, hs.size))` se calcula sobre un vector que **empieza en cero**, así que numera sus documentos $0, 1, 2, \dots$ cuando en el corpus completo son $m, m + 1, m + 2, \dots$. Por eso, antes de fusionar, se suma `m` a cada posición del lado derecho:

```scala
indiceInvertido(hs.slice(m, hs.size)).map {
  case (fragmento, documentos) => fragmento -> documentos.map(_ + m)
}
```

Este desplazamiento es el error más fácil de cometer, porque nada en los tipos lo advierte: sigue siendo un `Map[Fragmento, Set[Int]]` válido, pero apuntaría a documentos equivocados.

#### Código

Scala

```scala
def indiceInvertidoPar(hs: Vector[Huella]): Indice = {
  val m = hs.size/2
  val (a,b) = parallel(
    indiceInvertido(hs.slice(0,m)), indiceInvertido(hs.slice(m,hs.size)).map({
      case(fragmento, documentos) => fragmento -> documentos.map(_ + m)
    })
  )
  fusionar(a,b)
}
```

#### Ejecución paso a paso

Se usa el Corpus A con $k = 3$, es decir, `hs = Vector(H0, H1, H2)`.

| Paso | Operación | Resultado |
|------|-----------|-----------|
| 1 | `m = 3 / 2` | 1 |
| 2 | Tarea 1: `indiceInvertido(Vector(H0))` | Los 4 fragmentos de $H_0$, todos con `{0}` |
| 3 | Tarea 2 (a la vez): `indiceInvertido(Vector(H1, H2))` | $H_1$ queda con la posición 0 y $H_2$ con la posición 1 |
| 4 | Se suma `m = 1` a las posiciones del lado derecho | $H_1$ pasa a la posición 1 y $H_2$ a la 2 |
| 5 | `fusionar(a, b)` | Índice de 9 fragmentos |

Posiciones del lado derecho antes y después del desplazamiento:

| Fragmento | Antes (posición local) | Después (posición real) |
|-----------|------------------------|-------------------------|
| `(el, gato, duerme)` | `{0}` | `{1}` |
| `(gato, duerme, en)` | `{0}` | `{1}` |
| `(duerme, en, la)` | `{0}` | `{1}` |
| `(en, la, alfombra)` | `{0}` | `{1}` |
| `(la, lluvia, moja)` | `{1}` | `{2}` |
| `(lluvia, moja, el)` | `{1}` | `{2}` |
| `(moja, el, parque)` | `{1}` | `{2}` |

**Qué pasaría sin el desplazamiento.** Al fusionar, el fragmento `(el, gato, duerme)` tendría `{0}` en los dos lados y quedaría `{0} ++ {0} = {0}`: se perdería el documento 1. Además, `(la, lluvia, moja)` apuntaría al documento 1 en lugar del 2. Con el desplazamiento queda `{0} ++ {1} = {0, 1}`, correcto.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as indiceInvertidoPar(hs)
    participant T1 as indiceInvertido(Vector(H0))
    participant T2 as indiceInvertido(Vector(H1, H2))
    participant Des as map: documentos.map(_ + 1)
    participant Fu as fusionar(a, b)

    Note over Main: m = 3 / 2 = 1
    Main->>T1: mitad izquierda (en paralelo con T2)
    Main->>T2: mitad derecha (en paralelo con T1)
    T2->>Des: corrige posiciones locales
    Des-->>T2: posiciones reales 1 y 2
    T1-->>Main: índice a, con posición 0
    T2-->>Main: índice b, con posiciones 1 y 2
    Main->>Fu: fusionar(a, b)
    Fu-->>Main: índice de 9 fragmentos
```

#### Resultado

```
indiceInvertidoPar(Vector(H0, H1, H2)) == indiceInvertido(Vector(H0, H1, H2))
```

### 8.5. Función `detectarDirectoPar`

#### Descripción

Es la solución directa con paralelismo. Aprovecha que hay dos tareas independientes entre sí:

- Calcular las huellas (`huellasPar`), que depende del corpus.
- Generar las parejas (`parejas(c.size)`), que depende solo del número de documentos.

Como ninguna necesita el resultado de la otra, se lanzan juntas con `parallel`. Después, con las dos listas, se miden todas las parejas con `similitudesPar` (que reparte por dividir y vencer) y se arma el ranking.

No es recursiva por sí misma: la recursión ocurre dentro de `similitudesPar`.

#### Código

Scala

```scala
def detectarDirectoPar(c: Corpus, k: Int, umbral: Double, p: Int,
                       corte: Int): Vector[Medicion] = {
  val (a,b) = parallel(
    huellasPar(c,k),parejas(c.size)
  )
  ranking(similitudesPar(a,b,corte),umbral,p)
}
```

#### Ejecución paso a paso

Se usa el Corpus B con `k = 3`, `umbral = 0.3`, `p = 5` y `corte = 2`.

| Etapa | ¿Paralelo? | Función | Resultado |
|-------|------------|---------|-----------|
| 1 | Sí, tarea 1 | `huellasPar(c, 3)` | `a`: 4 huellas de tamaños 7, 7, 6 y 6 |
| 1 | Sí, tarea 2 | `parejas(4)` | `b`: 6 parejas |
| 2 | Sí (por dentro) | `similitudesPar(a, b, 2)` | 6 mediciones, con el árbol de la sección 8.2 |
| 3 | No | `ranking(ss, 0.3, 5)` | `Vector((0,1,0.75), (2,3,0.5))` |

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as detectarDirectoPar(c, 3, 0.3, 5, 2)
    participant H as huellasPar(c, 3)
    participant P as parejas(4)
    participant S as similitudesPar(a, b, 2)
    participant R as ranking

    Main->>H: tarea 1 (en paralelo con parejas)
    Main->>P: tarea 2 (en paralelo con huellasPar)
    H-->>Main: a = Vector de 4 huellas
    P-->>Main: b = 6 parejas
    Main->>S: reparte las 6 parejas con corte 2
    S-->>Main: 6 mediciones
    Main->>R: ranking(ss, 0.3, 5)
    R-->>Main: (0,1,0.75), (2,3,0.5)
```

#### Resultado

```
detectarDirectoPar(corpusB, 3, 0.3, 5, 2) -> Vector((0,1,0.75), (2,3,0.5))
```
### 8.6. Función `detectarConIndicePar`

#### Descripción

Es la solución con índice y paralelismo. A diferencia de la anterior, aquí cada etapa necesita el resultado de la etapa previa, así que las etapas se encadenan en secuencia y el paralelismo está **dentro** de algunas de ellas:

| Etapa | Función | ¿Se reparte? |
|-------|---------|--------------|
| 1 | `huellasPar(c, k)` | Sí, en dos mitades |
| 2 | `indiceInvertidoPar(hs)` | Sí, en dos mitades |
| 3 | `parejasCandidatas(indice)` | **No**, es secuencial |
| 4 | `similitudesPar(hs, ps, corte)` | Sí, dividir y vencer, pero solo sobre las candidatas |
| 5 | `ranking(...)` | **No**, es secuencial |

Las etapas 3 y 5 no se paralelizan. Esto importa para el análisis de rendimiento: cuando el índice descarta casi todas las parejas, la etapa 4 tiene poco trabajo para repartir y las etapas secuenciales pesan más. Ese efecto se mide y se discute en el informe de paralelización.

#### Código

Scala

```scala
def detectarConIndicePar(c: Corpus, k: Int, umbral: Double, p: Int,
                         corte: Int): Vector[Medicion] = {
  val hs = huellasPar(c,k)
  val indice = indiceInvertidoPar(hs)
  val ps = parejasCandidatas(indice)
  ranking(similitudesPar(hs,ps,corte),umbral,p)
}
```

#### Ejecución paso a paso

Se usa el Corpus B con `k = 3`, `umbral = 0.3`, `p = 5` y `corte = 2`.

| Etapa | Función | Resultado |
|-------|---------|-----------|
| 1 | `huellasPar(c, 3)` | 4 huellas de tamaños 7, 7, 6 y 6 |
| 2 | `indiceInvertidoPar(hs)` (`m = 2`, mitades `(H0, H1)` y `(H2, H3)`, la derecha desplazada en 2) | Índice con 16 fragmentos |
| 3 | `parejasCandidatas(indice)` | `Vector((0,1), (2,3))` |
| 4 | `similitudesPar(hs, ps, 2)` | Con 2 parejas y `corte = 2`, entra por el caso base: `Vector((0,1,0.75), (2,3,0.5))` |
| 5 | `ranking(ss, 0.3, 5)` | `Vector((0,1,0.75), (2,3,0.5))` |

En la etapa 2, la mitad derecha `(H2, H3)` se numera localmente como 0 y 1, y el desplazamiento `m = 2` las lleva a 2 y 3, que son sus posiciones reales. De no hacerlo, `(2,3)` jamás aparecería como candidata.

En la etapa 4 no hay reparto porque el tramo ya cabe en el corte. Con corpus más grandes, donde hay muchas candidatas, sí habría árbol de llamados.

#### Pila de llamados

```mermaid
sequenceDiagram
    participant Main as detectarConIndicePar(c, 3, 0.3, 5, 2)
    participant H as huellasPar
    participant I as indiceInvertidoPar
    participant C as parejasCandidatas
    participant S as similitudesPar
    participant R as ranking

    Main->>H: huellasPar(c, 3)
    Note over H: dos mitades en paralelo
    H-->>Main: hs, 4 huellas
    Main->>I: indiceInvertidoPar(hs)
    Note over I: dos mitades en paralelo y fusionar
    I-->>Main: índice de 16 fragmentos
    Main->>C: parejasCandidatas(indice)
    Note over C: secuencial
    C-->>Main: (0,1), (2,3)
    Main->>S: similitudesPar(hs, ps, 2)
    Note over S: 2 parejas, no mayor que el corte, caso base
    S-->>Main: (0,1,0.75), (2,3,0.5)
    Main->>R: ranking(ss, 0.3, 5)
    Note over R: secuencial
    R-->>Main: (0,1,0.75), (2,3,0.5)
```

#### Resultado

```
detectarConIndicePar(corpusB, 3, 0.3, 5, 2) -> Vector((0,1,0.75), (2,3,0.5))
```

----------

## 9. Diagramas del proceso

### 9.1. Flujo general de las funciones

```mermaid
flowchart TD
    T["Texto"] --> N["normalizar"]
    N --> D["Corpus de documentos"]
    D --> F["fragmentos"]
    F --> HU["huella y huellas"]
    HU --> HP["huellasPar"]
    HU --> IDX["indiceInvertido"]
    HP --> IP["indiceInvertidoPar"]
    IDX --> PC["parejasCandidatas"]
    IP --> PC
    PAR["parejas"] --> SIM["similitudes"]
    PC --> SIM
    HU --> SIM
    SIM --> SP["similitudesPar"]
    SIM --> RK["ranking"]
    SP --> RK
    RK --> OUT["Ranking de parejas sospechosas"]
```

### 9.2. Dos soluciones secuenciales y dos paralelas

```mermaid
flowchart LR
    subgraph DIR["detectarDirecto"]
        direction LR
        D1["huellas"] --> D2["parejas: todas"] --> D3["similitudes"] --> D4["ranking"]
    end
    subgraph IND["detectarConIndice"]
        direction LR
        I1["huellas"] --> I2["indiceInvertido"] --> I3["parejasCandidatas"] --> I4["similitudes"] --> I5["ranking"]
    end
```

### 9.3. Árbol de llamados de `similitudesPar`

El diagrama muestra el reparto de la traza de la sección 8.2 (6 parejas y `corte = 2`).

```mermaid
flowchart TD
    A["A: 6 parejas<br/>6 mayor que 2, se parte en 3 y 3"]
    B["B: 3 parejas<br/>se parte en 1 y 2"]
    C["C: 3 parejas<br/>se parte en 1 y 2"]
    D["D: 1 pareja<br/>similitudes"]
    E["E: 2 parejas<br/>similitudes"]
    F["F: 1 pareja<br/>similitudes"]
    G["G: 2 parejas<br/>similitudes"]
    A -->|"parallel"| B
    A -->|"parallel"| C
    B -->|"parallel"| D
    B -->|"parallel"| E
    C -->|"parallel"| F
    C -->|"parallel"| G
```

Los resultados se combinan de abajo hacia arriba con `++`: primero `D ++ E` en B y `F ++ G` en C, y luego `B ++ C` en A.

### 9.4. Partes paralelas y secuenciales de `detectarConIndicePar`

```mermaid
flowchart LR
    H["huellasPar<br/>paralelo"] --> I["indiceInvertidoPar<br/>paralelo"]
    I --> C["parejasCandidatas<br/>secuencial"]
    C --> S["similitudesPar<br/>paralelo"]
    S --> R["ranking<br/>secuencial"]
```

### 9.5. Fusión de índices con desplazamiento

```mermaid
flowchart TD
    HS["hs: H0, H1, H2"] --> L["mitad izquierda: H0"]
    HS --> RT["mitad derecha: H1, H2"]
    L --> IL["índice a: posiciones 0"]
    RT --> IR["índice local: posiciones 0 y 1"]
    IR --> SH["se suma m = 1: posiciones 1 y 2"]
    IL --> FU["fusionar: unión de conjuntos"]
    SH --> FU
    FU --> OUT["índice completo de 9 fragmentos"]
```

----------

## 10. El resultado no depende del reparto

Las versiones paralelas devuelven lo mismo que las secuenciales para cualquier valor de `corte`. Esto se debe a tres propiedades de la forma en que se reparte y se combina.

**El reparto no pierde ni repite elementos.** Un tramo de longitud $n$ se parte en `[0, m)` y `[m, n)`, con $m = \lfloor n / 2 \rfloor$. Los dos tramos no comparten posiciones y entre los dos cubren todo el tramo original. Como esto se cumple en cada nivel de la recursión, cada pareja (o cada documento) termina en exactamente una hoja del árbol.

**La combinación respeta el orden.** En `huellasPar` y en `similitudesPar`, `a ++ b` pone primero la mitad izquierda y luego la derecha, de modo que el orden de las huellas y de las mediciones es el original. Además, `ranking` ordena con la clave `(-s, i, j)`, que depende solo de los datos, y por eso el ranking final es el mismo sin importar cómo se haya repartido el trabajo.

**La fusión de índices es una unión de conjuntos, y las posiciones se corrigen.** La unión es conmutativa y asociativa, así que no importa cómo quede agrupado el árbol: `fusionar` da el mismo conjunto por fragmento. Esto vale siempre que la mitad derecha se desplace en $m$, ya que así cada documento queda con su posición real en el corpus completo.

**Nota sobre `detectarDirecto` y `detectarConIndice`.** Una pareja que no es candidata no comparte ningún fragmento, así que su similitud es 0. Con $\tau > 0$ esas parejas no entran al ranking de ninguna de las dos soluciones, y por eso los rankings coinciden. Con $\tau = 0$ la directa incluiría también las parejas con similitud 0 y la del índice no, por lo que la igualdad se enuncia para $\tau > 0$.

----------

## 11. Uso de programación funcional

En la implementación no hay variables mutables, ciclos `while` ni `return`. Las operaciones principales son:

- `map`: transforma cada elemento (`normalizar`, `huellas`, `similitudes`, el desplazamiento de `indiceInvertidoPar`).
- `filter`: descarta elementos (`normalizar`, `ranking`).
- `foldLeft`: acumula un mapa nuevo en cada paso (`fusionar`).
- `groupBy`: agrupa las parejas del índice por fragmento (`indiceInvertido`).
- `sortBy`: ordena con una clave compuesta (`ranking`).
- `for` con `yield`: se traduce a `map`, `flatMap` y `withFilter` (`parejas`, `indiceInvertido`, `parejasCandidatas`).
- `slice`: extrae un tramo sin modificar el original (`huellasPar`, `similitudesPar`, `indiceInvertidoPar`).
- `++`: concatena los resultados parciales en orden.
- `parallel`: ejecuta dos cálculos a la vez en el reparto.
- Reconocimiento de patrones: `case (i, j)` y `case (fragmento, documentos)` desarman parejas sin acceder a `_1` y `_2`.
- Recursión de cola con acumulador: `aux` dentro de `fragmentos`, verificada con `@tailrec`.
- Recursión binaria: `similitudesPar`, que combina las dos ramas con `++`.
- Función interna: `aux` se define dentro de `fragmentos` y no por fuera, como pide el enunciado.

Todas las funciones trabajan sobre datos inmutables: cada paso produce un vector, un conjunto o un mapa nuevo sin modificar el original. Esto es lo que permite que varias tareas paralelas lean los mismos datos (`hs`, por ejemplo) sin interferir entre sí.

----------

## 12. Conclusiones

El proyecto permitió construir un detector de similitud completo en estilo funcional: desde normalizar el texto y obtener los fragmentos, hasta el índice invertido y el ranking, con una versión secuencial y otra paralela de cada solución.

La recursión aparece en dos formas distintas. En `fragmentos` es de cola con acumulador: el resultado parcial viaja en un argumento, no queda nada pendiente, y la pila no crece. En `similitudesPar` es binaria: cada llamado genera dos y la concatenación queda pendiente, por lo que la pila crece solo con el logaritmo del tamaño. Las demás funciones se expresan con funciones de alto orden, que encapsulan el recorrido sin variables que cambien.

El reparto sigue siempre el mismo esquema: partir en dos mitades, resolverlas con `parallel` y combinar. Lo que cambia es la forma de combinar. En las huellas y las similitudes basta con concatenar en orden. En el índice hay que fusionar con una unión de conjuntos, y además corregir el desplazamiento de las posiciones de la mitad derecha, que es el error que nada en los tipos advierte.

El índice invertido reduce el número de parejas que se comparan, como se vio en el Corpus B (2 de 6), y la versión con índice paralelizada deja algunas etapas en secuencial (`parejasCandidatas` y `ranking`). Cuánto pesa esto en el tiempo total se mide y se explica en el informe de paralelización, con las tablas de tiempos y la ley de Amdahl.

