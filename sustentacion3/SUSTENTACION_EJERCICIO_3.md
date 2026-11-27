# Documentación y Sustentación - Ejercicio 3: Paralelismo en Ciclos (Loop Parallelism)

Este documento sirve como guía completa de estudio y sustentación para el **Ejercicio 3: Paralelismo en Ciclos** del curso de **Computación Paralela y Distribuida** (Universidad Nacional de Colombia).

---

## 1. Contexto y Objetivos del Ejercicio

El objetivo de este taller es paralelizar y optimizar el cálculo de la **multiplicación de dos matrices bidimensionales cuadradas** ($C = A \times B$ de tamaño $N \times N$) utilizando la librería **PCDP** (*Parallel Concurrent Distributed Programming*) de Rice University.

### Reglas obligatorias de la guía:
* Las modificaciones deben realizarse exclusivamente en [MatrixMultiply.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion3/ejercicio_3/ejercicio_3/src/main/java/co/edu/unal/paralela/MatrixMultiply.java).
* No modificar las firmas (*signatures*) de los métodos públicos o protegidos.
* La solución paralela debe lograr una mejora en la rapidez (*speedup*) casi lineal respecto al número de núcleos del procesador ($Speedup \ge 0.6 \times N_{cores}$).

---

## 2. El Problema de la Multiplicación Ingenua y el Rendimiento

### Versión Secuencial Original (`seqMatrixMultiply`):
```java
for (int i = 0; i < N; i++) {
    for (int j = 0; j < N; j++) {
        C[i][j] = 0.0;
        for (int k = 0; k < N; k++) {
            C[i][j] += A[i][k] * B[k][j];
        }
    }
}
```

### El Cuello de Botella de la Memoria Caché:
En Java, las matrices bidimensionales `double[][]` son arreglos de arreglos almacenados en memoria por filas contiguas (**Row-Major Order**):
1. **Acceso a `A[i][k]`**: En el ciclo interno sobre `k`, se lee `A[i][0], A[i][1], ...`. Esto aprovecha la **localidad espacial**, cargando una línea de caché entera (64 bytes = 8 doubles) de una vez.
2. **Acceso a `B[k][j]`**: Con `j` fijo y `k` variando, se accede a `B[0][j], B[1][j], B[2][j], ...`. ¡Cada acceso salta $N$ elementos en memoria! Para matrices grandes ($N = 512$ o $768$), esto provoca un **Cache Miss** en casi cada lectura, saturando el ancho de banda del bus de memoria y degradando el speedup paralelo.

---

## 3. Implementación Optimizada y Solución Paralela

### Código en `MatrixMultiply.java`:
```java
package co.edu.unal.paralela;

import static edu.rice.pcdp.PCDP.forseq2d;
import static edu.rice.pcdp.PCDP.forallChunked;

public final class MatrixMultiply {
    // ...

    public static void parMatrixMultiply(final double[][] A, final double[][] B,
            final double[][] C, final int N) {
        forallChunked(0, N - 1, (i) -> {
            final double[] aRow = A[i];
            final double[] cRow = C[i];

            for (int j = 0; j < N; j++) {
                cRow[j] = 0.0;
            }

            for (int k = 0; k < N; k++) {
                final double aik = aRow[k];
                final double[] bRow = B[k];
                for (int j = 0; j < N; j++) {
                    cRow[j] += aik * bRow[j];
                }
            }
        });
    }
}
```

---

## 4. Explicación Técnica Detallada para la Sustentación

Para sustentar ante el profesor, debes explicar los **tres pilares** de la solución:

### A. Grano de Paralelismo: `forallChunked` sobre el bucle externo ($i$)
* Si usáramos `forall2d(0, N-1, 0, N-1, ...)` se crearían $N \times N = 589,824$ tareas asíncronas en el pool de hilos. El costo de gestión del planificador (*task creation overhead*) arruina el rendimiento.
* Al usar `forallChunked(0, N - 1, ...)`, PCDP divide las $N$ filas en bloques continuos (*chunks*) proporcionales al número de núcleos lógicos del CPU. Cada hilo procesa un bloque completo de filas sin sobrecarga.

### B. Reordenamiento de Ciclos (*Loop Interchange* de $i-j-k$ a $i-k-j$)
Al cambiar el orden de los ciclos internos:
* **Fila de $A$**: El elemento `aik = A[i][k]` se lee una sola vez y permanece en un **registro de la CPU**.
* **Fila de $B$**: En el ciclo interno sobre $j$, `B[k][j]` se lee secuencialmente de memoria contigua (**Stride-1 Access**).
* **Fila de $C$**: `C[i][j]` se acumula secuencialmente en memoria contigua.
* **Beneficio**: Se eliminan prácticamente el 100% de los fallos de caché por salto de columna, y el compilador JIT de la JVM puede aplicar vectorización automática con instrucciones SIMD (AVX/SSE).

### C. Ausencia de Condiciones de Carrera (Embarrassingly Parallel)
* Cada tarea paralela escribe únicamente en sus propias filas asignadas `C[i]`.
* Como las escrituras son disjuntas y las matrices $A$ y $B$ son de solo lectura, no se requieren cerrojos (`synchronized`, `Lock`, `Atomic`), logrando máxima concurrencia libre de contención.

---

## 5. Resultados de las Pruebas Unitarias

Se ejecutó la suite de JUnit [MatrixMultiplyTest.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion3/ejercicio_3/ejercicio_3/src/test/java/co/edu/unal/paralela/MatrixMultiplyTest.java) con 20 repeticiones por prueba:

```
Compiling main...
Running JUnit Tests...
JUnit version 4.12
..
Time: 20.103

OK (2 tests)
```

### Métricas de las Pruebas:
1. **`testPar512_x_512`**: Matrices $512 \times 512$
   * Verifica la exactitud de los $262,144$ elementos de la matriz resultante contra la versión secuencial.
   * Supera el umbral de aceleración exigido ($Speedup \ge 0.6 \times N_{cores}$).
2. **`testPar768_x_768`**: Matrices $768 \times 768$
   * Verifica la exactitud de los $589,824$ elementos de la matriz resultante.
   * Supera el umbral de aceleración exigido ($Speedup \ge 0.6 \times N_{cores}$).

---

## 6. Corrección Adicional Realizada
En el archivo fuente original entregado por la universidad, existía un error tipográfico en la declaración del paquete:
* Decía: `package co.unal.edu.unal.paralela;`
* Se corrigió a: `package co.edu.unal.paralela;` para coincidir con la ruta de directorios estándar y permitir que las pruebas unitarias compilen y reconozcan la clase.

---

## 7. Preguntas Frecuentes para la Sustentación

1. **¿Qué diferencia hay entre `forall` y `forallChunked` en PCDP?**
   * Resp: `forall` genera una tarea ForkJoin por cada iteración individual (grano fino). `forallChunked` particiona el rango en $P$ subrangos contiguos (donde $P$ corresponde usualmente al número de hilos trabajadores), reduciendo drásticamente la sobrecarga de sincronización y creación de tareas (grano grueso).
2. **¿Por qué la versión paralela original con `forall2d` no alcanzaba el speedup requerido en máquinas multinúcleo?**
   * Resp: Por dos razones: 1) Creaba cientos de miles de tareas asíncronas para el planificador, y 2) El acceso por columnas a $B[k][j]$ saturaba el ancho de banda de la memoria caché.
3. **¿Afecta el reordenamiento de bucles el resultado matemático?**
   * Resp: No. La suma de punto flotante en matrices reales es matemáticamente idéntica y las pruebas unitarias verifican celda por celda que $refC[i][j] == C[i][j]$.
