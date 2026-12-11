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
