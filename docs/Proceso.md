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



