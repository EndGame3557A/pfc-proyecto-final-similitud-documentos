# Informe de paralelización

**Máquina de medición:** Intel Core i5-11400H (6 núcleos físicos, 12 hilos; `Runtime.availableProcessors` reporta 12), 16 GB de RAM.

**Parámetros de las mediciones:** vocabulario $v = 40$, fragmentos de $k = 4$ palabras, umbral $\tau = 0{,}05$, $p = 20$ y `corte = 128` salvo en la curva del corte. Las secciones 2.1 a 2.4 usan documentos de $t = 500$ palabras; la sección 2.5 repite las mediciones con $t = 300$ y $t = 1000$. Los corpus se generan con `corpusAlAzar`, y para cada $n$ se usa el mismo corpus en todas las tablas de una misma corrida.

**Cómo reproducir las mediciones:** se corre `App` con `./gradlew run`; el programa imprime los ejemplos del enunciado y después todas las tablas de este informe. El valor de $t$ se cambia con `palabrasPorDocumento` en `App.scala`. Los tiempos son medias de `measure` de `scalameter` con su configuración por defecto y cambian de una corrida a otra (ver la sección 3.7).
 
---

## 1. Estrategia de paralelización

Se usaron únicamente `parallel` del paquete `common`. Hay dos clases de paralelismo.

**Paralelismo de datos.** Cada documento se resume sin mirar a los demás, y cada pareja se compara sin mirar a las otras. Por eso el trabajo se puede repartir sin que las partes se comuniquen.

| Función | Qué se reparte | Cómo |
|---|---|---|
| `huellasPar` | Los documentos | Se parte el corpus en dos mitades, cada una se resume con `huellas` en paralelo y se concatenan en orden. |
| `similitudesPar` | Las parejas | Divide y vencerás: si `ps.size <= corte` se resuelve con `similitudes`; si no, se parte en dos mitades que se calculan en paralelo y se concatenan. |
| `indiceInvertidoPar` | Los documentos | Se construye el índice de cada mitad en paralelo y se fusionan con `fusionar`. |

**Paralelismo de tareas.** En `detectarDirectoPar`, `huellasPar` y `parejas(n)` son tareas independientes y se ejecutan con un `parallel`. Después se miden las parejas con `similitudesPar` y se aplica el `ranking`. En `detectarConIndicePar` se calculan las huellas en paralelo, se construye el índice en paralelo, se generan las parejas candidatas y se miden con `similitudesPar`.

Dos detalles de corrección que se cuidaron:

- **Posiciones en `indiceInvertidoPar`.** El índice de la mitad derecha se construye sobre un vector que empieza en 0. Antes de fusionar se le suma $m = \lfloor |hs|/2 \rfloor$ a cada documento, así que los números del índice final son posiciones del corpus completo.
- **`fusionar` no sobrescribe.** Si un fragmento está en los dos índices, el resultado es la unión de los dos conjuntos de documentos.

Como `similitudesPar` y `huellasPar` concatenan las mitades en orden, cada versión paralela devuelve exactamente lo mismo que su versión secuencial.

**Qué no se paraleliza.** `parejasCandidatas` y `ranking` se ejecutan de forma secuencial en ambas soluciones. Además, `huellasPar` e `indiceInvertidoPar` solo parten el trabajo **en dos**, así que cada una usa como máximo 2 hilos aunque haya 12. Esto pesa mucho en el análisis de las secciones 3.5 y 3.6.
 
---

## 2. Resultados

El speedup es $S = T_{seq}/T_{par}$. La aceleración es $(T_{seq}-T_{par})/T_{seq}\cdot 100$. Los tiempos son medias de `scalameter`.

### 2.1. Secuencial contra paralela ($t = 500$)

**Huellas**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 23,5 | 29,0 | -23,4 | 0,81 |
| 100 | 18,7 | 22,0 | -17,7 | 0,85 |
| 200 | 37,8 | 18,5 | 51,1 | 2,04 |
| 400 | 39,2 | 25,1 | 36,1 | 1,56 |

**Similitudes**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 75,2 | 6,8 | 90,9 | 11,06 |
| 100 | 164,1 | 22,5 | 86,3 | 7,29 |
| 200 | 500,9 | 94,0 | 81,2 | 5,33 |
| 400 | 2307,7 | 465,9 | 79,8 | 4,95 |

**Índice invertido**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 156,1 | 120,1 | 23,1 | 1,30 |
| 100 | 201,2 | 160,9 | 20,0 | 1,25 |
| 200 | 355,3 | 205,4 | 42,2 | 1,73 |
| 400 | 439,6 | 395,9 | 9,9 | 1,11 |

**Solución directa**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 49,1 | 13,9 | 71,8 | 3,53 |
| 100 | 151,5 | 31,2 | 79,4 | 4,86 |
| 200 | 706,7 | 140,6 | 80,1 | 5,03 |
| 400 | 2304,5 | 405,5 | 82,4 | 5,68 |

**Solución con índice**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 156,9 | 117,6 | 25,1 | 1,33 |
| 100 | 262,0 | 214,7 | 18,1 | 1,22 |
| 200 | 415,4 | 393,6 | 5,2 | 1,06 |
| 400 | 1054,5 | 705,7 | 33,1 | 1,49 |

### 2.2. Los dos algoritmos, ambos secuenciales ($t = 500$)

| n | Parejas totales | Candidatas | Sobreviven (%) | Directo (ms) | Con índice (ms) | Directo / índice |
|---|---|---|---|---|---|---|
| 50 | 1225 | 123 | 10,0 | 52,2 | 88,8 | 0,59 |
| 100 | 4950 | 445 | 9,0 | 256,6 | 215,3 | 1,19 |
| 200 | 19900 | 1897 | 9,5 | 607,8 | 322,5 | 1,88 |
| 400 | 79800 | 7196 | 9,0 | 2559,8 | 753,0 | 3,40 |

### 2.3. Curva del corte ($t = 500$)

`similitudesPar` con $n = 200$ (19 900 parejas). El tiempo secuencial en esa corrida fue 522,3 ms.

| Corte | Tareas finales (aprox.) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 16 | 2048 | 97,3 | 81,4 | 5,37 |
| 64 | 512 | 98,5 | 81,1 | 5,30 |
| 256 | 128 | 110,5 | 78,8 | 4,73 |
| 1024 | 32 | 105,3 | 79,8 | 4,96 |
| 4096 | 8 | 117,4 | 77,5 | 4,45 |

### 2.4. Tiempo por etapa de `detectarConIndice` ($n = 400$, $t = 500$)

| Etapa | Tiempo (ms) | % del total | ¿Se reparte? |
|---|---|---|---|
| `huellas` | 32,2 | 3,8 | en 2 mitades |
| `indiceInvertido` | 510,1 | 60,0 | en 2 mitades, y la fusión es secuencial |
| `parejasCandidatas` | 44,4 | 5,2 | no |
| `similitudes` | 263,0 | 30,9 | sí, con `corte` |
| `ranking` | 0,4 | 0,05 | no |
| **Total** | **850,1** | 100 | |

### 2.5. Otros tamaños de documento: $t = 300$ y $t = 1000$

Mismas funciones y mismos parámetros ($v = 40$, $k = 4$, `corte = 128`), cambiando solo el número de palabras por documento. Con $t = 300$ sobreviven alrededor del 3 % de las parejas, un poco por debajo del rango del 5 % al 80 % que sugiere el enunciado, pero suficiente para comparar. Con $t = 1000$ sobrevive alrededor del 31 %.

#### $t = 300$

**Huellas**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 18,5 | 18,2 | 1,8 | 1,02 |
| 100 | 16,8 | 12,2 | 27,2 | 1,38 |
| 200 | 21,1 | 19,8 | 6,0 | 1,07 |
| 400 | 39,8 | 17,2 | 56,9 | 2,31 |

**Similitudes**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 38,5 | 42,2 | -9,6 | 0,91 |
| 100 | 77,6 | 13,6 | 82,4 | 5,71 |
| 200 | 303,9 | 50,2 | 83,5 | 6,05 |
| 400 | 1120,0 | 255,9 | 77,2 | 4,38 |

**Índice invertido**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 91,5 | 83,6 | 8,6 | 1,09 |
| 100 | 105,3 | 134,1 | -27,4 | 0,79 |
| 200 | 232,9 | 125,0 | 46,3 | 1,86 |
| 400 | 378,0 | 210,8 | 44,2 | 1,79 |

**Solución directa**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 24,9 | 6,5 | 74,0 | 3,83 |
| 100 | 74,5 | 15,7 | 78,9 | 4,75 |
| 200 | 306,7 | 67,7 | 77,9 | 4,53 |
| 400 | 1210,2 | 231,7 | 80,9 | 5,22 |

**Solución con índice**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 71,8 | 44,9 | 37,5 | 1,60 |
| 100 | 104,3 | 72,5 | 30,5 | 1,44 |
| 200 | 191,4 | 128,5 | 32,8 | 1,49 |
| 400 | 420,2 | 289,5 | 31,1 | 1,45 |

**Directo contra con índice (secuenciales)**

| n | Parejas totales | Candidatas | Sobreviven (%) | Directo (ms) | Con índice (ms) | Directo / índice |
|---|---|---|---|---|---|---|
| 50 | 1225 | 40 | 3,3 | 20,8 | 34,5 | 0,60 |
| 100 | 4950 | 164 | 3,3 | 89,4 | 87,6 | 1,02 |
| 200 | 19900 | 645 | 3,2 | 298,8 | 174,0 | 1,72 |
| 400 | 79800 | 2625 | 3,3 | 1361,9 | 364,6 | 3,74 |

**Curva del corte** ($n = 200$, secuencial = 272,0 ms)

| Corte | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|
| 16 | 62,1 | 77,2 | 4,38 |
| 64 | 57,4 | 78,9 | 4,74 |
| 256 | 63,0 | 76,8 | 4,32 |
| 1024 | 62,5 | 77,0 | 4,35 |
| 4096 | 70,0 | 74,2 | 3,89 |

**Etapas de `detectarConIndice`** ($n = 400$)

| Etapa | Tiempo (ms) | % del total |
|---|---|---|
| `huellas` | 21,7 | 5,7 |
| `indiceInvertido` | 267,9 | 70,8 |
| `parejasCandidatas` | 28,5 | 7,5 |
| `similitudes` | 60,0 | 15,9 |
| `ranking` | 0,2 | 0,05 |
| **Total** | **378,3** | 100 |

#### $t = 1000$

**Huellas**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 44,6 | 28,2 | 36,9 | 1,58 |
| 100 | 41,6 | 32,7 | 21,5 | 1,27 |
| 200 | 93,2 | 44,8 | 51,9 | 2,08 |
| 400 | 115,9 | 59,3 | 48,9 | 1,95 |

**Similitudes**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 121,8 | 14,9 | 87,8 | 8,17 |
| 100 | 401,3 | 69,6 | 82,6 | 5,77 |
| 200 | 1280,6 | 202,7 | 84,2 | 6,32 |
| 400 | 5786,8 | 978,1 | 83,1 | 5,92 |

**Índice invertido**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 229,4 | 145,0 | 36,8 | 1,58 |
| 100 | 212,9 | 135,9 | 36,2 | 1,57 |
| 200 | 566,4 | 406,1 | 28,3 | 1,39 |
| 400 | 913,9 | 839,6 | 8,1 | 1,09 |

**Solución directa**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 94,3 | 19,1 | 79,8 | 4,94 |
| 100 | 359,0 | 67,9 | 81,1 | 5,29 |
| 200 | 1550,5 | 246,7 | 84,1 | 6,28 |
| 400 | 5380,6 | 986,2 | 81,7 | 5,46 |

**Solución con índice**

| n | Secuencial (ms) | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|---|
| 50 | 206,0 | 144,6 | 29,8 | 1,42 |
| 100 | 435,8 | 240,5 | 44,8 | 1,81 |
| 200 | 1077,9 | 642,0 | 40,4 | 1,68 |
| 400 | 2530,2 | 1215,1 | 52,0 | 2,08 |

**Directo contra con índice (secuenciales)**

| n | Parejas totales | Candidatas | Sobreviven (%) | Directo (ms) | Con índice (ms) | Directo / índice |
|---|---|---|---|---|---|---|
| 50 | 1225 | 406 | 33,1 | 93,0 | 202,8 | 0,46 |
| 100 | 4950 | 1558 | 31,5 | 382,8 | 410,3 | 0,93 |
| 200 | 19900 | 6171 | 31,0 | 1541,7 | 969,5 | 1,59 |
| 400 | 79800 | 24794 | 31,1 | 6512,4 | 3864,9 | 1,68 |

**Curva del corte** ($n = 200$, secuencial = 1725,7 ms)

| Corte | Paralela (ms) | Aceleración (%) | Speedup |
|---|---|---|---|
| 16 | 270,3 | 84,3 | 6,38 |
| 64 | 263,7 | 84,7 | 6,54 |
| 256 | 246,5 | 85,7 | 7,00 |
| 1024 | 247,7 | 85,6 | 6,97 |
| 4096 | 295,6 | 82,9 | 5,84 |

**Etapas de `detectarConIndice`** ($n = 400$)

| Etapa | Tiempo (ms) | % del total |
|---|---|---|
| `huellas` | 80,0 | 3,3 |
| `indiceInvertido` | 817,1 | 33,7 |
| `parejasCandidatas` | 120,2 | 5,0 |
| `similitudes` | 1409,6 | 58,1 |
| `ranking` | 1,0 | 0,04 |
| **Total** | **2427,9** | 100 |
 
---

## 3. Análisis

### 3.1. ¿Dónde ayuda el paralelismo y dónde no?

- **Comparar parejas es donde más ayuda.** `similitudesPar` acelera entre 80 % y 91 % en todos los tamaños con $t = 500$, y la solución directa entre 72 % y 82 %. Con $n = 400$ la solución directa pasa de 2304,5 ms a 405,5 ms, un speedup de 5,7. Es lo esperable: el trabajo crece como $n^2$, cada comparación es independiente de las demás y cuesta unos 26 µs ($522{,}3\text{ ms}/19\,900$), mucho más que el costo de crear una tarea.
- **Con poco trabajo, la sobrecarga pesa más.** En `huellas` con $n = 50$ y $n = 100$ la versión paralela es más lenta (-23 % y -18 %): el cálculo completo toma menos de 30 ms y repartirlo en dos tareas no compensa. Desde $n = 200$ sí gana (51 % y 36 %), aunque con ganancias pequeñas en valor absoluto, de 14 a 19 ms.
- **Índice invertido: ganancia modesta e irregular** (10 % a 42 %). Se explica en la sección 3.5.
- **Solución con índice: casi no se gana** con $t = 500$ (5 % a 33 %).
- **Los valores de speedup en `similitudes` con $n = 50$ y $n = 100$ (11,1 y 7,3)** son más altos que con $n = 400$. Probablemente la medición secuencial con pocos datos está inflada por el calentamiento de la JVM, y no hay que leerlos como una mejor eficiencia con corpus pequeños.
- **Cómo cambia esto con $t$:** se discute en la sección 3.8.

### 3.2. El valor de `corte`

Sobre $n = 200$ y $t = 500$, el mejor valor medido fue `corte = 16` (97,3 ms), pero la diferencia con `corte = 64` (98,5 ms) es de 1 %, menor que el ruido entre corridas. Con cortes de 16 a 1024 los tiempos están entre 97 y 110 ms, así que el valor casi no importa.

Con $t = 300$ y $t = 1000$ el patrón se repite (sección 2.5): los mejores valores quedan entre 64 y 1024 (57,4 ms con 64 para $t = 300$; 246,5 ms con 256 para $t = 1000$) y `corte = 4096` es el peor en los tres casos. Por eso se recomienda un `corte` entre 64 y 1024. Las tablas de secuencial contra paralela se midieron con `corte = 128`, que no está en la curva pero cae dentro de ese rango plano, así que no cambia las conclusiones.

Se pueden explicar dos comportamientos:

- **Un corte pequeño casi no castiga.** Con `corte = 16` se crean unas 2000 tareas, pero cada una hace 16 comparaciones de unos 26 µs, es decir unos 0,4 ms de trabajo útil. Eso es mucho más que lo que cuesta crear la tarea, así que la sobrecarga apenas se nota. Con $t = 1000$ (unos 87 µs por comparación) `corte = 16` quedó algo peor que 256 (270,3 ms contra 246,5 ms), aunque esa diferencia es de tamaño parecido al ruido. No se probaron cortes menores a 16, que es donde esa sobrecarga debería empezar a verse con claridad.
- **Un corte grande sí castiga.** Con `corte = 4096` quedan unas 8 tareas para 12 hilos, así que el reparto es poco parejo y parte de la máquina queda sin trabajo. Es el peor tiempo de la curva con los tres valores de $t$.

### 3.3. Efecto de $v$ y $k$ en las parejas candidatas

Para dos documentos al azar, el número esperado de fragmentos que comparten es aproximadamente $\lambda = t^2/v^k$, y la probabilidad de compartir al menos uno es $1 - e^{-\lambda}$.

Con $t = 500$, $\lambda = 500^2 / 40^4 = 0{,}098$, que da una probabilidad de 9,3 %. Lo medido fue entre 9,0 % y 10,0 % de parejas candidatas en los cuatro tamaños de corpus, así que el modelo coincide con las mediciones. Con $t = 300$ y $t = 1000$ pasa lo mismo:

| $t$ | $\lambda$ | Sobreviven (modelo) | Sobreviven (medido) |
|---|---|---|---|
| 300 | 0,035 | 3,5 % | 3,2 % – 3,3 % |
| 500 | 0,098 | 9,3 % | 9,0 % – 10,0 % |
| 1000 | 0,39 | 32 % | 31,0 % – 33,1 % |

Con ese mismo modelo (estimaciones teóricas, no medidas) se ve por qué la elección de $v$ y $k$ decide el experimento, con $t = 500$:

| $v$ | $k$ | $\lambda$ | Parejas que sobreviven (estimado) |
|---|---|---|---|
| 20 | 3 | 31 | casi todas |
| 40 | 3 | 3,9 | cerca del 98 % |
| 40 | 4 | 0,098 | cerca del 9 % (medido: 9–10 %) |
| 400 | 4 | $10^{-5}$ | prácticamente ninguna |

Subir $k$ o $v$ reduce las candidatas de forma exponencial, y bajarlos hace que el índice no descarte nada.

### 3.4. ¿Qué rinde más, el índice o el paralelismo?

Depende del tamaño. Con $t = 500$:

- Con $n = 50$ el índice es **peor** que el directo (88,8 ms contra 52,2 ms): construirlo cuesta más que las 1225 comparaciones que ahorra.
- Su ganancia crece con $n$: 1,19 veces con $n = 100$, 1,88 con $n = 200$ y 3,40 con $n = 400$. Eso pasa porque lo que descarta crece como $n^2$, mientras que construirlo crece mucho más despacio.
- El paralelismo sobre la solución directa da 3,5; 4,9; 5,0 y 5,7 veces, y su techo lo pone el número de núcleos de la máquina.

En el rango medido ($n \le 400$) el paralelismo rinde más: con $n = 400$ gana 5,7 veces contra 3,4 del índice. Esto también se cumple con $t = 300$ (5,2 contra 3,7) y con $t = 1000$ (5,5 contra 1,7). Como la ganancia del índice sigue creciendo con $n$ y la del paralelismo está limitada por los núcleos, es esperable que con corpus mayores el índice termine rindiendo más, pero eso no se midió.

### 3.5. ¿Se acumulan las dos ganancias? No

Si se acumularan, la solución con índice paralela debería ser mucho más rápida que la solución con índice secuencial. Con $n = 400$ y $t = 500$:

| Versión | Tiempo (ms) |
|---|---|
| Directo secuencial | 2304,5 – 2559,8 |
| Con índice secuencial | 753,0 – 1054,5 |
| Directo paralelo | 405,5 |
| Con índice paralelo | 705,7 |

El índice paralelo mejora al índice secuencial solo entre 1,07 y 1,49 veces (el rango sale de dos mediciones distintas de la misma función en tablas diferentes), y además es **más lento** que el directo paralelo (705,7 contra 405,5 ms). El trabajo de comparar parejas sí se redujo, pero lo que queda no se reparte bien. Lo mismo ocurre con $t = 300$ (directo paralelo 231,7 ms contra 289,5 ms del índice paralelo) y con $t = 1000$ (986,2 ms contra 1215,1 ms).

La tabla por etapas muestra por qué. Con $t = 500$, una vez que el índice descartó el 91 % de las parejas, `similitudes` pasa a ser solo el 31 % del tiempo (263 ms). Lo que domina ahora es **`indiceInvertido`, con el 60 %** (510 ms). Esa etapa se reparte mal por tres razones:

1. `indiceInvertidoPar` parte el corpus solo en dos mitades, así que a lo sumo usa 2 de los 12 hilos.
2. `fusionar` recorre uno de los índices completos y es secuencial.
3. Construir el índice crea muchas estructuras nuevas (tuplas, vectores como llaves, conjuntos), lo que seguramente satura la memoria antes que los núcleos. Esto último es una hipótesis razonable, no algo que se haya medido.

Por eso `parejasCandidatas` (44 ms, 5 %) y `ranking` (0,4 ms) no son el cuello de botella principal, aunque tampoco se reparten.

### 3.6. Ley de Amdahl

La ley de Amdahl dice que la aceleración máxima con $N$ procesadores es

$$S(N) = \frac{1}{(1-P) + P/N}$$

donde $P$ es la fracción del tiempo que se puede paralelizar.

**Cálculo simple ($t = 500$).** Si solo se consideran secuenciales `parejasCandidatas` y `ranking`, la fracción secuencial es

$$f = \frac{44{,}4 + 0{,}4}{850{,}1} = 0{,}053,$$

y con $N = 12$ el techo sería

$$S = \frac{1}{0{,}053 + 0{,}947/12} = 7{,}6.$$

Este número es demasiado optimista, porque supone que `huellas` e `indiceInvertido` se reparten entre los 12 hilos, y en realidad solo usan 2.

**Cálculo ajustado ($t = 500$).** Aplicando Amdahl etapa por etapa, con el paralelismo máximo que cada etapa tiene realmente ($S = T_1 / \sum_i T_i/\min(N, p_i)$, donde $p_i$ es el máximo de hilos que puede usar la etapa $i$):

| Etapa | $T_i$ (ms) | Hilos que puede usar | $T_i / \min(12, p_i)$ |
|---|---|---|---|
| `huellas` | 32,2 | 2 | 16,1 |
| `indiceInvertido` | 510,1 | 2 | 255,1 |
| `parejasCandidatas` | 44,4 | 1 | 44,4 |
| `similitudes` | 263,0 | 12 | 21,9 |
| `ranking` | 0,4 | 1 | 0,4 |
| **Total** | 850,1 | | **337,9** |

$$S(12) = \frac{850{,}1}{337{,}9} = 2{,}5 \qquad S(\infty) = \frac{850{,}1}{315{,}9} = 2{,}7$$

Es decir, con esta estrategia de paralelización la solución con índice no puede pasar de unas 2,5 veces con 12 hilos, y ni siquiera con infinitos pasaría de unas 2,7. Si en lugar de 12 hilos se cuentan los 6 núcleos físicos, el techo baja a unas 2,4 veces. Esta cifra además es optimista, porque supone que partir en dos mitades da un 2x perfecto y que `fusionar` no cuesta nada.

**Contraste con lo medido.** Con $n = 400$ y $t = 500$ la aceleración medida fue entre 1,1 y 1,5 veces según qué medición secuencial se tome como base. Está por debajo del techo ajustado, lo cual es coherente con los costos de la fusión, de crear las tareas y de la memoria. En la sección 3.8 se repite el cálculo para $t = 300$ y $t = 1000$.

**Para la solución directa**, `similitudes` secuencial (2307,7 ms) es casi igual al tiempo total del directo (2304,5 ms), medidos en corridas distintas. Eso quiere decir que $P \approx 1$ y que prácticamente todo el trabajo se puede repartir. Lo medido fue un speedup de 5,7. Contra 12 hilos eso es una eficiencia de 47 %, pero esa comparación engaña: el i5-11400H tiene 6 núcleos físicos y los otros 6 hilos son lógicos (hyper-threading), que no duplican el rendimiento. Contra los 6 núcleos físicos el speedup de 5,7 es cerca del 95 %. Que en otras mediciones se superen los 6 (por ejemplo 7,0 en la curva del corte con $t = 1000$) muestra que los hilos lógicos sí aportan algo, así que el máximo real de esta máquina queda entre 6 y 12. La pérdida restante se puede atribuir a la creación de tareas, a que las últimas tareas no terminan al mismo tiempo y a la recolección de basura (cada `jaccard` construye un conjunto nuevo); esto último no se midió.

### 3.7. Calidad de las mediciones

Las mediciones tienen ruido. La solución con índice secuencial con $n = 400$ y $t = 500$ se midió dos veces: 753,0 ms en una tabla y 1054,5 ms en otra, una diferencia de casi 40 %; con $t = 1000$ las dos mediciones fueron 2530,2 ms y 3864,9 ms. Por eso las conclusiones se apoyan en diferencias grandes (por ejemplo, que el directo paralelo le gana al índice paralelo, o que `similitudes` acelera cerca de 5 veces) y no en diferencias de pocos puntos entre valores de `corte` o entre tamaños consecutivos.

### 3.8. Efecto del tamaño de documento $t$

Se midió con $t = 300$, $500$ y $1000$ palabras por documento.

**El costo por comparación crece con $t$.** Medido sobre todas las parejas con $n = 200$ y de forma secuencial, una comparación de huellas cuesta unos 14 µs con $t = 300$, 26 µs con $t = 500$ y 87 µs con $t = 1000$. Cada huella tiene del orden de $t$ fragmentos, y `jaccard` recorre una de ellas. Para $n = 400$ la fase `similitudes` secuencial pasa de 1120,0 ms a 2307,7 ms y a 5786,8 ms.

**La fracción de parejas que sobreviven al índice crece mucho con $t$** (3 %, 9 % y 31 %), y el modelo $\lambda = t^2/v^k$ de la sección 3.3 la predice bien. Con documentos más largos hay más fragmentos que pueden coincidir, así que el índice descarta menos:

| $t$ | Sobreviven (%) | Directo / índice con $n = 400$ | Paralelo sobre el directo con $n = 400$ | Paralelo sobre el índice con $n = 400$ |
|---|---|---|---|---|
| 300 | 3,3 | 3,74 | 5,22 | 1,45 |
| 500 | 9,0 | 3,40 | 5,68 | 1,49 |
| 1000 | 31,1 | 1,68 | 5,46 | 2,08 |

Se ve que:

- **La ganancia del índice baja al crecer $t$** (de 3,7 a 1,7 veces con $n = 400$), porque cada vez descarta menos parejas.
- **El paralelismo sobre la solución directa es estable** (entre 5,2 y 5,7 veces), porque casi todo el tiempo es `similitudes`, que se reparte bien con cualquier $t$.
- **La ganancia del paralelismo sobre la solución con índice sí mejora con $t$** (de 1,45 a 2,08 veces). Con $t$ más grande, `similitudes` pesa más dentro del total: 16 % del tiempo con $t = 300$, 31 % con $t = 500$ y 58 % con $t = 1000$. Y es justamente la etapa que mejor se reparte.

**Tamaños donde la sobrecarga pesa más que el trabajo.** Las versiones paralelas fueron más lentas solo en pocos casos: `huellas` con $t = 500$ y $n = 50$ y $n = 100$ (el trabajo completo toma 19 a 24 ms) y `similitudes` con $t = 300$ y $n = 50$ (38,5 ms). El caso de `indiceInvertido` con $t = 300$ y $n = 100$ (-27 %) probablemente es ruido, porque con $n = 50$ y $n = 200$ la misma función sí mejora. Con $t = 1000$ no hubo ningún caso en que paralelizar perdiera. La regla práctica que sale de las tablas es que repartir pierde cuando la versión secuencial entera toma menos de unos 40 ms, y gana con claridad cuando toma varios cientos.

**El índice paralelo con $n = 400$ casi no mejora.** Con $t = 500$ y $t = 1000$, `indiceInvertidoPar` solo gana 10 % y 8 % con $n = 400$, mientras que con $t = 300$ ganó 44 %. Una explicación probable es que con documentos más largos el índice final tiene más fragmentos distintos (del orden de $n \cdot t$), y la fusión secuencial tiene que recorrer uno de los dos índices completos. Esto es una hipótesis y no se midió por separado.

**Ley de Amdahl para los tres valores de $t$.** Aplicando el mismo cálculo de la sección 3.6 (etapa por etapa, con 12 hilos) a las tablas de etapas de la sección 2.5:

| $t$ | $f$ (simple) | Techo simple, $N = 12$ | Techo ajustado, $N = 12$ | Techo ajustado, $N = \infty$ | Medido con $n = 400$ |
|---|---|---|---|---|---|
| 300 | 0,076 | 6,5 | 2,1 | 2,2 | 1,45 |
| 500 | 0,053 | 7,6 | 2,5 | 2,7 | 1,1 – 1,5 |
| 1000 | 0,050 | 7,8 | 3,5 | 4,3 | 2,08 |

El techo ajustado sube con $t$ porque la etapa que se reparte con 12 hilos (`similitudes`) pesa cada vez más, mientras que `indiceInvertido` y `huellas`, que solo usan 2 hilos, pesan menos. Lo medido sigue el mismo orden y queda siempre por debajo del techo ajustado. El techo simple, en cambio, queda lejos de lo medido en los tres casos, lo que confirma que ignorar que dos de las etapas solo usan 2 hilos lleva a esperar mucho más de lo que se consigue.

**Curva del corte.** Con los tres valores de $t$ los mejores cortes quedan entre 64 y 1024 y el peor es 4096 (sección 3.2).
 
---

## 4. Resumen

- Paralelizar la comparación de parejas es lo que más rinde: la solución directa pasa a ser entre 5,2 y 5,7 veces más rápida con $n = 400$ para los tres valores de $t$, cerca del máximo que permite la máquina (6 núcleos físicos, 12 hilos).
- El índice invertido descarta entre el 69 % y el 97 % de las parejas según $t$, y su ventaja crece con $n$ pero baja al crecer $t$ (de 3,7 a 1,7 veces con $n = 400$). Con $n = 50$ cuesta más de lo que ahorra.
- La fracción de parejas que sobreviven al índice sigue el modelo $1 - e^{-t^2/v^k}$ (3 %, 9 % y 31 % para $t = 300$, $500$ y $1000$).
- Las dos mejoras **no se suman**: con $n = 400$ la solución directa paralela es más rápida que la del índice paralela para los tres valores de $t$ (por ejemplo, 405,5 ms contra 705,7 ms con $t = 500$).
- Tras el índice, lo que domina es la construcción del propio índice (60 % del tiempo con $t = 500$, 71 % con $t = 300$), que solo se reparte en dos mitades y termina en una fusión secuencial. Con $t = 1000$ pasa a dominar `similitudes` (58 %), y por eso la solución con índice paralela mejora más (2,1 veces).
- Con la ley de Amdahl aplicada etapa por etapa, el techo de la solución con índice con 12 hilos es de 2,1 a 3,5 veces según $t$, y no las 6,5 a 7,8 que daría el cálculo simple.
- Un `corte` entre 64 y 1024 da tiempos prácticamente iguales; un corte demasiado grande (4096) deja parte de la máquina sin trabajo.
 