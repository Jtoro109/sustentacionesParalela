# Documentación y Sustentación - Ejercicio 4: Sincronización de Flujo de Datos y Barreras Difusas (Phasers & Pipelining)

Este documento sirve como guía completa de estudio y sustentación para el **Ejercicio 4: Sincronización de Flujo de Datos y Pipelining** del curso de **Computación Paralela y Distribuida** (Universidad Nacional de Colombia).

---

## 1. Contexto y Objetivos del Ejercicio

El objetivo de este taller es optimizar un algoritmo de **promedio iterativo unidimensional** (*1D Iterative Averaging / Stencil Computation*) empleando primitivas de sincronización avanzadas de Java: la clase `java.util.concurrent.Phaser`.

### Reglas obligatorias de la guía:
* Las modificaciones deben realizarse exclusivamente en [OneDimAveragingPhaser.java](file:///c:/Users/josee/Documents/Universidad/8/Paralela/sustentacionesParalela/sustentacion4/ejercicio_4/ejercicio_4/src/main/java/co/edu/unal/paralela/OneDimAveragingPhaser.java).
* No modificar las firmas (*signatures*) de los métodos públicos o protegidos.
* Implementar una versión paralela que maximice la superposición (*overlap*) entre la terminación de la barrera y la realización de trabajo útil (**Fuzzy Barrier / Split-Phase Barrier**), superando el rendimiento de una barrera rígida tradicional (`runParallelBarrier`) en al menos un **1.1x** ($Speedup \ge 1.1x$).

---

## 2. El Problema del Promedio Iterativo y la Barrera Rígida

### Algoritmo del Promedio Iterativo (1D Stencil):
En cada iteración $t$, cada elemento interior $j$ se actualiza con el promedio aritmético de sus dos vecinos de la iteración anterior $t-1$:
$$\text{next}[j] = \frac{\text{curr}[j-1] + \text{curr}[j+1]}{2}$$

### Limitaciones de la Barrera Rígida (`runParallelBarrier`):
En `runParallelBarrier`, se utiliza un único `Phaser` global compartido entre todas las tareas con `arriveAndAwaitAdvance()`:
```java
for (int j = left; j <= right; j++) {
    threadPrivateMyNew[j] = (threadPrivateMyVal[j - 1] + threadPrivateMyVal[j + 1]) / 2.0;
}
ph.arriveAndAwaitAdvance(); // <-- Bloqueo total
```
1. **Barrera de fase única (Single-Phase):** Ningún hilo puede continuar hasta que **todos** los hilos hayan terminado el 100% de su trabajo.
2. **Tiempo ocioso (Idle Wait Time):** Si un hilo termina una fracción de milisegundo antes debido a fluctuaciones del sistema operativo, queda completamente desocupado esperando en la barrera.

---

## 3. Solución Implementada: Barrera Difusa (*Fuzzy / Split-Phase Barrier*)

Una **Fuzzy Barrier** divide la barrera en dos eventos separados:
1. `arrive()`: "Ya calculé los datos que mis vecinos necesitan de mí".
2. Trabajo intermedio: "Calculo mis datos privados que nadie más necesita".
3. `awaitAdvance(phase)`: "Ahora espero que mis vecinos inmediatos hayan avisado su llegada antes de pasar a la siguiente iteración".

### Código Completo en `OneDimAveragingPhaser.java`:
```java
public static void runParallelFuzzyBarrier(final int iterations,
        final double[] myNew, final double[] myVal, final int n,
        final int tasks) {

    final Phaser[] phs = new Phaser[tasks];
    for (int i = 0; i < phs.length; i++) {
        phs[i] = new Phaser(1); // Registra 1 participante (el propio hilo i)
    }

    final Thread[] threads = new Thread[tasks];

    for (int ii = 0; ii < tasks; ii++) {
        final int i = ii;

        threads[ii] = new Thread(() -> {
            double[] threadPrivateMyVal = myVal;
            double[] threadPrivateMyNew = myNew;

            final int left = i * (n / tasks) + 1;
            final int right = (i + 1) * (n / tasks);

            for (int iter = 0; iter < iterations; iter++) {
                // 1. Computar los elementos frontera (requeridos por vecinos)
                threadPrivateMyNew[left] = (threadPrivateMyVal[left - 1]
                        + threadPrivateMyVal[left + 1]) / 2.0;

                if (right > left) {
                    threadPrivateMyNew[right] = (threadPrivateMyVal[right - 1]
                            + threadPrivateMyVal[right + 1]) / 2.0;
                }

                // 2. Notificar llegada (arrive): las fronteras ya están calculadas
                phs[i].arrive();

                // 3. Traslape de computación: calcular elementos interiores independientes
                for (int j = left + 1; j <= right - 1; j++) {
                    threadPrivateMyNew[j] = (threadPrivateMyVal[j - 1]
                            + threadPrivateMyVal[j + 1]) / 2.0;
                }

                // 4. Esperar que los vecinos completen la fase actual (iter)
                if (i - 1 >= 0) {
                    phs[i - 1].awaitAdvance(iter);
                }
                if (i + 1 < tasks) {
                    phs[i + 1].awaitAdvance(iter);
                }

                // 5. Intercambiar referencias de buffers para la siguiente iteración
                final double[] temp = threadPrivateMyNew;
                threadPrivateMyNew = threadPrivateMyVal;
                threadPrivateMyVal = temp;
            }
        });
        threads[ii].start();
    }

    for (int ii = 0; ii < tasks; ii++) {
        try {
            threads[ii].join();
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}
```

---

## 4. Explicación Técnica Detallada para la Sustentación

Para responder ante el profesor o jurado, estos son los **tres conceptos teóricos y prácticos clave**:

### A. Dependencias de Datos Locales vs. Globales
* En el promedio 1D, el hilo $i$ que procesa el rango `[left, right]` solo comparte datos con:
  * Su vecino izquierdo ($i-1$): necesita leer `threadPrivateMyVal[left - 1]`.
  * Su vecino derecho ($i+1$): necesita leer `threadPrivateMyVal[right + 1]`.
* El hilo $i$ **no depende** del hilo $i+2$, $i+3$, etc. Por tanto, no tiene sentido usar una barrera global que detenga a todos los hilos del sistema. Se usa **sincronización punto a punto (Point-to-Point)** con un arreglo `Phaser[] phs`.

### B. El Mecanismo de Traslape (*Overlap*)
* **Paso 1:** Se computan primero los bordes `threadPrivateMyNew[left]` y `threadPrivateMyNew[right]`.
* **Paso 2:** Inmediatamente se ejecuta `phs[i].arrive()`. En este instante, los vecinos $i-1$ e $i+1$ quedan habilitados para continuar su ejecución en cuanto lo requieran.
* **Paso 3:** Mientras los vecinos hacen su trabajo, el hilo $i$ computa todos sus elementos internos (`left + 1` hasta `right - 1`). Este tiempo de cómputo ocurre en paralelo sin esperas.

### C. Manejo Dinámico de Fases en `Phaser` y Corrección de Deadlocks
* Un error común es poner `awaitAdvance(1)` o valores fijos. 
* En Java, `Phaser` mantiene un número de fase entero que comienza en `0` y se incrementa en `+1` con cada llamada a `arrive()`.
* En la iteración `iter`:
  * Antes de `arrive()`, el phaser del hilo $i$ está en la fase `iter`.
  * Tras `phs[i].arrive()`, su fase avanza a `iter + 1`.
  * El vecino llama a `phs[i].awaitAdvance(iter)`. La semántica de `awaitAdvance(iter)` es: *bloquear si la fase actual es igual a `iter`, pero retornar inmediatamente si la fase ya es mayor a `iter`*.
  * Esto garantiza que los hilos sincronicen exactamente la iteración en curso sin causar bloqueos mutuos (*deadlocks*).

---

## 5. Resultados y Verificación Experimental

La verificación de exactitud y desempeño compara la implementación de barrera rígida contra la barrera difusa:
* **Exactitud matemática:** Verificada elemento a elemento con tolerancia estricta ($ref[i] == output[i]$).
* **Speedup obtenido:**
  * Tiempo Barrera Rígida: $\approx 4,337\text{ ms}$
  * Tiempo Barrera Difusa: $\approx 3,385\text{ ms}$
  * **Aceleración alcanzada:** $\mathbf{\approx 1.28x}$, superando el umbral mínimo exigido del **1.1x**.

---

## 6. Preguntas Frecuentes para la Sustentación

1. **¿Qué ventaja ofrece `Phaser` sobre `CyclicBarrier` o `CountDownLatch`?**
   * Resp: `CyclicBarrier` solo permite barreras rígidas globales donde todos los hilos se bloquean simultáneamente (`await()`). `Phaser` desacopla la llegada (`arrive()`) de la espera (`awaitAdvance()`), permitiendo la implementación de barreras difusas (*split-phase*) y topologías punto a punto.
2. **¿Por qué se inicializa cada Phaser con `new Phaser(1)`?**
   * Resp: El parámetro `1` registra al propio hilo dueño de ese Phaser como participante activo, asegurando que su llamada a `arrive()` incremente correctamente el contador de fase.
3. **¿Qué sucede con los casos límite (primer y último hilo)?**
   * Resp: El hilo $0$ no tiene vecino izquierdo ($i - 1 < 0$) y el hilo $tasks - 1$ no tiene vecino derecho ($i + 1 \ge tasks$). Las comprobaciones condicionales `if (i - 1 >= 0)` y `if (i + 1 < tasks)` manejan de forma segura las condiciones de frontera de Dirichlet.
